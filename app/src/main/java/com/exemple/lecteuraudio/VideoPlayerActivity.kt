package com.exemple.lecteuraudio

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.exemple.lecteuraudio.data.Video

/**
 * Lecteur vidéo plein écran.
 * Conteneurs : MP4, MKV, WebM, AVI, MOV, TS/M2TS, 3GP, FLV, MPEG-PS, OGG.
 * Vidéo : H.264, H.265/HEVC, VP8, VP9, AV1, MPEG-4, H.263 (selon les décodeurs du téléphone).
 * Audio : AAC, MP3, Opus, Vorbis, FLAC + AC3, E-AC3, DTS, TrueHD via FFmpeg.
 * Sous-titres intégrés : SRT, ASS/SSA, WebVTT, PGS, DVB.
 */
class VideoPlayerActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_URIS = "uris"
        private const val EXTRA_TITLES = "titles"
        private const val EXTRA_START = "start"
        private const val PREFS = "positions_video"

        fun intent(context: Context, videos: List<Video>, startIndex: Int): Intent =
            Intent(context, VideoPlayerActivity::class.java)
                .putStringArrayListExtra(EXTRA_URIS, ArrayList(videos.map { it.uri.toString() }))
                .putStringArrayListExtra(EXTRA_TITLES, ArrayList(videos.map { it.title }))
                .putExtra(EXTRA_START, startIndex)
    }

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var titleView: TextView
    private lateinit var resizeButton: TextView
    private lateinit var topBar: View

    private var savedIndex = -1
    private var savedPosition = C.TIME_UNSET
    private var resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        savedIndex = savedInstanceState?.getInt("index", -1) ?: -1
        savedPosition = savedInstanceState?.getLong("position", C.TIME_UNSET) ?: C.TIME_UNSET

        playerView = PlayerView(this).apply {
            setBackgroundColor(Color.BLACK)
            setShowSubtitleButton(true)
            setShowNextButton(true)
            setShowPreviousButton(true)
            setShowFastForwardButton(true)
            setShowRewindButton(true)
            controllerShowTimeoutMs = 3500
            keepScreenOn = true
            resizeMode = this@VideoPlayerActivity.resizeMode
        }

        titleView = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            letterSpacing = 0.05f
        }
        resizeButton = TextView(this).apply {
            text = "ADAPTER"
            setTextColor(0xFF2F8CFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            letterSpacing = 0.2f
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), 0xFF2F8CFF.toInt())
            }
            setOnClickListener { cycleResizeMode() }
        }
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
            setBackgroundColor(0x99000000.toInt())
            addView(titleView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(resizeButton)
        }

        // Le titre et le bouton de cadrage apparaissent en même temps que les commandes
        playerView.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
            topBar.visibility = visibility
        })

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(playerView, FrameLayout.LayoutParams(-1, -1))
            addView(topBar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        }
        setContentView(root)
        hideSystemBars()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        savedIndex = -1
        savedPosition = C.TIME_UNSET
        releasePlayer()
        initializePlayer()
    }

    override fun onStart() {
        super.onStart()
        initializePlayer()
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }

    override fun onStop() {
        releasePlayer()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("index", savedIndex)
        outState.putLong("position", savedPosition)
    }

    @OptIn(UnstableApi::class)
    private fun initializePlayer() {
        if (player != null) return
        val items = buildItems()
        if (items.isEmpty()) { finish(); return }

        val renderersFactory = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true) // essaie un autre décodeur si le premier échoue

        val p = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true, // met la musique en pause pendant la vidéo
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

        p.addListener(object : Player.Listener {
            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                titleView.text = mediaMetadata.title ?: ""
            }

            override fun onPlayerError(error: PlaybackException) {
                val name = p.currentMediaItem?.mediaMetadata?.title ?: "Cette vidéo"
                Toast.makeText(
                    this@VideoPlayerActivity,
                    "« $name » : format non pris en charge par cet appareil",
                    Toast.LENGTH_LONG,
                ).show()
                if (p.hasNextMediaItem()) {
                    p.seekToNextMediaItem()
                    p.prepare()
                    p.play()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) forgetPosition(p.currentMediaItem)
            }
        })

        val startIndex = if (savedIndex >= 0) savedIndex
            else intent.getIntExtra(EXTRA_START, 0).coerceIn(0, items.lastIndex)
        val startPosition = if (savedPosition != C.TIME_UNSET) savedPosition
            else resumePosition(items[startIndex])

        playerView.player = p
        p.setMediaItems(items, startIndex, startPosition)
        p.prepare()
        p.play()
        player = p
    }

    private fun buildItems(): List<MediaItem> {
        val uris = intent.getStringArrayListExtra(EXTRA_URIS)
        val titles = intent.getStringArrayListExtra(EXTRA_TITLES)
        if (!uris.isNullOrEmpty()) {
            return uris.mapIndexed { i, u -> item(Uri.parse(u), titles?.getOrNull(i)) }
        }
        // Ouverture depuis une autre application (gestionnaire de fichiers…)
        val data = intent.data ?: return emptyList()
        return listOf(item(data, data.lastPathSegment?.substringAfterLast('/')))
    }

    private fun item(uri: Uri, title: String?) = MediaItem.Builder()
        .setUri(uri)
        .setMediaId(uri.toString())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title ?: "Vidéo").build())
        .build()

    private fun releasePlayer() {
        val p = player ?: return
        savedIndex = p.currentMediaItemIndex
        savedPosition = p.currentPosition
        rememberPosition(p)
        playerView.player = null
        p.release()
        player = null
    }

    // ---------- Reprise de lecture là où on s'était arrêté ----------

    private fun prefs() = getSharedPreferences(PREFS, MODE_PRIVATE)

    private fun rememberPosition(p: Player) {
        val id = p.currentMediaItem?.mediaId ?: return
        val pos = p.currentPosition
        val dur = p.duration
        if (pos > 10_000 && (dur <= 0 || pos < dur - 15_000)) prefs().edit().putLong(id, pos).apply()
        else prefs().edit().remove(id).apply()
    }

    private fun forgetPosition(item: MediaItem?) {
        item?.mediaId?.let { prefs().edit().remove(it).apply() }
    }

    private fun resumePosition(item: MediaItem): Long {
        val pos = prefs().getLong(item.mediaId, -1L)
        if (pos > 0) Toast.makeText(this, "Reprise de la lecture", Toast.LENGTH_SHORT).show()
        return if (pos > 0) pos else C.TIME_UNSET
    }

    // ---------- Affichage ----------

    @OptIn(UnstableApi::class)
    private fun cycleResizeMode() {
        resizeMode = when (resizeMode) {
            AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        playerView.resizeMode = resizeMode
        resizeButton.text = when (resizeMode) {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "REMPLIR"
            AspectRatioFrameLayout.RESIZE_MODE_FILL -> "ÉTIRER"
            else -> "ADAPTER"
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
