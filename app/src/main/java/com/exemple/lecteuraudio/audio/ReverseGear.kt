package com.exemple.lecteuraudio.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.exemple.lecteuraudio.data.LibrarySettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Marche arrière. Android n'offre aucun signal standard : l'état vient (1) d'un bouton de test,
 * (2) des diffusions système connues des autoradios chinois, (3) de ce que le diagnostic permettra d'identifier.
 * Un journal des événements du boîtier (écran, USB, son, affichage…) sert à trouver le bon signal.
 */
object ReverseGear {
    /** −12 dB. */
    const val DUCK_FACTOR = 0.251f

    private val _active = MutableStateFlow(false)
    /** Vrai pendant une marche arrière (détectée ou simulée). */
    val active: StateFlow<Boolean> = _active
    private var manual = false
    private var detected = false

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log
    private val time = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)

    fun record(source: String, what: String) {
        _log.value = (listOf("${time.format(Date())}  $source : $what") + _log.value).take(60)
    }

    fun clearLog() { _log.value = emptyList() }

    private fun refresh() { _active.value = manual || detected }

    fun setManual(on: Boolean) { manual = on; record("Test", if (on) "marche arrière simulée" else "fin de la simulation"); refresh() }
    fun isManual() = manual

    /** Diffusions utilisées par divers autoradios / boîtiers pour signaler la marche arrière. */
    private val reverseActions = listOf(
        "android.intent.action.REVERSE", "android.intent.action.REVERSE_GEAR", "com.android.action.REVERSE",
        "autochips.intent.action.REVERSE", "com.microntek.canbus.reverse", "com.microntek.reverse",
        "com.syu.reverse", "com.zxwx.reverse", "com.cayboy.action.REVERSE", "android.intent.action.BACKCAR",
        "com.android.backcar", "com.hct.backcar", "com.carbit.reverse", "com.ottocast.reverse",
    )

    private val logOnlyActions = listOf(
        Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT,
        "android.app.action.ENTER_CAR_MODE", "android.app.action.EXIT_CAR_MODE",
        "android.hardware.usb.action.USB_STATE", "android.hardware.usb.action.USB_DEVICE_ATTACHED",
        "android.hardware.usb.action.USB_DEVICE_DETACHED", Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED,
        Intent.ACTION_HEADSET_PLUG, AudioManager.ACTION_AUDIO_BECOMING_NOISY, Intent.ACTION_CLOSE_SYSTEM_DIALOGS,
    )

    private var started = false

    @Synchronized
    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val action = i.action ?: return
                val extras = i.extras?.keySet()?.joinToString(", ") { "$it=${i.extras?.get(it)}" }.orEmpty()
                record("Diffusion", action.substringAfterLast('.') + if (extras.isNotEmpty()) "  [$extras]" else "")
                if (action in reverseActions) {
                    val upper = action.uppercase(Locale.ROOT)
                    val off = upper.endsWith("_OFF") || upper.contains("EXIT") || upper.contains("STOP")
                    var on = !off
                    i.extras?.keySet()?.forEach { k ->
                        val v = i.extras?.get(k)
                        if (v is Boolean && k.lowercase(Locale.ROOT).let { "rev" in it || "back" in it || "state" in it || "status" in it || "gear" in it }) on = v
                        if (v is Int && k.lowercase(Locale.ROOT).let { "rev" in it || "back" in it || "state" in it || "status" in it || "gear" in it }) on = v != 0
                    }
                    detected = on; refresh()
                }
            }
        }
        val filter = IntentFilter().also { f -> (reverseActions + logOnlyActions).forEach { f.addAction(it) } }
        runCatching { ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_EXPORTED) }

        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val main = Handler(Looper.getMainLooper())
        if (Build.VERSION.SDK_INT >= 31) runCatching {
            am.addOnModeChangedListener(ContextCompat.getMainExecutor(app)) { m ->
                record("Audio", "mode " + when (m) { 0 -> "NORMAL"; 1 -> "RINGTONE"; 2 -> "IN_CALL"; 3 -> "IN_COMMUNICATION"; else -> m.toString() })
            }
        }
        runCatching {
            am.registerAudioDeviceCallback(object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(d: Array<out AudioDeviceInfo>) { d.forEach { record("Audio", "sortie ajoutée : ${it.productName} (type ${it.type})") } }
                override fun onAudioDevicesRemoved(d: Array<out AudioDeviceInfo>) { d.forEach { record("Audio", "sortie retirée : ${it.productName} (type ${it.type})") } }
            }, main)
        }
        runCatching {
            (app.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).registerDisplayListener(object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(id: Int) = record("Affichage", "écran $id ajouté")
                override fun onDisplayRemoved(id: Int) = record("Affichage", "écran $id retiré")
                override fun onDisplayChanged(id: Int) {}
            }, main)
        }
        record("Diagnostic", "démarré")
    }
}

/**
 * Baisse le volume du lecteur de 12 dB en marche arrière : descente rapide, remontée progressive.
 * [apply] reçoit le facteur à appliquer (1 = volume normal).
 */
class ReverseDucker(scope: CoroutineScope, private val apply: (Float) -> Unit) {
    private var factor = 1f

    init {
        scope.launch {
            ReverseGear.active.collect { rev ->
                val target = if (rev && LibrarySettings.state.value.reduceInReverse) ReverseGear.DUCK_FACTOR else 1f
                val step = if (target < factor) 0.08f else 0.012f
                while (abs(factor - target) > 0.001f) {
                    factor = if (factor < target) minOf(target, factor + step) else maxOf(target, factor - step)
                    apply(factor)
                    delay(20)
                }
                factor = target; apply(factor)
            }
        }
    }
}
