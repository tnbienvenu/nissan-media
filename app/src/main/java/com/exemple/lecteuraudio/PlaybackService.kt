package com.exemple.lecteuraudio

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import android.view.KeyEvent
import androidx.core.content.IntentCompat
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.exemple.lecteuraudio.audio.EqAudioSink
import com.exemple.lecteuraudio.audio.EqualizerSettings
import com.exemple.lecteuraudio.normalization.LoudnessAnalyzer
import com.exemple.lecteuraudio.normalization.LoudnessSettings
import com.exemple.lecteuraudio.normalization.LoudnessStore
import com.exemple.lecteuraudio.normalization.TaggingExtractorsFactory
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Service de lecture : tourne en arrière-plan, gère la notification,
 * l'écran de verrouillage, le casque et le Bluetooth.
 */
private val NATIVE_KEYS = setOf(
    KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK,
    KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
)

class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var callResume: com.exemple.lecteuraudio.audio.CallResume? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        EqualizerSettings.init(this)
        com.exemple.lecteuraudio.data.LibrarySettings.init(this)
        com.exemple.lecteuraudio.audio.SoundSettings.init(this)
        LoudnessSettings.init(this)
        LoudnessStore.init(this)
        LoudnessAnalyzer.init(this)
        com.exemple.lecteuraudio.data.CoverStore.init(this)

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = EqAudioSink(context)
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            // Extracteurs marquant chaque piste, pour appliquer le bon gain de normalisation
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, TaggingExtractorsFactory()))
            .build()

        // Analyse anticipée : la piste en cours et la suivante sont mesurées avant d'être jouées
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED)) {
                    preAnalyze(player)
                }
            }
        })

        callResume = com.exemple.lecteuraudio.audio.CallResume(this, player)
        com.exemple.lecteuraudio.audio.ReverseGear.start(this)
        com.exemple.lecteuraudio.audio.ReverseDucker(serviceScope) { f -> player.volume = f }
        mediaSession = MediaSession.Builder(this, player)
            .setCallback(object : MediaSession.Callback {
                // Les pistes envoyées par l'interface portent leur adresse dans requestMetadata
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> {
                    val resolved = mediaItems.map { item ->
                        if (item.localConfiguration != null) item
                        else item.buildUpon().setUri(item.requestMetadata.mediaUri).build()
                    }.toMutableList()
                    return Futures.immediateFuture(resolved)
                }

                // Touches du volant / boîtier : journalisées, et codes non standard traduits
                override fun onMediaButtonEvent(
                    session: MediaSession,
                    controllerInfo: MediaSession.ControllerInfo,
                    intent: Intent,
                ): Boolean {
                    val e = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                        ?: return false
                    MediaKeys.record("Session", MediaKeys.describe(e))
                    val action = MediaKeys.actionFor(e.keyCode) ?: return false
                    // Codes standard (suivant, précédent, lecture/pause) : traitement natif de Media3
                    if (e.keyCode in NATIVE_KEYS) return false
                    if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) perform(session.player, action)
                    return true
                }
            })
            .build()

        broadcastReceiver = MediaKeys.registerBroadcasts(this) { a -> mediaSession?.player?.let { perform(it, a) } }

        // Tempo réglé dans l'écran Son
        serviceScope.launch {
            com.exemple.lecteuraudio.audio.SoundSettings.state.collect { s ->
                if (player.playbackParameters.speed != s.tempo) player.setPlaybackSpeed(s.tempo)
            }
        }
    }

    private val serviceScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

    private var broadcastReceiver: android.content.BroadcastReceiver? = null

    private fun perform(p: Player, a: MediaKeys.Action) {
        when (a) {
            MediaKeys.Action.NEXT -> p.seekToNext()
            MediaKeys.Action.PREVIOUS -> p.seekToPrevious()
            MediaKeys.Action.PLAY_PAUSE -> if (p.isPlaying) p.pause() else p.play()
            MediaKeys.Action.PLAY -> p.play()
            MediaKeys.Action.PAUSE -> p.pause()
        }
    }

    private fun preAnalyze(p: Player) {
        if (p.mediaItemCount == 0) return
        fun keyAt(i: Int): String? = p.getMediaItemAt(i).let {
            (it.localConfiguration?.uri ?: it.requestMetadata.mediaUri)?.toString()
        }
        keyAt(p.currentMediaItemIndex)?.let { LoudnessAnalyzer.request(it, urgentRequest = true) }
        val next = p.nextMediaItemIndex
        if (next != C.INDEX_UNSET) keyAt(next)?.let { LoudnessAnalyzer.request(it) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        serviceScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        broadcastReceiver?.let { runCatching { unregisterReceiver(it) } }
        broadcastReceiver = null
        callResume?.release(); callResume = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
