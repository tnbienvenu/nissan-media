package com.exemple.lecteuraudio

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.exemple.lecteuraudio.audio.EqualizerSettings
import com.exemple.lecteuraudio.data.LibraryViewModel
import com.exemple.lecteuraudio.data.PlaylistRepository
import com.exemple.lecteuraudio.ui.EqualizerScreen
import com.exemple.lecteuraudio.ui.HomeScreen
import com.exemple.lecteuraudio.ui.LecteurTheme
import com.exemple.lecteuraudio.ui.NowPlayingScreen
import com.exemple.lecteuraudio.ui.PlayerConnection
import com.exemple.lecteuraudio.ui.SettingsScreen
import com.exemple.lecteuraudio.ui.AboutScreen
import com.exemple.lecteuraudio.ui.TrackGroupScreen
import com.exemple.lecteuraudio.data.CoverStore
import com.exemple.lecteuraudio.normalization.LoudnessAnalyzer
import com.exemple.lecteuraudio.normalization.LoudnessSettings
import com.exemple.lecteuraudio.normalization.LoudnessStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Touches journalisées en plus des touches média (volume, flèches du boîtier). */
private val DIAG_KEYS = setOf(
    android.view.KeyEvent.KEYCODE_VOLUME_UP, android.view.KeyEvent.KEYCODE_VOLUME_DOWN,
    android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
    android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN,
    android.view.KeyEvent.KEYCODE_ENTER, android.view.KeyEvent.KEYCODE_DPAD_CENTER,
)

private enum class Screen { HOME, NOW_PLAYING, EQUALIZER, SETTINGS, ABOUT, GROUP, MATINALE }

class MainActivity : ComponentActivity() {

    companion object { const val EXTRA_OPEN_TAB = "open_tab" }

