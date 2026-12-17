package com.exemple.lecteuraudio.matinale

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.exemple.lecteuraudio.MainActivity
import com.exemple.lecteuraudio.PlaybackService
import com.exemple.lecteuraudio.R
import com.exemple.lecteuraudio.data.MusicRepository
import com.exemple.lecteuraudio.ui.restoreLastQueue
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/** Étape en cours de la matinale, affichée dans l'écran et dans la notification. */
data class MatinaleStatus(val running: Boolean = false, val label: String = "Au repos")

/**
 * Matinale RFI : attente de stabilisation du routage audio, lecture du dernier journal parlé de RFI Afrique puis de RFI Monde, puis lancement de la musique de Nissan Média. Service de premier plan (mediaPlayback) avec bouton Stop.
 */
class MatinaleService : Service() {

    companion object {
        const val ACTION_START = "com.exemple.lecteuraudio.matinale.START"
        const val ACTION_STOP = "com.exemple.lecteuraudio.matinale.STOP"
        const val EXTRA_TEST = "test"
        private const val CHANNEL = "matinale"
        private const val NOTIF_ID = 4210

        private val _status = MutableStateFlow(MatinaleStatus())
        val status: StateFlow<MatinaleStatus> = _status

        /** Garde anti-rebond : une seule exécution à la fois, même si plusieurs diffusions arrivent. */
        val busy = AtomicBoolean(false)

        fun start(context: Context, test: Boolean): Boolean {
            if (!busy.compareAndSet(false, true)) return false
            return try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, MatinaleService::class.java).setAction(ACTION_START).putExtra(EXTRA_TEST, test),
                )
                true
            } catch (e: Exception) {
                busy.set(false)
                MatinaleSettings.addHistory("Démarrage refusé par Android : ${e.javaClass.simpleName}. Désactive l'optimisation de batterie pour Nissan Média.")
                false
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, MatinaleService::class.java).setAction(ACTION_STOP))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var journalPlayer: ExoPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var finished = false
    private lateinit var audioManager: AudioManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        MatinaleSettings.init(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Matinale RFI", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEverything("Arrêtée")
            return START_NOT_STICKY
        }
        startForegroundCompat("Préparation…")
        if (job?.isActive == true) return START_NOT_STICKY
        val test = intent?.getBooleanExtra(EXTRA_TEST, false) ?: false
        finished = false
        job = scope.launch { runSequence(test) }
        return START_NOT_STICKY
    }

    // ---------- Notification ----------

    private fun notification(text: String): Notification {
        val stop = PendingIntent.getService(
            this, 1, Intent(this, MatinaleService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            this, 2, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_matinale)
            .setContentTitle("Matinale RFI")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(0, "Stop", stop)
            .build()
    }

    private fun startForegroundCompat(text: String) {
        val n = notification(text)
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(NOTIF_ID, n)
    }

    private fun step(text: String) {
        _status.value = MatinaleStatus(true, text)
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, notification(text))
    }

    // ---------- Séquence ----------

    private suspend fun runSequence(test: Boolean) {
        val cfg = MatinaleSettings.state.value
        val kind = if (test) "Test" else "Automatique"
        var spoke = false
        var played = false
        var note = ""
        try {
            // 1. Délai de stabilisation du routage audio (Bluetooth → Wi-Fi / Android Auto sans fil)
            for (left in cfg.delaySeconds downTo 1) {
                step("Attente avant le flash : $left s")
                delay(1000)
            }

            // 2. Journaux parlés RFI : Afrique puis Monde
            pauseMusic()
            val notes = ArrayList<String>()
            if (cfg.playAfrica) { val r = playJournal("Journal Afrique", RfiFeed.JOURNAL_AFRICA_URL, cfg.maxJournalMinutes); notes += r; if (r.startsWith("lu")) spoke = true }
            if (cfg.playWorld) { val r = playJournal("Journal Monde", RfiFeed.JOURNAL_WORLD_URL, cfg.maxJournalMinutes); notes += r; if (r.startsWith("lu")) spoke = true }
            note = if (notes.isEmpty()) "aucun journal activé" else notes.joinToString(" ; ")

            // 4. Musique
            abandonFocus()
            if (cfg.playMusicAfter) {
                step("Lancement de la musique")
                played = startMusic()
            }
            if (spoke || played) MatinaleSettings.markRun()
            MatinaleSettings.addHistory("$kind : $note${if (played) " → musique" else ""}")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            MatinaleSettings.addHistory("$kind : erreur (${e.javaClass.simpleName}: ${e.message ?: "sans détail"})")
            abandonFocus()
            // Repli sans blocage : la musique doit partir quand même
            if (cfg.playMusicAfter) runCatching { startMusic() }
        } finally {
            stopEverything(null)
        }
    }

    // ---------- Journaux parlés ----------

    /** Joue le dernier épisode du flux ; retourne un court compte rendu pour l'historique. */
    private suspend fun playJournal(name: String, feedUrl: String, maxMinutes: Int): String {
        step("$name : recherche du dernier journal…")
        val episode = withContext(Dispatchers.IO) {
            runCatching { RfiFeed.latestJournal(RfiFeed.fetchEpisodes(feedUrl)) }
        }
        val ep = episode.getOrNull()
            ?: return if (episode.isFailure) "$name indisponible (${episode.exceptionOrNull()?.javaClass?.simpleName})" else "$name : aucun épisode"
        step("$name : ${ep.title}")
        val ok = playAudio(ep.url, if (maxMinutes <= 0) 90 else maxMinutes)
        return if (ok) "lu : $name" else "$name : lecture impossible"
    }

    /** Lit un fichier audio distant jusqu'à sa fin (ou [maxMinutes]) ; false si la lecture échoue. */
    private suspend fun playAudio(url: String, maxMinutes: Int): Boolean {
        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent("NissanMedia/1.0 (Android)")
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                    .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_SPEECH).build(),
                true,
            )
            .build()
        journalPlayer = player
        try {
            val result = withTimeoutOrNull(maxMinutes * 60_000L) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    player.addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED && cont.isActive) cont.resume(true) }
                        override fun onPlayerError(error: PlaybackException) { if (cont.isActive) cont.resume(false) }
                    })
                    player.setMediaItem(MediaItem.fromUri(url))
                    player.prepare()
                    player.play()
                }
            }
            return result ?: true // durée maximale atteinte : on coupe et on passe à la suite
        } finally {
            runCatching { player.release() }
            if (journalPlayer === player) journalPlayer = null
        }
    }

    // ---------- Focus audio ----------

    private fun abandonFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    // ---------- Musique ----------

    private suspend fun controller(): MediaController? {
        controllerFuture?.let { f -> if (f.isDone) return runCatching { f.get() }.getOrNull() }
        val future = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
        controllerFuture = future
        return withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine { cont ->
                future.addListener({ if (cont.isActive) cont.resume(runCatching { future.get() }.getOrNull()) }, ContextCompat.getMainExecutor(this@MatinaleService))
            }
        }
    }

    private suspend fun pauseMusic() {
        val c = controller() ?: return
        if (c.isPlaying || c.playWhenReady) c.pause()
    }

    /** Reprend la dernière file de Nissan Média (ou, à défaut, toute la bibliothèque) et la lance. */
    private suspend fun startMusic(): Boolean {
        val c = controller() ?: return false
        if (c.mediaItemCount == 0) {
            val tracks = MusicRepository.loadTracks(this)
            if (tracks.isEmpty()) return false
            val restored = restoreLastQueue(this, c, tracks.associateBy { it.id }, tracks.maxByOrNull { it.dateAdded })
            if (!restored) {
                c.setMediaItems(tracks.map { it.toMediaItem() }, 0, 0L)
                c.prepare()
            }
        }
        c.play()
        return true
    }

    // ---------- Arrêt ----------

    private fun stopEverything(label: String?) {
        if (finished) return
        finished = true
        job?.cancel()
        job = null
        runCatching { journalPlayer?.release() }
        journalPlayer = null
        abandonFocus()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        if (label != null) {
            MatinaleSettings.addHistory(label)
            // Arrêt demandé par l'utilisateur : la musique éventuellement lancée n'est pas touchée
        }
        _status.value = MatinaleStatus(false, label ?: "Terminée")
        busy.set(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { journalPlayer?.release() }
        busy.set(false)
        super.onDestroy()
    }
}
