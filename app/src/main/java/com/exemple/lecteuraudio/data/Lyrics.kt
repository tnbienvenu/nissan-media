package com.exemple.lecteuraudio.data

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.MetadataRetriever
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Paroles d'un titre. Recherche, dans l'ordre :
 * 1. fichier importé par l'utilisateur (copie privée) ;
 * 2. fichier .lrc à côté du morceau (même nom) ;
 * 3. paroles intégrées au fichier (ID3 USLT pour le MP3, LYRICS pour FLAC/Ogg, ©lyr pour M4A).
 * Les paroles synchronisées (format LRC « [mm:ss.xx] texte ») défilent avec la musique.
 */
object Lyrics {

    data class Line(val timeMs: Long?, val text: String)
    data class Result(val lines: List<Line>, val synced: Boolean, val source: String)

    private fun importedFile(context: Context, t: Track): File {
        val dir = File(context.filesDir, "paroles").apply { mkdirs() }
        val h = MessageDigest.getInstance("SHA-1").digest(t.uri.toString().toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, "$h.lrc")
    }

    fun hasImported(context: Context, t: Track) = importedFile(context, t).exists()

    /** Test rapide (sans lire le fichier audio) : paroles importées ou fichier .lrc voisin. */
    fun quickHas(context: Context, t: Track): Boolean = runCatching {
        hasImported(context, t) || (t.path.isNotEmpty() && File(t.path.substringBeforeLast('.') + ".lrc").exists())
    }.getOrDefault(false)

    fun removeImported(context: Context, t: Track) = importedFile(context, t).delete()

