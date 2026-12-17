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
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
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
 * Matinale RFI : attente de stabilisation du routage audio, lecture vocale des titres RFI des dernières
 * 24 h, puis lancement de la musique de Nissan Média. Service de premier plan (mediaPlayback) avec bouton Stop.
 */
class MatinaleService : Service() {

    companion object {
        const val ACTION_START = "com.exemple.lecteuraudio.matinale.START"
        const val ACTION_STOP = "com.exemple.lecteuraudio.matinale.STOP"
        const val EXTRA_TEST = "test"
        private const val CHANNEL = "matinale"
        private const val NOTIF_ID = 4210
        /** Durée maximale d'une lecture vocale : au-delà, on passe à la musique. */
        private const val SPEECH_TIMEOUT_MS = 4 * 60_000L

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
    private var tts: TextToSpeech? = null
    private var focusRequest: AudioFocusRequest? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var speechDone: CompletableDeferred<Unit>? = null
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

            // 2. Titres RFI des dernières 24 heures
            step("Récupération des actualités RFI…")
            val headlines = loadHeadlines(cfg)
            val failed = headlines.failed

            // 3. Lecture vocale
            pauseMusic()
            step("Lecture du flash RFI")
            val speech = buildSpeech(headlines)
            spoke = speak(speech, cfg.ttsRate)
            note = when {
                failed && headlines.africa.isEmpty() && headlines.world.isEmpty() -> "flux RFI indisponible"
                headlines.africa.isEmpty() && headlines.world.isEmpty() -> "aucun titre récent"
                else -> "${headlines.africa.size} Afrique + ${headlines.world.size} Monde"
            }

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

    private class Headlines(val africa: List<RfiItem>, val world: List<RfiItem>, val failed: Boolean)

    private suspend fun loadHeadlines(cfg: MatinaleState): Headlines = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val a = async { runCatching { RfiFeed.fetch(RfiFeed.AFRICA_URL) } }
        val w = async { runCatching { RfiFeed.fetch(RfiFeed.WORLD_URL) } }
        val ra = a.await()
        val rw = w.await()
        val seen = HashSet<String>()
        val africa = RfiFeed.select(ra.getOrDefault(emptyList()), now, cfg.maxAfrica, seen)
        val world = RfiFeed.select(rw.getOrDefault(emptyList()), now, cfg.maxWorld, seen)
        Headlines(africa, world, ra.isFailure || rw.isFailure)
    }

    /** Texte à dire : introduction, titres Afrique, titres Monde. Liste de phrases (une pause entre chacune). */
    private fun buildSpeech(h: Headlines): List<String> {
        if (h.africa.isEmpty() && h.world.isEmpty()) {
            return listOf(if (h.failed) "Le flash R F I est indisponible pour le moment." else "Aucune actualité R F I dans les dernières vingt-quatre heures.")
        }
        val out = ArrayList<String>()
        out += "Flash info R F I. Voici les titres des dernières vingt-quatre heures."
        if (h.africa.isNotEmpty()) { out += "En Afrique."; h.africa.forEach { out += sentence(it.title) } }
        if (h.world.isNotEmpty()) { out += "Dans le monde."; h.world.forEach { out += sentence(it.title) } }
        out += "Fin du flash. Bonne route."
        return out
    }

    private fun sentence(title: String) = if (title.last() in ".!?…") title else "$title."

    // ---------- Voix ----------

    private suspend fun initTts(rate: Float): TextToSpeech? = suspendCancellableCoroutine { cont ->
        var engine: TextToSpeech? = null
        engine = TextToSpeech(applicationContext) { status ->
            val e = engine
            if (status != TextToSpeech.SUCCESS || e == null) { if (cont.isActive) cont.resume(null); return@TextToSpeech }
            val lang = e.setLanguage(Locale.FRENCH)
            if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
                e.shutdown(); if (cont.isActive) cont.resume(null); return@TextToSpeech
            }
            e.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            )
            e.setSpeechRate(rate)
            if (cont.isActive) cont.resume(e)
        }
        cont.invokeOnCancellation { engine?.shutdown() }
    }

    /** Dit les phrases les unes après les autres ; retourne true si la lecture est allée au bout. */
    private suspend fun speak(sentences: List<String>, rate: Float): Boolean {
        val engine = initTts(rate)
        if (engine == null) { MatinaleSettings.addHistory("Synthèse vocale française indisponible"); return false }
        tts = engine
        requestFocus()
        val done = CompletableDeferred<Unit>()
        speechDone = done
        val lastId = "rfi-last"
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { if (utteranceId == lastId) done.complete(Unit) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { done.complete(Unit) }
            override fun onError(utteranceId: String?, errorCode: Int) { done.complete(Unit) }
        })
        sentences.forEachIndexed { i, text ->
            val id = if (i == sentences.lastIndex) lastId else "rfi-$i"
            engine.speak(text, TextToSpeech.QUEUE_ADD, null, id)
            if (i != sentences.lastIndex) engine.playSilentUtterance(if (text.endsWith("monde.") || text.endsWith("Afrique.")) 300 else 650, TextToSpeech.QUEUE_ADD, "pause-$i")
        }
        val finished = withTimeoutOrNull(SPEECH_TIMEOUT_MS) { done.await(); true } ?: false
        engine.stop()
        engine.shutdown()
        tts = null
        speechDone = null
        return finished
    }

    // ---------- Focus audio ----------

    private fun requestFocus() {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener { }
            .build()
        focusRequest = req
        audioManager.requestAudioFocus(req)
    }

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
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        speechDone?.complete(Unit)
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
        runCatching { tts?.shutdown() }
        busy.set(false)
        super.onDestroy()
    }
}
