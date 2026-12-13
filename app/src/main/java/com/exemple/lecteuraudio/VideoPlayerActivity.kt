package com.exemple.lecteuraudio

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.exemple.lecteuraudio.audio.EqualizerSettings
import com.exemple.lecteuraudio.data.PlayGroups
import com.exemple.lecteuraudio.data.Playlist
import com.exemple.lecteuraudio.normalization.LoudnessAnalyzer
import com.exemple.lecteuraudio.normalization.LoudnessSettings
import com.exemple.lecteuraudio.normalization.LoudnessStore
import com.exemple.lecteuraudio.normalization.TaggingExtractorsFactory
import com.exemple.lecteuraudio.data.PlaylistRepository
import com.exemple.lecteuraudio.data.Video
import com.exemple.lecteuraudio.data.VideoRepository
import com.exemple.lecteuraudio.ui.LecteurTheme
import com.exemple.lecteuraudio.ui.VideoEntry
import com.exemple.lecteuraudio.ui.VideoListPanel
import com.exemple.lecteuraudio.video.GestureLayer
import com.exemple.lecteuraudio.video.LevelIndicator
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Lecteur vidéo plein écran.
 * - Égaliseur et liste de lecture en panneau latéral, sans quitter la vidéo.
 * - Glisser verticalement à gauche : luminosité ; à droite : volume.
 * - Le son de la vidéo passe par le même égaliseur haute résolution que la musique.
 *
 * Conteneurs : MP4, MKV, WebM, AVI, MOV, TS/M2TS, 3GP, FLV, MPEG-PS, OGG.
 * Vidéo : H.264, H.265/HEVC, VP8, VP9, AV1, MPEG-4, H.263 (selon les décodeurs de l'appareil).
 * Audio : AAC, MP3, Opus, Vorbis, FLAC + AC3, E-AC3, DTS, TrueHD via FFmpeg.
 * Sous-titres intégrés : SRT, ASS/SSA, WebVTT, PGS, DVB.
 */
class VideoPlayerActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_URIS = "uris"
        private const val EXTRA_TITLES = "titles"
        private const val EXTRA_START = "start"
        private const val EXTRA_RESTORE = "restore"
        private const val EXTRA_POSITION = "position"
        private const val PREFS = "positions_video"
        private const val LAST = "last_video"

        fun intent(context: Context, videos: List<Video>, startIndex: Int): Intent =
            Intent(context, VideoPlayerActivity::class.java)
                .putStringArrayListExtra(EXTRA_URIS, ArrayList(videos.map { it.uri.toString() }))
                .putStringArrayListExtra(EXTRA_TITLES, ArrayList(videos.map { it.title }))
                .putExtra(EXTRA_START, startIndex)

        /** Dernier lecteur utilisé : vrai si c'était la vidéo (sert au choix de l'écran de démarrage). */
        fun lastWasVideo(context: Context): Boolean =
            context.getSharedPreferences("last_player", Context.MODE_PRIVATE).getString("kind", null) == "VIDEO"

        /** Enregistre que c'est l'audio qui a été lu en dernier. */
        fun markAudio(context: Context) {
            context.applicationContext.getSharedPreferences("last_player", Context.MODE_PRIVATE).edit().putString("kind", "AUDIO").apply()
        }

        /** Intent qui rouvre la dernière vidéo, en pause, à la position où elle s'était arrêtée. */
        fun restoreIntent(context: Context): Intent? {
            val sp = context.getSharedPreferences(LAST, Context.MODE_PRIVATE)
            val raw = sp.getString("uris", null) ?: return null
            val uris = runCatching { org.json.JSONArray(raw) }.getOrNull() ?: return null
            val titles = runCatching { org.json.JSONArray(sp.getString("titles", "[]")) }.getOrNull()
            if (uris.length() == 0) return null
            return Intent(context, VideoPlayerActivity::class.java)
                .putStringArrayListExtra(EXTRA_URIS, ArrayList((0 until uris.length()).map { uris.getString(it) }))
                .putStringArrayListExtra(EXTRA_TITLES, ArrayList((0 until uris.length()).map { titles?.optString(it) ?: "" }))
                .putExtra(EXTRA_START, sp.getInt("index", 0))
                .putExtra(EXTRA_POSITION, sp.getLong("pos", 0L))
                .putExtra(EXTRA_RESTORE, true)
        }
    }

    /** Reprise au démarrage de l'application : la vidéo est chargée et laissée en pause, une seule fois. */
    private var restorePaused = false
    private var duckJob: kotlinx.coroutines.CoroutineScope? = null
    private var duckFactor = 1f
    private var videoBaseVolume = 1f
    private var callResume: com.exemple.lecteuraudio.audio.CallResume? = null

    /** Mémorise la file, la vidéo en cours et la position pour la reprise au prochain démarrage. */
    private fun saveLast(p: Player) {
        if (p.mediaItemCount == 0) return
        val uris = org.json.JSONArray(); val titles = org.json.JSONArray()
        for (i in 0 until p.mediaItemCount) {
            val m = p.getMediaItemAt(i)
            uris.put(m.localConfiguration?.uri?.toString() ?: m.mediaId)
            titles.put(m.mediaMetadata.title?.toString() ?: "")
        }
        getSharedPreferences(LAST, MODE_PRIVATE).edit()
            .putString("uris", uris.toString()).putString("titles", titles.toString())
            .putInt("index", p.currentMediaItemIndex).putLong("pos", p.currentPosition.coerceAtLeast(0L)).apply()
        getSharedPreferences("last_player", MODE_PRIVATE).edit().putString("kind", "VIDEO").apply()
    }

    private enum class Panel { NONE, LIST }

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var gestureLayer: GestureLayer
    private lateinit var titleView: TextView
    private lateinit var resizeButton: TextView
    private lateinit var repeatButton: TextView
    private lateinit var topBar: View
    private lateinit var scrim: View
    private lateinit var panelView: ComposeView
    private lateinit var brightnessIndicator: LevelIndicator
    private lateinit var volumeIndicator: LevelIndicator
    private lateinit var audio: AudioManager
    /** Voile sombre : assombrit l'image même quand l'appareil ignore la luminosité (AI Box, écran déporté). */
    private lateinit var dimView: View
    /** Passe au volume du lecteur si l'appareil ignore le volume système. */
    private var softwareVolume = false

    // État lu par les panneaux Compose
    private var panel by mutableStateOf(Panel.NONE)
    private var queue by mutableStateOf<List<VideoEntry>>(emptyList())
    private var currentIndex by mutableIntStateOf(0)

    private var savedIndex = -1
    private var savedPosition = C.TIME_UNSET
    private var resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
    private var brightness = -1f
    private var volumeLevel = -1f
    private var lastMediaId: String? = null

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            closePanel()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.exemple.lecteuraudio.ui.SkinSettings.init(this)
        com.exemple.lecteuraudio.ui.GlassSettings.init(this)
        EqualizerSettings.init(this)
        com.exemple.lecteuraudio.audio.SoundSettings.init(this)
        PlaylistRepository.init(this)
        LoudnessSettings.init(this)
        LoudnessStore.init(this)
        LoudnessAnalyzer.init(this)
        audio = getSystemService(AUDIO_SERVICE) as AudioManager

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        savedIndex = savedInstanceState?.getInt("index", -1) ?: -1
        savedPosition = savedInstanceState?.getLong("position", C.TIME_UNSET) ?: C.TIME_UNSET
        brightness = savedInstanceState?.getFloat("brightness", -1f) ?: -1f
        if (brightness >= 0f) window.attributes = window.attributes.also { it.screenBrightness = brightness }
        dimView = View(this).apply {
            setBackgroundColor(Color.BLACK)
            alpha = if (brightness >= 0f) dimFor(brightness) else 0f
            isClickable = false
            isFocusable = false
        }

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
        gestureLayer = GestureLayer(
            this,
            onBrightness = ::adjustBrightness,
            onVolume = ::adjustVolume,
            onEnd = ::endGesture,
        ).apply { addView(playerView, FrameLayout.LayoutParams(-1, -1)) }

        titleView = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            letterSpacing = 0.05f
        }
        resizeButton = pill("ADAPTER") { cycleResizeMode() }
        repeatButton = pill("") { toggleRepeatOne() }
        styleRepeatButton()
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(14), dp(16), dp(14))
            setBackgroundColor(0x99000000.toInt())
            addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(pill("LISTE") { openPanel(Panel.LIST) }, pillParams())
            addView(repeatButton, pillParams())
            addView(resizeButton, pillParams())
        }
        // Le titre et les boutons apparaissent en même temps que les commandes du lecteur
        playerView.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
            topBar.visibility = if (panel == Panel.NONE) visibility else View.GONE
        })

        brightnessIndicator = LevelIndicator(this, "LUMIÈRE")
        volumeIndicator = LevelIndicator(this, "VOLUME")

        scrim = View(this).apply {
            setBackgroundColor(0x66000000)
            visibility = View.GONE
            setOnClickListener { closePanel() }
        }
        panelView = ComposeView(this).apply {
            setBackgroundColor(0xF20D1117.toInt())
            visibility = View.GONE
            isClickable = true // les appuis dans le panneau ne traversent pas
            setContent {
                LecteurTheme {
                    // Texte clair par défaut dans les panneaux (sinon noir sur fond sombre)
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.material3.LocalContentColor provides androidx.compose.material3.MaterialTheme.colorScheme.onBackground
                    ) {
                    when (panel) {
                        Panel.LIST -> VideoListPanel(
                            queue = queue,
                            currentIndex = currentIndex,
                            onSelect = ::jumpTo,
                            onOpenPlaylist = ::openPlaylist,
                            onClose = { closePanel() },
                        )
                        Panel.NONE -> Unit
                    }
                    }
                }
            }
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(gestureLayer, FrameLayout.LayoutParams(-1, -1))
            addView(dimView, FrameLayout.LayoutParams(-1, -1))
            addView(brightnessIndicator, FrameLayout.LayoutParams(dp(64), dp(220), Gravity.START or Gravity.CENTER_VERTICAL)
                .apply { leftMargin = dp(40) })
            addView(volumeIndicator, FrameLayout.LayoutParams(dp(64), dp(220), Gravity.END or Gravity.CENTER_VERTICAL)
                .apply { rightMargin = dp(40) })
            addView(topBar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
            addView(scrim, FrameLayout.LayoutParams(-1, -1))
            addView(panelView, FrameLayout.LayoutParams(panelWidth(), -1, Gravity.END))
        }
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, backCallback)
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
        outState.putFloat("brightness", brightness)
    }

    /** Touches du volant pendant une vidéo : vidéo suivante / précédente, lecture / pause. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val action = MediaKeys.actionFor(event.keyCode)
        if (action != null) {
            MediaKeys.record("Vidéo", MediaKeys.describe(event))
            val p = player
            if (p != null) {
                if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) when (action) {
                    MediaKeys.Action.NEXT -> if (p.hasNextMediaItem()) jumpTo(p.nextMediaItemIndex)
                    MediaKeys.Action.PREVIOUS -> if (p.currentPosition > 5_000 || !p.hasPreviousMediaItem()) p.seekTo(0)
                        else jumpTo(p.previousMediaItemIndex)
                    MediaKeys.Action.PLAY_PAUSE -> if (p.isPlaying) p.pause() else p.play()
                    MediaKeys.Action.PLAY -> p.play()
                    MediaKeys.Action.PAUSE -> p.pause()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (panel != Panel.NONE) {
            panelView.layoutParams = panelView.layoutParams.also { it.width = panelWidth() }
        }
    }

    // ---------- Lecteur ----------

    @OptIn(UnstableApi::class)
    private fun initializePlayer() {
        if (player != null) return
        val items = buildItems()
        if (items.isEmpty()) { finish(); return }

        // Vidéos : son d'origine, sans égaliseur ni normalisation
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .build()
        }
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
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, TaggingExtractorsFactory()))
            .build()

        com.exemple.lecteuraudio.data.LibrarySettings.init(this)
        callResume = com.exemple.lecteuraudio.audio.CallResume(this, p)
        com.exemple.lecteuraudio.audio.ReverseGear.start(this)
        duckJob?.coroutineContext?.get(kotlinx.coroutines.Job)?.cancel()
        duckJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).also { sc ->
            com.exemple.lecteuraudio.audio.ReverseDucker(sc) { f -> duckFactor = f; p.volume = videoBaseVolume * f }
        }
        p.addListener(object : Player.Listener {
            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                titleView.text = mediaMetadata.title ?: ""
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) = refreshQueue(p)

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Vidéo précédente regardée jusqu'au bout : on oublie sa position
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    lastMediaId?.let { prefs().edit().remove(it).apply() }
                }
                lastMediaId = mediaItem?.mediaId
                refreshQueue(p)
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

        val startIndex = if (savedIndex >= 0) savedIndex.coerceIn(0, items.lastIndex)
            else intent.getIntExtra(EXTRA_START, 0).coerceIn(0, items.lastIndex)
        val restoring = intent.getBooleanExtra(EXTRA_RESTORE, false) && savedPosition == C.TIME_UNSET && savedIndex < 0
        val startPosition = if (savedPosition != C.TIME_UNSET) savedPosition
            else if (restoring) intent.getLongExtra(EXTRA_POSITION, 0L)
            else resumePosition(items[startIndex])

        playerView.player = p
        setupSkipButtons()
        p.setMediaItems(items, startIndex, startPosition)
        p.repeatMode = desiredRepeatMode(items.size)
        p.prepare()
        if (restoring) intent.removeExtra(EXTRA_RESTORE) else p.play()
        player = p
        saveLast(p)
        lastMediaId = items[startIndex].mediaId
        refreshQueue(p)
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
        saveLast(p)
        callResume?.release(); callResume = null
        duckJob?.coroutineContext?.get(kotlinx.coroutines.Job)?.cancel(); duckJob = null
        playerView.player = null
        p.release()
        player = null
    }

    private fun refreshQueue(p: Player) {
        queue = (0 until p.mediaItemCount).map { i ->
            val m = p.getMediaItemAt(i)
            val uri = m.localConfiguration?.uri
            VideoEntry(
                uri = uri,
                title = m.mediaMetadata.title?.toString() ?: "Vidéo",
                mediaStoreId = uri?.takeIf { it.authority == "media" }
                    ?.let { runCatching { ContentUris.parseId(it) }.getOrNull() }
                    ?.takeIf { it >= 0 },
            )
        }
        currentIndex = p.currentMediaItemIndex
    }

    /** Passe à une autre vidéo de la liste en cours, en reprenant où elle s'était arrêtée. */
    private fun jumpTo(index: Int) {
        val p = player ?: return
        if (index !in 0 until p.mediaItemCount) return
        rememberPosition(p)
        val pos = storedPosition(p.getMediaItemAt(index))
        if (pos == C.TIME_UNSET) p.seekToDefaultPosition(index) else p.seekTo(index, pos)
        p.play()
    }

    /** Remplace la liste en cours par une liste de lecture vidéo enregistrée. */
    private fun openPlaylist(playlist: Playlist) {
        lifecycleScope.launch {
            val all = runCatching { VideoRepository.loadVideos(this@VideoPlayerActivity) }.getOrDefault(emptyList())
            val byId = all.associateBy { it.id }
            val videos = playlist.itemIds.mapNotNull { byId[it] }
            if (videos.isEmpty()) {
                toast("La liste « ${playlist.name} » est vide")
                return@launch
            }
            startVideos(videos, "« ${playlist.name} »")
        }
    }

    private fun startVideos(videos: List<Video>, label: String) {
        val p = player ?: return
        rememberPosition(p)
        val items = videos.map { item(it.uri, it.title) }
        p.setMediaItems(items, 0, storedPosition(items[0]))
        p.repeatMode = desiredRepeatMode(items.size)
        p.prepare()
        p.play()
        // Pour retrouver cette liste si l'écran est recréé
        intent = intent(this@VideoPlayerActivity, videos, 0)
        savedIndex = -1
        savedPosition = C.TIME_UNSET
        lastMediaId = items[0].mediaId
        refreshQueue(p)
        toast("Lecture de $label")
    }

    /** Double appui sur Suivant / Précédent : première vidéo du dossier ou de la liste voisine. */
    private fun jumpVideoGroup(direction: Int) {
        lifecycleScope.launch {
            val all = runCatching { VideoRepository.loadVideos(this@VideoPlayerActivity) }.getOrDefault(emptyList())
            val groups = PlayGroups.video(all, PlaylistRepository.playlists.value)
            if (groups.size < 2) return@launch
            val byId = all.associateBy { it.id }
            val queueIds = queue.mapNotNull { it.mediaStoreId }
            val folder = queue.getOrNull(currentIndex)?.mediaStoreId?.let { byId[it]?.folder }
            val target = PlayGroups.neighbour(groups, PlayGroups.current(groups, queueIds, folder), direction) ?: return@launch
            val videos = target.ids.mapNotNull { byId[it] }
            if (videos.isNotEmpty()) startVideos(videos, "« ${target.name} »")
        }
    }

    /** Boutons Suivant / Précédent de la barre de lecture : appui simple = vidéo voisine, double = dossier ou liste voisine. */
    private fun setupSkipButtons() {
        var last = 0L
        fun click(direction: Int, single: () -> Unit) {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - last < 400L) { last = 0L; jumpVideoGroup(direction) } else { last = now; single() }
        }
        playerView.findViewById<View>(androidx.media3.ui.R.id.exo_next)?.setOnClickListener {
            click(+1) { player?.let { p -> if (p.hasNextMediaItem()) jumpTo(p.nextMediaItemIndex) } }
        }
        playerView.findViewById<View>(androidx.media3.ui.R.id.exo_prev)?.setOnClickListener {
            click(-1) {
                player?.let { p ->
                    if (p.currentPosition > 5_000 || !p.hasPreviousMediaItem()) p.seekTo(0) else jumpTo(p.previousMediaItemIndex)
                }
            }
        }
    }

    // ---------- Panneaux (égaliseur, liste) ----------

    private fun panelWidth(): Int =
        min(dp(440), (resources.displayMetrics.widthPixels * 0.92f).toInt())

    private fun openPanel(target: Panel) {
        panel = target
        playerView.hideController()
        topBar.visibility = View.GONE
        val w = panelWidth()
        panelView.layoutParams = panelView.layoutParams.also { it.width = w }
        scrim.visibility = View.VISIBLE
        panelView.visibility = View.VISIBLE
        panelView.translationX = w.toFloat()
        panelView.animate().translationX(0f).setDuration(200).start()
        gestureLayer.gesturesEnabled = false
        backCallback.isEnabled = true
    }

    private fun closePanel() {
        if (panel == Panel.NONE) return
        scrim.visibility = View.GONE
        gestureLayer.gesturesEnabled = true
        backCallback.isEnabled = false
        panelView.animate().translationX(panelView.width.toFloat()).setDuration(180).withEndAction {
            panelView.visibility = View.GONE
            panel = Panel.NONE
        }.start()
        hideSystemBars()
    }

    // ---------- Gestes : luminosité et volume ----------

    private fun adjustBrightness(delta: Float) {
        if (brightness < 0f) brightness = currentBrightness()
        brightness = (brightness + delta).coerceIn(0.01f, 1f)
        window.attributes = window.attributes.also { it.screenBrightness = brightness }
        dimView.alpha = dimFor(brightness)
        brightnessIndicator.show(brightness)
    }

    /** Assombrissement logiciel complémentaire (efficace même sans réglage matériel de l'écran). */
    private fun dimFor(b: Float) = ((1f - b) * 0.75f).coerceIn(0f, 0.75f)

    private fun currentBrightness(): Float {
        val w = window.attributes.screenBrightness
        if (w >= 0f) return w
        return runCatching {
            Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
        }.getOrDefault(0.5f).coerceIn(0.01f, 1f)
    }

    private fun adjustVolume(delta: Float) {
        val p = player
        if (audio.isVolumeFixed || softwareVolume) {
            // Appareil à volume fixe (certains autoradios) : on règle le volume du lecteur
            val v = (videoBaseVolume + delta).coerceIn(0f, 1f)
            videoBaseVolume = v
            p?.volume = v * duckFactor
            volumeIndicator.show(v)
            return
        }
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (volumeLevel < 0f) volumeLevel = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
        volumeLevel = (volumeLevel + delta * max).coerceIn(0f, max.toFloat())
        val idx = volumeLevel.roundToInt()
        if (idx != audio.getStreamVolume(AudioManager.STREAM_MUSIC)) {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, idx, 0) }
            // L'appareil a refusé le changement (boîtier relié à la voiture) : volume du lecteur
            if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) != idx) {
                softwareVolume = true
                MediaKeys.record("Vidéo", "volume système ignoré : réglage par le lecteur")
            }
        }
        volumeIndicator.show(idx / max.toFloat())
    }

    private fun endGesture() {
        volumeLevel = -1f // se recale sur les boutons de volume physiques au prochain geste
        brightnessIndicator.hideSoon()
        volumeIndicator.hideSoon()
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

    private fun storedPosition(item: MediaItem): Long {
        val pos = prefs().getLong(item.mediaId, -1L)
        return if (pos > 0) pos else C.TIME_UNSET
    }

    private fun resumePosition(item: MediaItem): Long {
        val pos = storedPosition(item)
        if (pos != C.TIME_UNSET) toast("Reprise de la lecture")
        return pos
    }

    // ---------- Répétition : dossier (par défaut) ou une seule vidéo ----------

    private var repeatOne: Boolean
        get() = getSharedPreferences("video_options", MODE_PRIVATE).getBoolean("repeat_one", false)
        set(v) { getSharedPreferences("video_options", MODE_PRIVATE).edit().putBoolean("repeat_one", v).apply() }

    /** « 1 vidéo » est prioritaire ; sinon la liste (le dossier) tourne en boucle. */
    private fun desiredRepeatMode(count: Int) = when {
        repeatOne -> Player.REPEAT_MODE_ONE
        count > 1 -> Player.REPEAT_MODE_ALL
        else -> Player.REPEAT_MODE_OFF
    }

    private fun toggleRepeatOne() {
        repeatOne = !repeatOne
        player?.let { it.repeatMode = desiredRepeatMode(it.mediaItemCount) }
        styleRepeatButton()
    }

    private fun styleRepeatButton() {
        val on = repeatOne
        repeatButton.text = if (on) "↻¹ 1 VIDÉO" else "↻ DOSSIER"
        repeatButton.setTextColor(if (on) Color.WHITE else 0xFF2F8CFF.toInt())
        repeatButton.background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), 0xFF2F8CFF.toInt())
            setColor(if (on) 0xFF2F8CFF.toInt() else 0x33000000)
        }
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

    private fun pill(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(0xFF2F8CFF.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        letterSpacing = 0.15f
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), 0xFF2F8CFF.toInt())
            setColor(0x33000000)
        }
        setOnClickListener { onClick() }
    }

    private fun pillParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply { marginStart = dp(8) }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
