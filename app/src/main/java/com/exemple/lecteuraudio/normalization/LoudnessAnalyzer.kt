package com.exemple.lecteuraudio.normalization

import android.content.ContentUris
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.MetadataRetriever
import com.exemple.lecteuraudio.loudness.LoudnessHistogram
import com.exemple.lecteuraudio.loudness.LoudnessMeter
import com.exemple.lecteuraudio.loudness.LoudnessResult
import com.exemple.lecteuraudio.loudness.NormMode
import com.exemple.lecteuraudio.loudness.TagGains
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

/**
 * Analyse de sonie en arrière-plan, entièrement hors connexion.
 * - Fil unique de basse priorité ; s'arrête de lui-même quand il n'a plus rien à faire.
 * - File prioritaire : la piste en cours d'écoute passe avant tout le reste.
 * - Si le fichier contient des tags ReplayGain, ils sont utilisés sans décoder le fichier.
 * - Sinon : décodage par MediaCodec et mesure ITU-R BS.1770 ; résultat mis en cache.
 * - Un fichier modifié (taille ou date) est automatiquement ré-analysé.
 */
object LoudnessAnalyzer {
    private const val TAG = "Sonie"

    data class Progress(val running: Boolean = false, val done: Int = 0, val total: Int = 0)

    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress

    private lateinit var app: Context
    private val lock = Object()
    private val urgent = ArrayDeque<String>()
    private val normal = LinkedHashSet<String>()
    private val attempted = HashSet<String>() // déjà traités pendant cette session
    private var worker: Thread? = null
    @Volatile private var cancelScan = false
    private var scanTotal = 0
    private var scanDone = 0

    fun init(context: Context) {
        if (!::app.isInitialized) app = context.applicationContext
    }

    /** Demande l'analyse d'un fichier (sans effet s'il est déjà connu). */
    fun request(key: String, urgentRequest: Boolean = false) {
        if (!::app.isInitialized || !LoudnessSettings.current.enabled) return
        if (LoudnessStore.get(key) != null && !urgentRequest) return
        synchronized(lock) {
            if (key in attempted && LoudnessStore.get(key) != null) return
            if (urgentRequest) {
                normal.remove(key)
                if (key !in urgent) urgent.addFirst(key)
            } else if (key !in urgent) {
                normal.add(key)
            }
            ensureWorker()
            lock.notifyAll()
        }
    }

    /** Analyse de toute la bibliothèque musicale (bouton des paramètres). */
    fun requestLibrary(keys: List<String>) {
        if (!::app.isInitialized) return
        synchronized(lock) {
            cancelScan = false
            var added = 0
            for (k in keys) if (k !in urgent && normal.add(k)) added++
            scanTotal = added
            scanDone = 0
            _progress.value = Progress(added > 0, 0, added)
            ensureWorker()
            lock.notifyAll()
        }
    }

    fun cancelLibraryScan() {
        synchronized(lock) {
            cancelScan = true
            normal.clear()
            _progress.value = Progress(false, scanDone, scanTotal)
        }
    }

    /** Mode album : analyse les autres pistes de l'album de ce fichier. */
    fun requestAlbumOf(key: String) {
        if (!::app.isInitialized) return
        val albumKey = LoudnessStore.get(key)?.albumKey ?: return
        Thread { albumSiblings(albumKey).forEach { request(it) } }.start()
    }

    private fun ensureWorker() {
        if (worker?.isAlive == true) return
        worker = Thread({ loop() }, "analyse-sonie").also { it.isDaemon = true; it.start() }
    }

