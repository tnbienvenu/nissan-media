package com.exemple.lecteuraudio.audio

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/**
 * Réglages de l'égaliseur, partagés entre l'interface et le moteur audio.
 * L'état est immuable : le thread audio lit [current] sans verrou.
 */
object EqualizerSettings {

    val FREQUENCIES = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    const val MAX_DB = 12f

    data class State(
        val enabled: Boolean = true,
        val bands: List<Float> = List(10) { 0f },
        val preampDb: Float = 0f,
        val bassDb: Float = 0f,
        val trebleDb: Float = 0f,
        val presetName: String = "Plat",
        val autoHeadroom: Boolean = true,
    )

    val PRESETS: Map<String, FloatArray> = linkedMapOf(
        "Plat" to floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        "Basses+" to floatArrayOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f),
        "Rock" to floatArrayOf(5f, 4f, 2f, 0f, -1f, -1f, 1f, 3f, 4f, 5f),
        "Pop" to floatArrayOf(-1f, 1f, 3f, 4f, 3f, 1f, 0f, -1f, -1f, -1f),
        "Jazz" to floatArrayOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f),
        "Classique" to floatArrayOf(4f, 3f, 2f, 1f, -1f, -1f, 0f, 2f, 3f, 4f),
        "Électro" to floatArrayOf(5f, 4f, 1f, 0f, -2f, 1f, 0f, 2f, 4f, 5f),
        "Voix" to floatArrayOf(-2f, -1f, 0f, 2f, 4f, 4f, 3f, 1f, 0f, -1f),
        "Aigus+" to floatArrayOf(0f, 0f, 0f, 0f, 0f, 1f, 2f, 4f, 5f, 6f),
        "Loudness" to floatArrayOf(5f, 3f, 0f, 0f, -1f, 0f, -1f, 1f, 4f, 5f),
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    /** Lu par le thread audio. */
    @Volatile
    var current: State = State()
        private set

    private var prefs: SharedPreferences? = null

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("egaliseur", Context.MODE_PRIVATE)
        prefs = p
        val bands = p.getString("bands", null)
            ?.split(",")?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 10 } ?: List(10) { 0f }
        val s = State(
            enabled = p.getBoolean("enabled", true),
            bands = bands,
            preampDb = p.getFloat("preamp", 0f),
            bassDb = p.getFloat("bass", 0f),
            trebleDb = p.getFloat("treble", 0f),
            presetName = p.getString("preset", "Plat") ?: "Plat",
            autoHeadroom = p.getBoolean("autoHeadroom", true),
        )
        _state.value = s
        current = s
    }

    fun update(transform: (State) -> State) {
        val s = transform(_state.value)
        _state.value = s
        current = s
        prefs?.edit()
            ?.putBoolean("enabled", s.enabled)
            ?.putString("bands", s.bands.joinToString(","))
            ?.putFloat("preamp", s.preampDb)
            ?.putFloat("bass", s.bassDb)
            ?.putFloat("treble", s.trebleDb)
            ?.putString("preset", s.presetName)
            ?.putBoolean("autoHeadroom", s.autoHeadroom)
            ?.apply()
    }

    private fun half(v: Float) = (v * 2f).roundToInt() / 2f

    fun setBand(index: Int, db: Float) = update { s ->
        s.copy(
            bands = s.bands.toMutableList().also { it[index] = half(db) },
            presetName = "Personnalisé",
        )
    }

    fun applyPreset(name: String) {
        val values = PRESETS[name] ?: return
        update { it.copy(bands = values.toList(), presetName = name) }
    }

    fun reset() = update { State(enabled = it.enabled, autoHeadroom = it.autoHeadroom) }
}
