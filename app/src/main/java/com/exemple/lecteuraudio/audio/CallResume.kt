package com.exemple.lecteuraudio.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import com.exemple.lecteuraudio.data.LibrarySettings

/**
 * Reprise automatique de la lecture après une interruption par un appel téléphonique (ou tout
 * autre usage prioritaire du son) : si la lecture a été coupée par perte du focus audio, elle
 * repart d'elle-même quand le téléphone redevient libre. Sans effet si la pause vient de l'utilisateur.
 */
class CallResume(context: Context, private val player: Player) {
    private val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val executor = ContextCompat.getMainExecutor(context)
    private var interrupted = false
    private val handler = Handler(Looper.getMainLooper())
    private var tries = 0

    private val playerListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) ReverseGear.record("Lecture", "coupée : focus audio perdu")
            interrupted = !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
            handler.removeCallbacks(poll)
            if (interrupted) { tries = 0; handler.postDelayed(poll, POLL_MS) }
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) ReverseGear.record("Lecture", "suspendue (raison $playbackSuppressionReason)")
        }
    }

    /**
     * Après une perte de focus définitive (appel, autre application), Android ne redonne pas le focus tout seul :
     * on vérifie toutes les 1,5 s si le téléphone est libre (mode audio normal) et si aucune autre application ne joue de musique et si le focus est de nouveau
     * accordé, puis on relance. S'arrête si l'utilisateur agit (lecture/pause) ou après 3 h.
     */
    private val poll: Runnable = object : Runnable {
        override fun run() {
            if (!interrupted) return
            if (++tries > MAX_TRIES) { interrupted = false; return }
            if (LibrarySettings.state.value.resumeAfterCall && am.mode == AudioManager.MODE_NORMAL && !am.isMusicActive && focusFree()) {
                interrupted = false
                ReverseGear.record("Lecture", "reprise automatique après interruption")
                player.play()
                return
            }
            handler.postDelayed(this, POLL_MS)
        }
    }

    /** Teste si le focus audio est accordé, sans le garder (le lecteur le redemandera lui-même). */
    private fun focusFree(): Boolean {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener { }
            .build()
        val granted = am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        am.abandonAudioFocusRequest(req)
        return granted
    }

    private val modeListener: Any? =
        if (Build.VERSION.SDK_INT >= 31) AudioManager.OnModeChangedListener { mode ->
            if (mode == AudioManager.MODE_NORMAL && interrupted && LibrarySettings.state.value.resumeAfterCall) {
                interrupted = false
                handler.removeCallbacks(poll)
                player.play()
            }
        } else null

    init {
        player.addListener(playerListener)
        if (Build.VERSION.SDK_INT >= 31) am.addOnModeChangedListener(executor, modeListener as AudioManager.OnModeChangedListener)
    }

    companion object {
        private const val POLL_MS = 1_500L
        private const val MAX_TRIES = 7_200
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        player.removeListener(playerListener)
        if (Build.VERSION.SDK_INT >= 31) runCatching { am.removeOnModeChangedListener(modeListener as AudioManager.OnModeChangedListener) }
    }
}
