package com.exemple.lecteuraudio.data

/**
 * Ensemble de titres (ou de vidéos) que l'on peut enchaîner : un dossier ou une liste de lecture.
 * Un double appui sur Précédent / Suivant passe d'un ensemble à l'autre.
 */
data class PlayGroup(val name: String, val ids: List<Long>, val folder: String? = null)

object PlayGroups {

    /** Dossiers (ordre alphabétique, comme dans la bibliothèque), puis listes de lecture audio. */
    fun audio(tracks: List<Track>, playlists: List<Playlist>): List<PlayGroup> {
        val folders = tracks.groupBy { it.folder }.map { (name, t) ->
            PlayGroup(name, t.sortedBy { it.title.lowercase() }.map { it.id }, folder = name)
        }.sortedBy { it.name.lowercase() }
        val known = tracks.map { it.id }.toHashSet()
        return folders + lists(playlists, PlaylistKind.AUDIO, known)
    }

    fun video(videos: List<Video>, playlists: List<Playlist>): List<PlayGroup> {
        val folders = videos.groupBy { it.folder }.map { (name, v) ->
            PlayGroup(name, v.sortedBy { it.title.lowercase() }.map { it.id }, folder = name)
        }.sortedBy { it.name.lowercase() }
        val known = videos.map { it.id }.toHashSet()
        return folders + lists(playlists, PlaylistKind.VIDEO, known)
    }

    private fun lists(playlists: List<Playlist>, kind: PlaylistKind, known: Set<Long>) =
        playlists.filter { it.kind == kind }
            .map { PlayGroup(it.name, it.itemIds.filter { id -> id in known }) }
            .filter { it.ids.isNotEmpty() }

    /** Ensemble en cours de lecture : celui dont le contenu est la file actuelle, sinon le dossier du titre en cours. */
    fun current(groups: List<PlayGroup>, queueIds: List<Long>, currentFolder: String?): Int {
        val q = queueIds.toSet()
        val exact = groups.indexOfFirst { it.ids.toSet() == q }
        if (exact >= 0) return exact
        return groups.indexOfFirst { it.folder != null && it.folder == currentFolder }
    }

    /** Ensemble voisin, de façon circulaire. Sans ensemble courant : premier (suivant) ou dernier (précédent). */
    fun neighbour(groups: List<PlayGroup>, current: Int, direction: Int): PlayGroup? {
        if (groups.isEmpty()) return null
        val i = if (current < 0) (if (direction > 0) 0 else groups.lastIndex)
        else Math.floorMod(current + direction, groups.size)
        return groups[i]
    }
}
