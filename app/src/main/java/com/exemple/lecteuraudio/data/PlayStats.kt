package com.exemple.lecteuraudio.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Favoris, nombre d'écoutes et dernière écoute de chaque titre (identifiant MediaStore).
 * Alimente les listes automatiques : Favoris, Les plus joués, Joués récemment.
 */
object PlayStats {
    data class State(
        val favorites: Set<String> = emptySet(),
        val counts: Map<String, Int> = emptyMap(),
        val lastPlayed: Map<String, Long> = emptyMap(),
    )

    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var lastRecorded: String? = null

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("statistiques", Context.MODE_PRIVATE)
        prefs = p
        val counts = HashMap<String, Int>()
        val last = HashMap<String, Long>()
        for ((k, v) in p.all) {
            when {
                k.startsWith("c_") && v is Int -> counts[k.drop(2)] = v
                k.startsWith("t_") && v is Long -> last[k.drop(2)] = v
            }
        }
        _state.value = State(p.getStringSet("favoris", emptySet())!!.toSet(), counts, last)
    }

    fun isFavorite(id: String?) = id != null && id in _state.value.favorites

    fun toggleFavorite(id: String?) {
        id ?: return
        val s = _state.value
        val fav = if (id in s.favorites) s.favorites - id else s.favorites + id
        _state.value = s.copy(favorites = fav)
        prefs?.edit()?.putStringSet("favoris", fav)?.apply()
    }

    /** Compte une écoute quand un nouveau titre démarre. */
    fun recordPlay(id: String?) {
        if (id == null || id == lastRecorded || id.toLongOrNull() == null) return
        lastRecorded = id
        val s = _state.value
        val n = (s.counts[id] ?: 0) + 1
        val now = System.currentTimeMillis()
        _state.value = s.copy(counts = s.counts + (id to n), lastPlayed = s.lastPlayed + (id to now))
        prefs?.edit()?.putInt("c_$id", n)?.putLong("t_$id", now)?.apply()
    }

    /** Listes automatiques, calculées à partir de la bibliothèque. */
    fun mostPlayed(tracks: List<Track>, s: State = _state.value, limit: Int = 50) =
        tracks.filter { (s.counts[it.id.toString()] ?: 0) > 0 }
            .sortedByDescending { s.counts[it.id.toString()] ?: 0 }.take(limit)

    fun recentlyPlayed(tracks: List<Track>, s: State = _state.value, limit: Int = 50) =
        tracks.filter { s.lastPlayed.containsKey(it.id.toString()) }
            .sortedByDescending { s.lastPlayed[it.id.toString()] ?: 0L }.take(limit)

    fun recentlyAdded(tracks: List<Track>, limit: Int = 50) =
        tracks.sortedByDescending { it.dateAdded }.take(limit)

    fun favorites(tracks: List<Track>, s: State = _state.value) =
        tracks.filter { it.id.toString() in s.favorites }
}