    /** Raccourci « Dossiers » du lanceur : ouvre la bibliothèque sur l'onglet demandé. */
    private fun applyShortcut(i: Intent?) {
        val tab = i?.getStringExtra(EXTRA_OPEN_TAB) ?: return
        com.exemple.lecteuraudio.ui.UiPrefs.put(this, "libtab", tab)
        com.exemple.lecteuraudio.ui.UiPrefs.put(this, "section", "MUSIQUE")
        com.exemple.lecteuraudio.ui.UiPrefs.put(this, "screen", "HOME")
        i.removeExtra(EXTRA_OPEN_TAB)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasExtra(EXTRA_OPEN_TAB)) { applyShortcut(intent); recreate() }
    }

    private val player = PlayerConnection()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        EqualizerSettings.init(this)
        com.exemple.lecteuraudio.audio.SoundSettings.init(this)
        PlaylistRepository.init(this)
        LoudnessSettings.init(this)
        LoudnessStore.init(this)
        LoudnessAnalyzer.init(this)
        CoverStore.init(this)
        com.exemple.lecteuraudio.data.LibrarySettings.init(this)
        com.exemple.lecteuraudio.data.PlayStats.init(this)
        com.exemple.lecteuraudio.ui.GlassSettings.init(this)
        com.exemple.lecteuraudio.ui.SkinSettings.init(this)
        applyShortcut(intent)
        com.exemple.lecteuraudio.matinale.MatinaleSettings.init(this)
        com.exemple.lecteuraudio.audio.ReverseGear.start(this)
        setContent { LecteurTheme { App(player) } }
    }

    override fun onStart() {
        super.onStart()
        player.connect(this)
    }

    /** Touches du volant reçues quand l'application est au premier plan. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val action = MediaKeys.actionFor(event.keyCode)
        if (action != null || event.keyCode in DIAG_KEYS) MediaKeys.record("Écran principal", MediaKeys.describe(event))
        val c = player.controller
        if (action != null && c != null) {
            if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) when (action) {
                MediaKeys.Action.NEXT -> c.seekToNext()
                MediaKeys.Action.PREVIOUS -> c.seekToPrevious()
                MediaKeys.Action.PLAY_PAUSE -> if (c.isPlaying) c.pause() else c.play()
                MediaKeys.Action.PLAY -> c.play()
                MediaKeys.Action.PAUSE -> c.pause()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        com.exemple.lecteuraudio.audio.ReverseGear.record("Écran", if (hasFocus) "l'application a le focus" else "l'application perd le focus")
    }

    override fun onStop() {
        player.disconnect()
        super.onStop()
    }
}

private fun isGranted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

@Composable
private fun App(player: PlayerConnection, vm: LibraryViewModel = viewModel()) {
    val context = LocalContext.current
    // Au démarrage à froid : l'écran affiché à la fermeture (lecteur ou bibliothèque)
    val hadSavedScreen = remember { com.exemple.lecteuraudio.ui.UiPrefs.get(context, "screen") != null }
    var screen by rememberSaveable {
        mutableStateOf(
            if (StartState.done) Screen.HOME
            else com.exemple.lecteuraudio.ui.UiPrefs.get(context, "screen")?.let { runCatching { Screen.valueOf(it) }.getOrNull() } ?: Screen.HOME
        )
    }
    LaunchedEffect(screen) {
        val main = when (screen) {
            Screen.HOME, Screen.SETTINGS, Screen.ABOUT, Screen.MATINALE -> Screen.HOME
            else -> Screen.NOW_PLAYING
        }
        com.exemple.lecteuraudio.ui.UiPrefs.put(context, "screen", main.name)
    }
    var beforeEq by rememberSaveable { mutableStateOf(Screen.HOME) }
    var shownGroup by remember { mutableStateOf<com.exemple.lecteuraudio.ui.TrackGroup?>(null) }

    val audioPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                          else Manifest.permission.READ_EXTERNAL_STORAGE
    val videoPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO
                          else Manifest.permission.READ_EXTERNAL_STORAGE
    val permissions = remember {
        if (Build.VERSION.SDK_INT >= 33) arrayOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.POST_NOTIFICATIONS,
        ) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    var musicGranted by remember { mutableStateOf(isGranted(context, audioPermission)) }
    var videoGranted by remember { mutableStateOf(isGranted(context, videoPermission)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        musicGranted = isGranted(context, audioPermission)
        videoGranted = isGranted(context, videoPermission)
    }
    LaunchedEffect(Unit) { if (!musicGranted || !videoGranted) launcher.launch(permissions) }
    LaunchedEffect(musicGranted) { if (musicGranted) vm.load() }
    LaunchedEffect(videoGranted) { if (videoGranted) vm.loadVideos() }
    // Rescannage automatique : au démarrage, puis à la connexion d'une clé USB ou d'une carte SD
    val libCfg by com.exemple.lecteuraudio.data.LibrarySettings.state.collectAsStateWithLifecycle()
    LaunchedEffect(musicGranted) {
        if (musicGranted && libCfg.scanOnStart && !StartState.scanned) {
            StartState.scanned = true
            com.exemple.lecteuraudio.ui.rescanLibrary(context, silent = true) { vm.load(); vm.loadVideos() }
        }
    }
    DisposableEffect(musicGranted, libCfg.scanOnMount) {
        if (!musicGranted || !libCfg.scanOnMount) return@DisposableEffect onDispose {}
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                com.exemple.lecteuraudio.ui.rescanLibrary(context, silent = true) { vm.load(); vm.loadVideos() }
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED); addDataScheme("file")
        }
        runCatching { androidx.core.content.ContextCompat.registerReceiver(context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_EXPORTED) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    // Au démarrage : écran lecteur avec la dernière piste chargée (en pause), sinon la bibliothèque
    val libTracks by vm.tracks.collectAsStateWithLifecycle()
    LaunchedEffect(libTracks) { player.library = libTracks }
    LaunchedEffect(player.controller, libTracks) {
        if (StartState.done || player.controller == null || libTracks.isEmpty()) return@LaunchedEffect
        StartState.done = true
        val restored = player.restoreLast(libTracks.associateBy { it.id }, com.exemple.lecteuraudio.data.PlayStats.recentlyPlayed(libTracks, limit = 1).firstOrNull())
        // Rien à reprendre : bibliothèque ; première ouverture avec une piste reprise : lecteur
        if (!restored) { if (screen == Screen.NOW_PLAYING) screen = Screen.HOME }
        else if (!hadSavedScreen) screen = Screen.NOW_PLAYING
    }
    // Dernier lecteur utilisé = vidéo : on rouvre le lecteur vidéo, chargé de la dernière vidéo, en pause, à sa position
    LaunchedEffect(Unit) {
        if (StartState.videoChecked) return@LaunchedEffect
        StartState.videoChecked = true
        if (com.exemple.lecteuraudio.VideoPlayerActivity.lastWasVideo(context)) {
            com.exemple.lecteuraudio.VideoPlayerActivity.restoreIntent(context)?.let { runCatching { context.startActivity(it) } }
        }
    }
    // Position sauvegardée régulièrement pour la reprise
    LaunchedEffect(player.controller) { while (true) { kotlinx.coroutines.delay(5000); player.saveState() } }

    val openEq = { beforeEq = screen; screen = Screen.EQUALIZER }

    // Fond « verre liquide » : pochette floue derrière toute l'interface
    com.exemple.lecteuraudio.ui.GlassBackdrop(player.currentUri)
    // Bleu nuit : fond noir derrière le lecteur, et barre d'état (heure, réseau) toujours noire
    if (com.exemple.lecteuraudio.ui.LocalSkin.current.vinyl) {
        if (screen == Screen.NOW_PLAYING) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black))
        Box(
            Modifier.fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(androidx.compose.ui.graphics.Color.Black)
        )
    }
    // Blue Silver Glass : le fond du lecteur paysage couvre aussi la zone des barres système
    if (screen == Screen.NOW_PLAYING && com.exemple.lecteuraudio.ui.LocalSkin.current.bsg &&
        androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    ) com.exemple.lecteuraudio.ui.BsgBackground()
    Surface(
        color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars),
    ) {
        when (screen) {
            Screen.HOME -> HomeScreen(
                vm = vm,
                player = player,
                musicGranted = musicGranted,
                videoGranted = videoGranted,
                onRequestPermission = { launcher.launch(permissions) },
                onOpenPlayer = { screen = Screen.NOW_PLAYING },
                onOpenEqualizer = openEq,
                onOpenSettings = { screen = Screen.SETTINGS },
                onOpenAbout = { screen = Screen.ABOUT },
            )
            Screen.NOW_PLAYING -> {
                BackHandler { screen = Screen.HOME }
                val tracks by vm.tracks.collectAsStateWithLifecycle()
                val current = tracks.find { it.id.toString() == player.currentMediaId }
                NowPlayingScreen(
                    player, current, onBack = { screen = Screen.HOME }, onOpenEqualizer = openEq,
                    allTracks = tracks,
                    onShowGroup = { g -> shownGroup = g; screen = Screen.GROUP },
                    onLibraryChanged = { vm.load() },
                    onOpenSettings = { screen = Screen.SETTINGS },
                    onOpenAbout = { screen = Screen.ABOUT },
                )
            }
            Screen.GROUP -> {
                val g = shownGroup
                BackHandler { screen = Screen.NOW_PLAYING }
                if (g == null) screen = Screen.NOW_PLAYING
                else TrackGroupScreen(g, player, onBack = { screen = Screen.NOW_PLAYING })
            }
            Screen.EQUALIZER -> {
                BackHandler { screen = beforeEq }
                EqualizerScreen(onBack = { screen = beforeEq })
            }
            Screen.SETTINGS -> {
                BackHandler { screen = Screen.HOME }
                val tracks by vm.tracks.collectAsStateWithLifecycle()
                SettingsScreen(tracks, onBack = { screen = Screen.HOME }, onOpenMatinale = { screen = Screen.MATINALE })
            }
            Screen.MATINALE -> {
                BackHandler { screen = Screen.SETTINGS }
                com.exemple.lecteuraudio.ui.MatinaleScreen(onBack = { screen = Screen.SETTINGS })
            }
            Screen.ABOUT -> {
                BackHandler { screen = Screen.HOME }
                AboutScreen(onBack = { screen = Screen.HOME })
            }
        }
    }
}

/** Vrai une fois la reprise de démarrage traitée (dure autant que le processus, pas une rotation d'écran). */
private object StartState { var done = false; var videoChecked = false; var scanned = false }
