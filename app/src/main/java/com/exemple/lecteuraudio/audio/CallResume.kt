package com.exemple.lecteuraudio.audio

import android.content.Context
import android.media.AudioManager
import android.os.Build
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

    private val playerListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) ReverseGear.record("Lecture", "coupée : focus audio perdu")
            interrupted = !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
        }
    }

    private val modeListener: Any? =
        if (Build.VERSION.SDK_INT >= 31) AudioManager.OnModeChangedListener { mode ->
            if (mode == AudioManager.MODE_NORMAL && interrupted && LibrarySettings.state.value.resumeAfterCall) {
                interrupted = false
                player.play()
            }
        } else null

    init {
        player.addListener(playerListener)
        if (Build.VERSION.SDK_INT >= 31) am.addOnModeChangedListener(executor, modeListener as AudioManager.OnModeChangedListener)
    }

    fun release() {
        player.removeListener(playerListener)
        if (Build.VERSION.SDK_INT >= 31) runCatching { am.removeOnModeChangedListener(modeListener as AudioManager.OnModeChangedListener) }
    }
}