    suspend fun import(context: Context, t: Track, source: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(source)?.use { readText(it) } ?: return@runCatching false
            if (text.isBlank()) return@runCatching false
            importedFile(context, t).writeText(text)
            true
        }.getOrDefault(false)
    }

    suspend fun load(context: Context, t: Track): Result? = withContext(Dispatchers.IO) {
        importedFile(context, t).takeIf { it.exists() }?.let { f ->
            return@withContext parse(f.readText(), "fichier importé")
        }
        if (t.path.isNotEmpty()) {
            val lrc = File(t.path.substringBeforeLast('.') + ".lrc")
            runCatching { if (lrc.canRead()) return@withContext parse(readText(lrc.inputStream()), "fichier .lrc") }
        }
        runCatching {
            context.contentResolver.openInputStream(t.uri)?.use { readId3Lyrics(it) }
        }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return@withContext parse(it, "paroles intégrées") }
        metadataLyrics(context, t.uri)?.takeIf { it.isNotBlank() }?.let { return@withContext parse(it, "paroles intégrées") }
        null
    }

    @OptIn(UnstableApi::class)
    private fun metadataLyrics(context: Context, uri: Uri): String? = runCatching {
        val groups = MetadataRetriever.retrieveMetadata(context, MediaItem.fromUri(uri)).get(10, TimeUnit.SECONDS)
        for (i in 0 until groups.length) {
            val g = groups.get(i)
            for (j in 0 until g.length) {
                val f = g.getFormat(j)
                if (!MimeTypes.isAudio(f.sampleMimeType)) continue
                val md = f.metadata ?: continue
                for (k in 0 until md.length()) {
                    when (val e = md.get(k)) {
                        is VorbisComment -> if (e.key.equals("LYRICS", true) || e.key.equals("UNSYNCEDLYRICS", true)) return@runCatching e.value
                        is TextInformationFrame -> if (e.id == "USLT" || e.id == "©lyr") e.values.firstOrNull()?.let { return@runCatching it }
                    }
                }
            }
        }
        null
    }.getOrNull()

    // ---------- Lecture du cadre ID3v2 « USLT » ----------

    private fun synchsafe(b: ByteArray, o: Int) =
        ((b[o].toInt() and 0x7F) shl 21) or ((b[o + 1].toInt() and 0x7F) shl 14) or
            ((b[o + 2].toInt() and 0x7F) shl 7) or (b[o + 3].toInt() and 0x7F)

    private fun int32(b: ByteArray, o: Int) =
        ((b[o].toInt() and 0xFF) shl 24) or ((b[o + 1].toInt() and 0xFF) shl 16) or
            ((b[o + 2].toInt() and 0xFF) shl 8) or (b[o + 3].toInt() and 0xFF)

    fun readId3Lyrics(input: InputStream): String? {
        val header = ByteArray(10)
        if (input.readNBytesCompat(header) < 10) return null
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) return null
        val version = header[3].toInt()
        if (version < 3) return null
        val size = synchsafe(header, 6).coerceAtMost(16 shl 20)
        val tag = ByteArray(size)
        val read = input.readNBytesCompat(tag)
        var pos = 0
        if (header[5].toInt() and 0x40 != 0) { // en-tête étendu
            pos = if (version >= 4) synchsafe(tag, 0) else int32(tag, 0) + 4
        }
        while (pos + 10 <= read) {
            if (tag[pos].toInt() == 0) break
            val id = String(tag, pos, 4, Charsets.ISO_8859_1)
            val fsize = if (version >= 4) synchsafe(tag, pos + 4) else int32(tag, pos + 4)
            if (fsize <= 0 || pos + 10 + fsize > read) break
            if (id == "USLT") return decodeUslt(tag.copyOfRange(pos + 10, pos + 10 + fsize))
            pos += 10 + fsize
        }
        return null
    }

    private fun decodeUslt(d: ByteArray): String? {
        if (d.size < 5) return null
        val enc = d[0].toInt()
        val charset: Charset = when (enc) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        // d[1..3] : langue ; ensuite descripteur terminé par 0 (ou 00 00 en UTF-16), puis le texte
        var i = 4
        if (enc == 1 || enc == 2) {
            while (i + 1 < d.size && !(d[i].toInt() == 0 && d[i + 1].toInt() == 0)) i += 2
            i += 2
        } else {
            while (i < d.size && d[i].toInt() != 0) i++
            i += 1
        }
        if (i >= d.size) return null
        return String(d, i, d.size - i, charset).trim('\u0000', ' ', '\n', '\r')
    }

    private fun InputStream.readNBytesCompat(buf: ByteArray): Int {
        var n = 0
        while (n < buf.size) {
            val r = read(buf, n, buf.size - n)
            if (r < 0) break
            n += r
        }
        return n
    }

    private fun readText(input: InputStream): String {
        val bytes = input.use { it.readBytes() }
        // UTF-8 en priorité ; sinon Latin-1 (vieux fichiers .lrc)
        val utf8 = String(bytes, Charsets.UTF_8)
        return if (utf8.contains('�')) String(bytes, Charsets.ISO_8859_1) else utf8.removePrefix("﻿")
    }

    // ---------- Format LRC ----------

    private val stamp = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val offsetTag = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)
    private val metaTag = Regex("""^\[(ar|ti|al|by|length|re|ve|au|la|id|#):.*]$""", RegexOption.IGNORE_CASE)

    fun parse(text: String, source: String): Result {
        val offset = offsetTag.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val timed = ArrayList<Line>()
        val plain = ArrayList<Line>()
        for (raw in text.lines()) {
            val line = raw.trim()
            if (metaTag.matches(line) || offsetTag.matches(line)) continue
            val stamps = stamp.findAll(line).toList()
            if (stamps.isEmpty()) { plain += Line(null, line); continue }
            val lyric = line.substring(stamps.last().range.last + 1).trim()
            for (m in stamps) {
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.take(3).toLong() }
                timed += Line((min * 60_000 + sec * 1000 + ms - offset).coerceAtLeast(0), lyric)
            }
        }
        return if (timed.size >= 2) Result(timed.sortedBy { it.timeMs }, true, source)
        else Result(plain.dropWhile { it.text.isEmpty() }.dropLastWhile { it.text.isEmpty() }, false, source)
    }
}
