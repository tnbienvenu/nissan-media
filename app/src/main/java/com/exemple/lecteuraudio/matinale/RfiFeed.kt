package com.exemple.lecteuraudio.matinale

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Un article des flux RSS de RFI. */
data class RfiItem(val title: String, val publishedMs: Long)

/** Un épisode audio d'un podcast RFI (journal parlé). */
data class RfiEpisode(val title: String, val publishedMs: Long, val url: String)

object RfiFeed {
    const val JOURNAL_AFRICA_URL = "https://apis.rfi.fr/products/get_product/fov-rfi-fr-get-journaux-podcast-v2-afrique?token_application=975d23b8-7a07-11e8-9f62-005056a90194"
    const val JOURNAL_WORLD_URL = "https://apis.rfi.fr/products/get_product/fov-rfi-fr-get-journaux-podcast-v2-monde?token_application=975d23b8-7a07-11e8-9f62-005056a90194"

    const val AFRICA_URL = "https://www.rfi.fr/fr/afrique/rss"
    const val WORLD_URL = "https://www.rfi.fr/fr/rss"

    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val FUTURE_TOLERANCE_MS = 5L * 60 * 1000

    private val rfc1123Variants = listOf(
        DateTimeFormatter.RFC_1123_DATE_TIME,
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss Z", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss z", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("EEE, d MMM yy HH:mm:ss Z", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d MMM yyyy HH:mm:ss Z", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d MMM yyyy HH:mm:ss z", Locale.ENGLISH),
    )

    /** Date RFC 1123 / RFC 822 en millisecondes, ou null si elle est illisible. */
    fun parseDate(raw: String): Long? {
        val s = raw.trim().replace(Regex("\\s+"), " ")
        if (s.isEmpty()) return null
        for (f in rfc1123Variants) {
            runCatching { return ZonedDateTime.parse(s, f).toInstant().toEpochMilli() }
            runCatching { return OffsetDateTime.parse(s, f).toInstant().toEpochMilli() }
        }
        return null
    }

    private val namedEntities = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "laquo" to "«", "raquo" to "»", "rsquo" to "’", "lsquo" to "‘", "ldquo" to "“", "rdquo" to "”",
        "hellip" to "…", "ndash" to "–", "mdash" to "—", "eacute" to "é", "egrave" to "è", "ecirc" to "ê",
        "agrave" to "à", "acirc" to "â", "ccedil" to "ç", "ocirc" to "ô", "icirc" to "î", "ucirc" to "û",
        "euro" to "€", "oelig" to "œ",
    )

    /** Décode les entités HTML/XML (nommées et numériques), retire les balises et compacte les espaces. */
    fun clean(raw: String): String {
        var s = raw
        // Les flux protègent parfois le titre dans un bloc CDATA ou le double-encodent : on décode deux fois au plus
        repeat(2) {
            s = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);").replace(s) { m ->
                val g = m.groupValues[1]
                when {
                    g.startsWith("#x") -> g.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value
                    g.startsWith("#") -> g.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value
                    else -> namedEntities[g] ?: m.value
                }
            }
        }
        s = s.replace(Regex("<[^>]*>"), " ")
        return s.replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim()
    }

    /** Clé de déduplication : sans accents, sans ponctuation, en minuscules. */
    fun normalizeTitle(title: String): String =
        Normalizer.normalize(title, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    /** Lit un flux RSS : titres et dates de publication des `<item>`. */
    fun parse(input: InputStream): List<RfiItem> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)
        val out = ArrayList<RfiItem>()
        var inItem = false
        var title: String? = null
        var date: String? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "item" -> { inItem = true; title = null; date = null }
                    "title" -> if (inItem) title = readText(parser)
                    "pubDate" -> if (inItem) date = readText(parser)
                }
                XmlPullParser.END_TAG -> if (parser.name == "item") {
                    inItem = false
                    val t = title?.let { clean(it) }.orEmpty()
                    val ms = date?.let { parseDate(it) }
                    if (t.isNotEmpty() && ms != null) out += RfiItem(t, ms)
                }
            }
            event = parser.next()
        }
        return out
    }

    private fun readText(parser: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> sb.append(parser.text)
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return sb.toString()
            }
        }
        return sb.toString()
    }

    /**
     * Garde les articles des dernières 24 heures (de maintenant − 24 h à maintenant + 5 min),
     * sans doublon de titre, du plus récent au plus ancien, au plus [max].
     */
    fun select(items: List<RfiItem>, nowMs: Long, max: Int, alreadySeen: MutableSet<String> = HashSet()): List<RfiItem> {
        if (max <= 0) return emptyList()
        val out = ArrayList<RfiItem>()
        for (it in items.filter { i -> i.publishedMs in (nowMs - DAY_MS)..(nowMs + FUTURE_TOLERANCE_MS) }.sortedByDescending { i -> i.publishedMs }) {
            if (out.size >= max) break
            if (alreadySeen.add(normalizeTitle(it.title))) out += it
        }
        return out
    }

    /** Télécharge et lit un flux. Lève une exception en cas d'erreur réseau ou de flux illisible. */
    fun fetch(url: String): List<RfiItem> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8_000
            c.readTimeout = 10_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "NissanMedia/1.0 (Android)")
            c.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml")
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            return c.inputStream.use { parse(it) }
        } finally {
            c.disconnect()
        }
    }

    /** Lit un flux podcast : titre, date et adresse du fichier audio de chaque `<item>`. */
    fun parseEpisodes(input: InputStream): List<RfiEpisode> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)
        val out = ArrayList<RfiEpisode>()
        var inItem = false
        var title: String? = null
        var date: String? = null
        var url: String? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "item" -> { inItem = true; title = null; date = null; url = null }
                    "title" -> if (inItem) title = readText(parser)
                    "pubDate" -> if (inItem) date = readText(parser)
                    "enclosure", "media:content" -> if (inItem && url == null) {
                        val u = parser.getAttributeValue(null, "url")
                        val type = parser.getAttributeValue(null, "type").orEmpty()
                        if (!u.isNullOrBlank() && (type.isEmpty() || type.startsWith("audio"))) url = u.trim()
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == "item") {
                    inItem = false
                    val u = url
                    if (!u.isNullOrBlank()) out += RfiEpisode(title?.let { clean(it) }.orEmpty(), date?.let { parseDate(it) } ?: 0L, u)
                }
            }
            event = parser.next()
        }
        return out
    }

    /**
     * Dernier journal : on préfère les épisodes intitulés « Journal… » (les « Tranche d'information » durent
     * plus longtemps) ; à défaut, le plus récent de tous. À date égale, l'ordre du flux décide.
     */
    fun latestJournal(episodes: List<RfiEpisode>): RfiEpisode? {
        if (episodes.isEmpty()) return null
        val journals = episodes.filter { it.title.trim().startsWith("journal", ignoreCase = true) }
        val pool = journals.ifEmpty { episodes }
        return pool.withIndex().maxWithOrNull(compareBy({ it.value.publishedMs }, { -it.index }))?.value
    }

    fun fetchEpisodes(url: String): List<RfiEpisode> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8_000
            c.readTimeout = 10_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "NissanMedia/1.0 (Android)")
            c.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml")
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            return c.inputStream.use { parseEpisodes(it) }
        } finally {
            c.disconnect()
        }
    }
}
