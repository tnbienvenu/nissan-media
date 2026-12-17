package com.exemple.lecteuraudio.matinale

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Réglages de la matinale RFI (flash info vocal puis musique à la connexion Bluetooth de l'autoradio). */
data class MatinaleState(
    val enabled: Boolean = true,
    val playMusicAfter: Boolean = true,
    val deviceAddress: String = "",
    val deviceName: String = "",
    /** Début et fin de la plage horaire, en minutes depuis minuit. */
    val startMinutes: Int = 6 * 60,
    val endMinutes: Int = 10 * 60,
    val delaySeconds: Int = 10,
    val repeatGuardMinutes: Int = 120,
    /** Journaux parlés à jouer : Afrique d'abord, puis Monde. */
    val playAfrica: Boolean = true,
    val playWorld: Boolean = true,
    /** Durée maximale de chaque journal en minutes ; 0 = en entier. */
    val maxJournalMinutes: Int = 20,
    val maxAfrica: Int = 5,
    val maxWorld: Int = 5,
    val ttsRate: Float = 1.0f,
    /** Dernière exécution réussie (automatique ou test), en millisecondes. 0 = jamais. */
    val lastRunMs: Long = 0L,
    /** Derniers lancements, du plus récent au plus ancien. */
    val history: List<String> = emptyList(),
)

object MatinaleSettings {
    private val _state = MutableStateFlow(MatinaleState())
    val state: StateFlow<MatinaleState> = _state
    private var prefs: SharedPreferences? = null
    private val dateFormat = SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE)

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("matinale", Context.MODE_PRIVATE)
        prefs = p
        val d = MatinaleState()
        val history = runCatching {
            val a = JSONArray(p.getString("history", "[]"))
            (0 until a.length()).map { a.getString(it) }
        }.getOrDefault(emptyList())
        _state.value = MatinaleState(
            enabled = p.getBoolean("enabled", d.enabled),
            playMusicAfter = p.getBoolean("music", d.playMusicAfter),
            deviceAddress = p.getString("addr", "") ?: "",
            deviceName = p.getString("name", "") ?: "",
            startMinutes = p.getInt("start", d.startMinutes),
            endMinutes = p.getInt("end", d.endMinutes),
            delaySeconds = p.getInt("delay", d.delaySeconds).coerceIn(0, 20),
            repeatGuardMinutes = p.getInt("guard", d.repeatGuardMinutes).coerceIn(0, 1440),
            playAfrica = p.getBoolean("playAfrica", d.playAfrica),
            playWorld = p.getBoolean("playWorld", d.playWorld),
            maxJournalMinutes = p.getInt("maxJournal", d.maxJournalMinutes).coerceIn(0, 60),
            maxAfrica = p.getInt("maxAfrica", d.maxAfrica).coerceIn(0, 10),
            maxWorld = p.getInt("maxWorld", d.maxWorld).coerceIn(0, 10),
            ttsRate = p.getFloat("rate", d.ttsRate).coerceIn(0.8f, 1.4f),
            lastRunMs = p.getLong("lastRun", 0L),
            history = history,
        )
    }

    private fun save(s: MatinaleState) {
        prefs?.edit()
            ?.putBoolean("enabled", s.enabled)?.putBoolean("music", s.playMusicAfter)
            ?.putString("addr", s.deviceAddress)?.putString("name", s.deviceName)
            ?.putInt("start", s.startMinutes)?.putInt("end", s.endMinutes)
            ?.putInt("delay", s.delaySeconds)?.putInt("guard", s.repeatGuardMinutes)
            ?.putBoolean("playAfrica", s.playAfrica)?.putBoolean("playWorld", s.playWorld)?.putInt("maxJournal", s.maxJournalMinutes)
            ?.putInt("maxAfrica", s.maxAfrica)?.putInt("maxWorld", s.maxWorld)
            ?.putFloat("rate", s.ttsRate)?.putLong("lastRun", s.lastRunMs)
            ?.putString("history", JSONArray(s.history).toString())
            ?.apply()
    }

    @Synchronized
    fun update(transform: (MatinaleState) -> MatinaleState) {
        val s = transform(_state.value)
        _state.value = s
        save(s)
    }

    /** Ajoute une ligne à l'historique (20 lignes au plus). */
    fun addHistory(line: String) = update { it.copy(history = (listOf("${dateFormat.format(Date())}  $line") + it.history).take(20)) }

    /** Mémorise une exécution réussie : sert à l'anti-répétition. */
    fun markRun(nowMs: Long = System.currentTimeMillis()) = update { it.copy(lastRunMs = nowMs) }
}

/** Règles de déclenchement automatique, sans dépendance Android pour pouvoir être testées. */
object MatinaleRules {
    /** Vrai si [minuteOfDay] est dans la plage [start, end] ; gère une plage qui passe minuit. */
    fun inWindow(minuteOfDay: Int, start: Int, end: Int): Boolean =
        if (start <= end) minuteOfDay in start..end else minuteOfDay >= start || minuteOfDay <= end

    /** Vrai si la dernière exécution date de moins de [guardMinutes] minutes. */
    fun tooSoon(lastRunMs: Long, nowMs: Long, guardMinutes: Int): Boolean =
        lastRunMs > 0L && guardMinutes > 0 && nowMs - lastRunMs < guardMinutes * 60_000L && nowMs >= lastRunMs

    /** L'appareil connecté est-il l'autoradio choisi ? Adresse prioritaire, sinon le nom. */
    fun sameDevice(savedAddress: String, savedName: String, address: String?, name: String?): Boolean = when {
        savedAddress.isNotBlank() -> savedAddress.equals(address, ignoreCase = true)
        savedName.isNotBlank() -> savedName.equals(name, ignoreCase = true)
        else -> false
    }

    fun formatMinutes(m: Int): String = "%02d:%02d".format(m / 60, m % 60)
}