    private fun loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        while (true) {
            val key: String
            val fromScan: Boolean
            synchronized(lock) {
                if (urgent.isEmpty() && normal.isEmpty()) {
                    lock.wait(30_000)
                    if (urgent.isEmpty() && normal.isEmpty()) {
                        worker = null
                        if (_progress.value.running) _progress.value = _progress.value.copy(running = false)
                        return
                    }
                }
                if (urgent.isNotEmpty()) {
                    key = urgent.removeFirst(); fromScan = false
                } else {
                    key = normal.first(); normal.remove(key); fromScan = scanTotal > 0
                }
                attempted += key
            }
            try {
                analyze(key)
            } catch (t: Throwable) {
                Log.w(TAG, "Analyse impossible : $key", t)
            }
            if (fromScan) synchronized(lock) {
                scanDone++
                _progress.value = Progress(scanDone < scanTotal && !cancelScan, scanDone, scanTotal)
            }
        }
    }

    // ---------------------------------------------------------------------------------------------

    private class FileInfo(val size: Long, val modified: Long, val albumKey: String?, val albumSize: Int)

    private fun analyze(key: String) {
        val uri = Uri.parse(key)
        val info = fileInfo(uri)
        val existing = LoudnessStore.get(key)
        if (existing != null && existing.size == info.size && existing.modified == info.modified) {
            maybeQueueAlbum(info)
            return
        }

        val tags = readTags(uri)
        val trackLufs = tags?.trackLufs
        if (LoudnessSettings.current.useTags && trackLufs != null) {
            LoudnessStore.put(CacheEntry(key, info.size, info.modified, info.albumKey, info.albumSize,
                trackLufs, tags.trackPeakDb ?: Double.NaN, 0.0, CacheEntry.TAGS, null))
        } else {
            val t0 = SystemClock.elapsedRealtime()
            val r = decodeAndMeasure(uri)
            val ms = SystemClock.elapsedRealtime() - t0
            if (r == null || !r.integratedLufs.isFinite()) {
                LoudnessStore.put(CacheEntry(key, info.size, info.modified, info.albumKey, info.albumSize,
                    Double.NaN, Double.NaN, r?.durationSec ?: 0.0, CacheEntry.FAILED, null))
                Log.i(TAG, "Pas de mesure possible ($ms ms) : $key")
            } else {
                LoudnessStore.put(CacheEntry(key, info.size, info.modified, info.albumKey, info.albumSize,
                    r.integratedLufs, r.truePeakDbtp, r.durationSec, CacheEntry.ANALYSIS,
                    LoudnessHistogram.encode(r.histogram)))
                Log.i(TAG, "%.1f LUFS, %.1f dBTP, %.0f s analysées en %d ms (%.0f× temps réel) : %s".format(
                    r.integratedLufs, r.truePeakDbtp, r.durationSec, ms, r.durationSec * 1000 / ms.coerceAtLeast(1), key))
            }
        }
        maybeQueueAlbum(info)
    }

    private fun maybeQueueAlbum(info: FileInfo) {
        val album = info.albumKey ?: return
        if (LoudnessSettings.current.mode != NormMode.ALBUM || info.albumSize <= 1) return
        albumSiblings(album).forEach { k -> if (LoudnessStore.get(k) == null) request(k) }
    }

    private fun fileInfo(uri: Uri): FileInfo {
        var size = -1L
        var modified = -1L
        var albumId: Long? = null
        val isAudio = uri.authority == "media" && uri.pathSegments.contains("audio")
        val cols = if (isAudio) arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.Audio.AudioColumns.ALBUM_ID)
                   else arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED)
        runCatching {
            app.contentResolver.query(uri, cols, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    size = c.getLong(0)
                    modified = c.getLong(1)
                    if (isAudio && !c.isNull(2)) albumId = c.getLong(2)
                }
            }
        }
        val albumKey = albumId?.let { "album:$it" }
        val albumSize = albumId?.let { id -> albumSiblings("album:$id").size } ?: 0
        return FileInfo(size, modified, albumKey, albumSize)
    }

    @Suppress("DEPRECATION")
    private fun albumSiblings(albumKey: String): List<String> {
        val id = albumKey.removePrefix("album:").toLongOrNull() ?: return emptyList()
        val collection = if (Build.VERSION.SDK_INT >= 29)
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val out = ArrayList<String>()
        runCatching {
            app.contentResolver.query(
                collection, arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.ALBUM_ID} = ? AND ${MediaStore.Audio.Media.IS_MUSIC} != 0",
                arrayOf(id.toString()), null,
            )?.use { c -> while (c.moveToNext()) out += ContentUris.withAppendedId(collection, c.getLong(0)).toString() }
        }
        return out
    }

    @OptIn(UnstableApi::class)
    private fun readTags(uri: Uri): TagGains? = runCatching {
        val groups = MetadataRetriever.retrieveMetadata(app, MediaItem.fromUri(uri)).get(15, TimeUnit.SECONDS)
        for (i in 0 until groups.length) {
            val g = groups.get(i)
            for (j in 0 until g.length) {
                val f = g.getFormat(j)
                if (MimeTypes.isAudio(f.sampleMimeType)) TagReader.read(f.metadata).tags?.let { return@runCatching it }
            }
        }
        null
    }.getOrNull()

    /** Décode la piste audio du fichier (musique ou vidéo) et la mesure. */
    private fun decodeAndMeasure(uri: Uri): LoudnessResult? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(app, uri, null)
            val track = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            ex.selectTrack(track)
            val fmt = ex.getTrackFormat(track)
            val c = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            codec = c
            c.configure(fmt, null, null, 0)
            c.start()

            val info = MediaCodec.BufferInfo()
            var meter: LoudnessMeter? = null
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            var channels = 0
            var floats = FloatArray(0)
            var inEos = false
            val deadline = SystemClock.elapsedRealtime() + 15 * 60_000L

            fun setup(of: MediaFormat) {
                channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                val sr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                encoding = if (Build.VERSION.SDK_INT >= 24 && of.containsKey(MediaFormat.KEY_PCM_ENCODING))
                    of.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                if (meter == null) meter = LoudnessMeter(sr, channels)
            }

            while (true) {
                if (SystemClock.elapsedRealtime() > deadline) return null
                if (!inEos) {
                    val i = c.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = c.getInputBuffer(i)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) {
                            c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inEos = true
                        } else {
                            c.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    setup(c.outputFormat)
                } else if (o >= 0) {
                    if (info.size > 0) {
                        if (meter == null) setup(c.outputFormat)
                        val m = meter!!
                        val buf = c.getOutputBuffer(o)!!.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        val bytesPerSample = when (encoding) {
                            AudioFormat.ENCODING_PCM_FLOAT -> 4
                            AudioFormat.ENCODING_PCM_8BIT -> 1
                            21 /* PCM_24BIT_PACKED */ -> 3
                            22 /* PCM_32BIT */ -> 4
                            else -> 2
                        }
                        val samples = info.size / bytesPerSample
                        if (floats.size < samples) floats = FloatArray(samples)
                        for (k in 0 until samples) {
                            floats[k] = when (encoding) {
                                AudioFormat.ENCODING_PCM_FLOAT -> buf.float
                                AudioFormat.ENCODING_PCM_8BIT -> ((buf.get().toInt() and 0xFF) - 128) / 128f
                                21 -> {
                                    val b0 = buf.get().toInt() and 0xFF
                                    val b1 = buf.get().toInt() and 0xFF
                                    val b2 = buf.get().toInt()
                                    ((b2 shl 16) or (b1 shl 8) or b0) / 8388608f
                                }
                                22 -> (buf.int / 2147483648.0).toFloat()
                                else -> buf.short / 32768f
                            }
                        }
                        m.process(floats, 0, samples / channels)
                    }
                    c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            return meter?.result()
        } catch (e: Exception) {
            Log.w(TAG, "Décodage impossible : $uri", e)
            return null
        } finally {
            codec?.let { runCatching { it.stop() }; it.release() }
            ex.release()
        }
    }
}
