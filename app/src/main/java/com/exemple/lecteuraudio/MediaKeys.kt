package com.exemple.lecteuraudio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Commandes du volant et des boîtiers multimédia (AI Box, autoradios Android).
 *
 * Selon l'appareil, « piste suivante / précédente » arrive sous des formes différentes :
 * - touche média standard envoyée à la session de lecture (gérée par Media3) ;
 * - autres codes de touche (SKIP, STEP, avance/retour rapide) ;
 * - touche envoyée à l'application au premier plan ;
 * - commande diffusée, façon autoradio (« com.android.music.musicservicecommand »).
 * Toutes ces formes sont reconnues ici, et journalisées pour l'écran de diagnostic.
 */
object MediaKeys {
    enum class Action { NEXT, PREVIOUS, PLAY_PAUSE, PLAY, PAUSE }

    /** Codes de touche traduits en action (en plus de ceux gérés nativement par Media3). */
    fun actionFor(keyCode: Int): Action? = when (keyCode) {
        KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD,
        KeyEvent.KEYCODE_MEDIA_STEP_FORWARD,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> Action.NEXT
        KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD,
        KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD,
        KeyEvent.KEYCODE_MEDIA_REWIND -> Action.PREVIOUS
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> Action.PLAY_PAUSE
        KeyEvent.KEYCODE_MEDIA_PLAY -> Action.PLAY
        KeyEvent.KEYCODE_MEDIA_PAUSE -> Action.PAUSE
        else -> null
    }

    // ---------- Journal pour l'écran de diagnostic ----------

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log
    private val time = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)

    fun record(source: String, what: String) {
        val line = "${time.format(Date())}  $source : $what"
        _log.value = (listOf(line) + _log.value).take(40)
    }

    fun clearLog() { _log.value = emptyList() }

    fun describe(e: KeyEvent): String {
        val name = KeyEvent.keyCodeToString(e.keyCode).removePrefix("KEYCODE_")
        val act = when (e.action) { KeyEvent.ACTION_DOWN -> "appui"; KeyEvent.ACTION_UP -> "relâché"; else -> "action ${e.action}" }
        val mapped = actionFor(e.keyCode)?.let { " → ${label(it)}" } ?: ""
        return "$name (${e.keyCode}) $act$mapped"
    }

    fun label(a: Action) = when (a) {
        Action.NEXT -> "suivant"
        Action.PREVIOUS -> "précédent"
        Action.PLAY_PAUSE -> "lecture/pause"
        Action.PLAY -> "lecture"
        Action.PAUSE -> "pause"
    }

    // ---------- Commandes diffusées (autoradios Android) ----------

    private val BROADCAST_ACTIONS = listOf(
        "com.android.music.musicservicecommand",
        "com.android.music.musicservicecommand.next",
        "com.android.music.musicservicecommand.previous",
        "com.android.music.musicservicecommand.togglepause",
        "com.android.music.musicservicecommand.pause",
        "com.android.music.musicservicecommand.play",
        "com.android.music.togglepause",
        "com.android.music.next",
        "com.android.music.previous",
    )

    /** Enregistre la réception des commandes diffusées ; [onAction] est appelé sur le fil principal. */
    fun registerBroadcasts(context: Context, onAction: (Action) -> Unit): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val action = intent.action ?: return
                val cmd = intent.getStringExtra("command") ?: action.substringAfterLast('.')
                val a = when (cmd.lowercase(Locale.ROOT)) {
                    "next" -> Action.NEXT
                    "previous", "prev" -> Action.PREVIOUS
                    "togglepause", "toggle" -> Action.PLAY_PAUSE
                    "pause", "stop" -> Action.PAUSE
                    "play" -> Action.PLAY
                    else -> null
                }
                record("Diffusion", "$action ${intent.getStringExtra("command") ?: ""}".trim() + (a?.let { " → ${label(it)}" } ?: ""))
                if (a != null) onAction(a)
            }
        }
        val filter = IntentFilter().apply { BROADCAST_ACTIONS.forEach { addAction(it) } }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        return receiver
    }
}
