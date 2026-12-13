package com.exemple.lecteuraudio.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.Normalizer
import java.util.Locale

/** Réglages de la bibliothèque. */
object LibrarySettings {
    data class State(val hideDuplicates: Boolean = true, val scanOnStart: Boolean = true, val scanOnMount: Boolean = true, val resumeAfterCall: Boolean = true, val reduceInReverse: Boolean = true)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var prefs: SharedPreferences? = null

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("bibliotheque", Context.MODE_PRIVATE)
        prefs = p
        _state.value = State(p.getBoolean("hideDup", true), p.getBoolean("scanStart", true), p.getBoolean("scanMount", true), p.getBoolean("resumeCall", true), p.getBoolean("reduceRev", true))
    }

    fun update(transform: (State) -> State) {
        val s = transform(_state.value)
        _state.value = s
        prefs?.edit()?.putBoolean("hideDup", s.hideDuplicates)?.putBoolean("scanStart", s.scanOnStart)?.putBoolean("scanMount", s.scanOnMount)?.putBoolean("resumeCall", s.resumeAfterCall)?.putBoolean("reduceRev", s.reduceInReverse)?.apply()
    }
}

/**
 * Doublons : même titre (sans tenir compte des accents, de la casse, de la ponctuation
 * ni de l'extension) et même durée à la seconde près. Fréquent quand un même morceau est
 * présent dans plusieurs dossiers (Téléchargements, WhatsApp…).
 */
object Duplicates {
    private val ext = Regex("""\.(mp3|m4a|aac|flac|ogg|opus|wav|wma|ape)$""", RegexOption.IGNORE_CASE)
    private val nonAlnum = Regex("[^a-z0-9]+")

    fun key(title: String, durationMs: Long): String {
        val t = Normalizer.normalize(title.replace(ext, ""), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
            .replace(nonAlnum, "")
        return "$t|${(durationMs + 500) / 1000}"
    }

    fun key(t: Track) = key(t.title, t.durationMs)

    /** Garde la première occurrence de chaque titre. */
    fun filter(tracks: List<Track>): List<Track> {
        val seen = HashSet<String>()
        return tracks.filter { seen.add(key(it)) }
    }

    fun count(tracks: List<Track>): Int = tracks.size - filter(tracks).size
}
