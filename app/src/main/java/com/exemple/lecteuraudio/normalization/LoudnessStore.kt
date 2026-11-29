package com.exemple.lecteuraudio.normalization

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.exemple.lecteuraudio.loudness.GainDecision
import com.exemple.lecteuraudio.loudness.LoudnessHistogram
import com.exemple.lecteuraudio.loudness.Measure
import com.exemple.lecteuraudio.loudness.NormMode
import com.exemple.lecteuraudio.loudness.NormSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

// ---------------------------------------------------------------------------------------------
// Réglages
// ---------------------------------------------------------------------------------------------

object LoudnessSettings {
    private val _state = MutableStateFlow(NormSettings())
    val state: StateFlow<NormSettings> = _state

    /** Lu par le fil audio, sans verrou. */
    @Volatile
    var current: NormSettings = NormSettings()
        private set

    private var prefs: android.content.SharedPreferences? = null

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("normalisation", Context.MODE_PRIVATE)
        prefs = p
        val d = NormSettings()
        val s = NormSettings(
            enabled = p.getBoolean("enabled", d.enabled),
            targetLufs = p.getFloat("target", d.targetLufs.toFloat()).toDouble(),
            mode = runCatching { NormMode.valueOf(p.getString("mode", d.mode.name)!!) }.getOrDefault(d.mode),
            useTags = p.getBoolean("useTags", d.useTags),
            preserveDynamics = p.getBoolean("preserve", d.preserveDynamics),
            maxBoostDb = p.getFloat("maxBoost", d.maxBoostDb.toFloat()).toDouble(),
            applyToVideos = p.getBoolean("videos", d.applyToVideos),
        )
        _state.value = s
        current = s
    }

    fun update(transform: (NormSettings) -> NormSettings) {
        val s = transform(_state.value)
        _state.value = s
        current = s
        prefs?.edit()
            ?.putBoolean("enabled", s.enabled)
            ?.putFloat("target", s.targetLufs.toFloat())
            ?.putString("mode", s.mode.name)
            ?.putBoolean("useTags", s.useTags)
            ?.putBoolean("preserve", s.preserveDynamics)
            ?.putFloat("maxBoost", s.maxBoostDb.toFloat())
            ?.putBoolean("videos", s.applyToVideos)
            ?.apply()
    }
}

// ---------------------------------------------------------------------------------------------
// Cache persistant des analyses
// ---------------------------------------------------------------------------------------------

/**
 * Résultat d'analyse mis en cache.
 * source : 0 = analyse BS.1770, 1 = tags ReplayGain, 2 = échec (format non décodable).
 */
class CacheEntry(
    val key: String,
    val size: Long,
    val modified: Long,
    val albumKey: String?,
    val albumSize: Int,
    val lufs: Double,
    val peakDb: Double,
    val durationSec: Double,
    val source: Int,
    val histogram: ByteArray?,
) {
    companion object {
        const val ANALYSIS = 0
        const val TAGS = 1
        const val FAILED = 2
    }
}

/** État de la normalisation pour la piste en cours (affiché dans l'interface). */
data class NormStatus(val key: String?, val decision: GainDecision, val isVideo: Boolean)

/**
 * Cache SQLite des mesures, chargé en mémoire au démarrage.
 * Les fichiers d'origine ne sont jamais modifiés : tout est stocké dans la base privée de l'application.
 */
object LoudnessStore {
    private const val TABLE = "mesures"
    private val map = ConcurrentHashMap<String, CacheEntry>()
    private val albumMemo = ConcurrentHashMap<String, Pair<Int, Measure?>>()
    private val version = AtomicInteger(0)
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "cache-sonie").apply { isDaemon = true } }
    @Volatile private var helper: Helper? = null

    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count

    private val _status = MutableStateFlow<NormStatus?>(null)
    val status: StateFlow<NormStatus?> = _status

    /** Change à chaque ajout : le moteur audio recalcule alors le gain. */
    val currentVersion: Int get() = version.get()

    @Synchronized
    fun init(context: Context) {
        if (helper != null) return
        val h = Helper(context.applicationContext)
        helper = h
        io.execute {
            runCatching {
                h.readableDatabase.query(TABLE, null, null, null, null, null, null).use { c ->
                    while (c.moveToNext()) {
                        val e = CacheEntry(
                            key = c.getString(0), size = c.getLong(1), modified = c.getLong(2),
                            albumKey = if (c.isNull(3)) null else c.getString(3), albumSize = c.getInt(4),
                            lufs = c.getDouble(5), peakDb = c.getDouble(6), durationSec = c.getDouble(7),
                            source = c.getInt(8), histogram = if (c.isNull(9)) null else c.getBlob(9),
                        )
                        map.putIfAbsent(e.key, e)
                    }
                }
            }
            changed()
        }
    }

    private fun changed() {
        version.incrementAndGet()
        _count.value = map.values.count { it.source != CacheEntry.FAILED }
    }

    fun get(key: String): CacheEntry? = map[key]

    fun put(e: CacheEntry) {
        map[e.key] = e
        changed()
        val h = helper ?: return
        io.execute {
            runCatching {
                val v = ContentValues().apply {
                    put("cle", e.key); put("taille", e.size); put("modif", e.modified)
                    put("album", e.albumKey); put("album_taille", e.albumSize)
                    put("lufs", e.lufs); put("crete", e.peakDb); put("duree", e.durationSec)
                    put("source", e.source); put("histo", e.histogram)
                }
                h.writableDatabase.insertWithOnConflict(TABLE, null, v, SQLiteDatabase.CONFLICT_REPLACE)
            }
        }
    }

    fun clear() {
        map.clear()
        albumMemo.clear()
        changed()
        val h = helper ?: return
        io.execute { runCatching { h.writableDatabase.delete(TABLE, null, null) } }
    }

    /** Sonie et crête d'une piste (analyse ou tags), ou null si inconnue. */
    fun trackMeasure(key: String): Measure? {
        val e = map[key] ?: return null
        if (e.source == CacheEntry.FAILED || e.lufs.isNaN()) return null
        return Measure(e.lufs, e.peakDb.takeUnless { it.isNaN() })
    }

    /**
     * Sonie de l'album entier : gating BS.1770 sur l'ensemble des blocs de toutes ses pistes.
     * Null tant que toutes les pistes de l'album ne sont pas analysées.
     */
    fun albumMeasure(key: String): Measure? {
        val e = map[key] ?: return null
        val album = e.albumKey ?: return null
        if (e.albumSize <= 1) return null
        val v = version.get()
        albumMemo[album]?.let { (memoVersion, m) -> if (memoVersion == v) return m }
        val tracks = map.values.filter { it.albumKey == album && it.source == CacheEntry.ANALYSIS && it.histogram != null }
        val m = if (tracks.size < e.albumSize) null else {
            val h = LoudnessHistogram.sum(tracks.map { LoudnessHistogram.decode(it.histogram) })
            val lufs = LoudnessHistogram.integrated(h)
            val peak = tracks.maxOf { it.peakDb }
            if (lufs.isFinite()) Measure(lufs, peak) else null
        }
        albumMemo[album] = v to m
        return m
    }

    fun publishStatus(s: NormStatus) {
        if (_status.value != s) _status.value = s
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, "sonie.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE $TABLE (cle TEXT PRIMARY KEY, taille INTEGER, modif INTEGER, album TEXT, " +
                    "album_taille INTEGER, lufs REAL, crete REAL, duree REAL, source INTEGER, histo BLOB)"
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS $TABLE")
            onCreate(db)
        }
    }
}
