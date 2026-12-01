package com.exemple.lecteuraudio.data

/**
 * Titre et artiste déduits du nom de fichier quand le fichier n'a pas de tags
 * (« 13 Tu es puissant - Deborah Lukalu & Lord Lombo », « Apôtre Mohammed Sanogo_Je m'attends à toi »).
 * Les fichiers ne sont jamais modifiés : ce n'est qu'un affichage.
 */
object FileNameTags {
    private val HONORIFICS = listOf(
        "pasteur", "apôtre", "apotre", "prophète", "prophete", "évangéliste", "evangeliste", "rév", "rev.",
        "révérend", "reverend", "dr ", "dj ", "mc ", "frère", "frere", "sœur", "soeur", "maman", "papa", "bishop", "évêque",
    )
    private val ARTIST_HINTS = listOf("&", " feat", " ft.", " ft ", " x ", " et ", ",")

    data class Result(val title: String, val artist: String?)

    private fun looksLikeArtist(s: String): Int {
        val l = " " + s.lowercase() + " "
        var score = 0
        if (HONORIFICS.any { l.trimStart().startsWith(it) }) score += 3
        if (ARTIST_HINTS.any { l.contains(it) }) score += 2
        return score
    }

    fun parse(raw: String): Result {
        var name = raw.trim()
        // Numéro de piste en tête : « 13 », « 03. », « 7 - », « 12_ »
        name = name.replace(Regex("^\\d{1,3}\\s*[-._)]?\\s+"), "").replace(Regex("^\\d{1,3}[-._]"), "")
        // Mentions parasites
        name = name.replace(Regex("\\s*[\\[(](official|officiel|audio|video|vidéo|clip|lyrics?|paroles?|hd|hq)[^\\])]*[\\])]", RegexOption.IGNORE_CASE), "")
        val sep = when {
            name.contains(" - ") -> " - "
            name.contains(" – ") -> " – "
            name.contains("_") -> "_"
            else -> null
        }
        if (sep == null) return Result(clean(name), null)
        val parts = name.split(sep, limit = 2).map { clean(it) }
        if (parts.size < 2 || parts[0].isEmpty() || parts[1].isEmpty()) return Result(clean(name.replace('_', ' ')), null)
        val (a, b) = parts
        // Le côté qui ressemble le plus à un nom d'artiste ; à égalité, convention « Artiste - Titre »
        return if (looksLikeArtist(b) > looksLikeArtist(a)) Result(a, b) else Result(b, a)
    }

    private fun clean(s: String) = s.replace('_', ' ').replace(Regex("\\s+"), " ").trim()
}
