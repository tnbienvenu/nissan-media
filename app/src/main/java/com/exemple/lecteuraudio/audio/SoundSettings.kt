package com.exemple.lecteuraudio.audio

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Réglages de son complémentaires à l'égaliseur : balance, largeur stéréo, mono, tempo,
 * volume du lecteur et réverbération. Lus sans verrou par le fil audio ([current]).
 */
object SoundSettings {

    data class State(
        /** −1 = tout à gauche, 0 = centre, +1 = tout à droite. */
        val balance: Float = 0f,
        /** Largeur stéréo : 0 = mono, 1 = normale, 2 = élargie. */
        val width: Float = 1f,
        val mono: Boolean = false,
        /** Vitesse de lecture (la hauteur des voix est conservée). */
        val tempo: Float = 1f,
        /** Volume propre au lecteur, 0..1 (utile quand le volume système est bloqué). */
        val volume: Float = 1f,
        val reverbEnabled: Boolean = false,
        val reverbMix: Float = 0.25f,
        val reverbSize: Float = 0.5f,
        val reverbDamping: Float = 0.5f,
        val reverbPreDelayMs: Float = 20f,
        val reverbWidth: Float = 1f,
        val reverbPreset: String = "Salle",
    )

    data class ReverbPreset(val mix: Float, val size: Float, val damping: Float, val preDelayMs: Float, val width: Float)

    val REVERB_PRESETS: Map<String, ReverbPreset> = linkedMapOf(
        "Petite pièce" to ReverbPreset(0.18f, 0.25f, 0.6f, 5f, 0.7f),
        "Salle" to ReverbPreset(0.25f, 0.5f, 0.5f, 20f, 1f),
        "Grande salle" to ReverbPreset(0.3f, 0.75f, 0.4f, 35f, 1f),
        "Cathédrale" to ReverbPreset(0.35f, 0.92f, 0.25f, 60f, 1f),
        "Plaque" to ReverbPreset(0.25f, 0.6f, 0.15f, 0f, 1f),
        "Voiture" to ReverbPreset(0.12f, 0.15f, 0.7f, 2f, 0.8f),
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    @Volatile
    var current: State = State()
        private set

    private var prefs: SharedPreferences? = null

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("son", Context.MODE_PRIVATE)
        prefs = p
        val d = State()
        val s = State(
            balance = p.getFloat("balance", d.balance),
            width = p.getFloat("width", d.width),
            mono = p.getBoolean("mono", d.mono),
            tempo = p.getFloat("tempo", d.tempo),
            volume = p.getFloat("volume", d.volume),
            reverbEnabled = p.getBoolean("reverb", d.reverbEnabled),
            reverbMix = p.getFloat("rvMix", d.reverbMix),
            reverbSize = p.getFloat("rvSize", d.reverbSize),
            reverbDamping = p.getFloat("rvDamp", d.reverbDamping),
            reverbPreDelayMs = p.getFloat("rvPre", d.reverbPreDelayMs),
            reverbWidth = p.getFloat("rvWidth", d.reverbWidth),
            reverbPreset = p.getString("rvPreset", d.reverbPreset) ?: d.reverbPreset,
        )
        _state.value = s
        current = s
    }

    fun update(transform: (State) -> State) {
        val s = transform(_state.value)
        _state.value = s
        current = s
        prefs?.edit()
            ?.putFloat("balance", s.balance)
            ?.putFloat("width", s.width)
            ?.putBoolean("mono", s.mono)
            ?.putFloat("tempo", s.tempo)
            ?.putFloat("volume", s.volume)
            ?.putBoolean("reverb", s.reverbEnabled)
            ?.putFloat("rvMix", s.reverbMix)
            ?.putFloat("rvSize", s.reverbSize)
            ?.putFloat("rvDamp", s.reverbDamping)
            ?.putFloat("rvPre", s.reverbPreDelayMs)
            ?.putFloat("rvWidth", s.reverbWidth)
            ?.putString("rvPreset", s.reverbPreset)
            ?.apply()
    }

    fun applyReverbPreset(name: String) {
        val p = REVERB_PRESETS[name] ?: return
        update {
            it.copy(
                reverbEnabled = true, reverbMix = p.mix, reverbSize = p.size, reverbDamping = p.damping,
                reverbPreDelayMs = p.preDelayMs, reverbWidth = p.width, reverbPreset = name,
            )
        }
    }

    fun resetTone() = update { it.copy(balance = 0f, width = 1f, mono = false, tempo = 1f, volume = 1f) }

    fun resetReverb() = update {
        val d = State()
        it.copy(reverbEnabled = false, reverbMix = d.reverbMix, reverbSize = d.reverbSize, reverbDamping = d.reverbDamping,
            reverbPreDelayMs = d.reverbPreDelayMs, reverbWidth = d.reverbWidth, reverbPreset = d.reverbPreset)
    }
}
