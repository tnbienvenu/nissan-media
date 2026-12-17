package com.exemple.lecteuraudio.ui

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.exemple.lecteuraudio.PlaybackService
import com.exemple.lecteuraudio.data.PlayGroups
import com.exemple.lecteuraudio.data.PlaylistRepository
import com.exemple.lecteuraudio.data.Track
import com.google.common.util.concurrent.ListenableFuture
import java.util.Locale

data class QueueEntry(val mediaId: String, val title: String, val subtitle: String, val uri: Uri? = null)

/** Pont entre l'interface Compose et le service de lecture. */
class PlayerConnection {

    var queue by mutableStateOf<List<QueueEntry>>(emptyList()); private set
    var currentIndex by mutableIntStateOf(0); private set

    var controller by mutableStateOf<MediaController?>(null); private set
    var metadata by mutableStateOf(MediaMetadata.EMPTY); private set
    var isPlaying by mutableStateOf(false); private set
    var hasMedia by mutableStateOf(false); private set
    var currentMediaId by mutableStateOf<String?>(null); private set
    var currentUri by mutableStateOf<Uri?>(null); private set
    var durationMs by mutableLongStateOf(0L); private set
    var shuffle by mutableStateOf(false); private set
    var repeatMode by mutableIntStateOf(Player.REPEAT_MODE_OFF); private set
    var formatInfo by mutableStateOf(""); private set

    private var future: ListenableFuture<MediaController>? = null
    private var appContext: Context? = null

    /** Dernière lecture (file, titre, position) : conservée pour la reprise au prochain démarrage. */
    fun saveState() {
        val c = controller ?: return
        val ctx = appContext ?: return
        if (c.mediaItemCount == 0) return
        val ids = (0 until c.mediaItemCount).joinToString(",") { c.getMediaItemAt(it).mediaId }
        ctx.getSharedPreferences("last_play", Context.MODE_PRIVATE).edit()
            .putString("ids", ids).putInt("index", c.currentMediaItemIndex)
            .putLong("pos", c.currentPosition.coerceAtLeast(0L))
            .putBoolean("shuffle", c.shuffleModeEnabled).putInt("repeat", c.repeatMode).apply()
    }

    /** Charge la dernière lecture sans la lancer. Retourne false s'il n'y a rien à reprendre. */
    fun restoreLast(byId: Map<Long, Track>, fallback: Track? = null): Boolean {
        val c = controller ?: return false
        val ctx = appContext ?: return false
        return restoreLastQueue(ctx, c, byId, fallback)
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refresh(player, events.contains(Player.EVENT_TIMELINE_CHANGED))
            if (events.contains(Player.EVENT_IS_PLAYING_CHANGED) && player.isPlaying) appContext?.let { com.exemple.lecteuraudio.VideoPlayerActivity.markAudio(it) }
            if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED)) saveState()
        }
    }

    fun connect(context: Context) {
        if (future != null) return
        appContext = context.applicationContext
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val f = MediaController.Builder(context, token).buildAsync()
        future = f
        f.addListener({
            val c = runCatching { f.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(listener)
            refresh(c)
        }, ContextCompat.getMainExecutor(context))
    }

    fun disconnect() {
        saveState()
        controller?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
    }

    private fun refresh(p: Player, rebuildQueue: Boolean = true) {
        if (rebuildQueue) {
            queue = (0 until p.mediaItemCount).map { i ->
                val item = p.getMediaItemAt(i)
                QueueEntry(
                    item.mediaId,
                    item.mediaMetadata.title?.toString() ?: "Sans titre",
                    item.mediaMetadata.artist?.toString() ?: "",
                    item.requestMetadata.mediaUri ?: item.localConfiguration?.uri,
                )
            }
        }
        currentIndex = p.currentMediaItemIndex
        isPlaying = p.isPlaying
        metadata = p.mediaMetadata
        hasMedia = p.mediaItemCount > 0
        currentMediaId = p.currentMediaItem?.mediaId
        if (p.isPlaying) com.exemple.lecteuraudio.data.PlayStats.recordPlay(currentMediaId)
        currentUri = p.currentMediaItem?.let { it.requestMetadata.mediaUri ?: it.localConfiguration?.uri }
        durationMs = p.duration.takeIf { it > 0 } ?: 0L
        shuffle = p.shuffleModeEnabled
        repeatMode = p.repeatMode
        formatInfo = describeFormat(p)
    }

    fun position(): Long = controller?.currentPosition ?: 0L

    fun play(tracks: List<Track>, startIndex: Int, shuffled: Boolean = false) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        c.shuffleModeEnabled = shuffled
        c.setMediaItems(tracks.map { it.toMediaItem() }, startIndex.coerceIn(0, tracks.lastIndex), 0L)
        c.prepare()
        c.play()
    }

    /** Insère après le titre en cours. */
    fun playNext(tracks: List<Track>) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) { play(tracks, 0); return }
        c.addMediaItems(c.currentMediaItemIndex + 1, tracks.map { it.toMediaItem() })
    }

    /** Ajoute à la fin de la file d'attente. */
    fun enqueue(tracks: List<Track>) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) { play(tracks, 0); return }
        c.addMediaItems(tracks.map { it.toMediaItem() })
    }

    fun jumpTo(index: Int) {
        controller?.let { it.seekToDefaultPosition(index); it.play() }
    }

    fun removeFromQueue(index: Int) { controller?.removeMediaItem(index) }

    fun moveInQueue(from: Int, to: Int) {
        val c = controller ?: return
        if (to in 0 until c.mediaItemCount) c.moveMediaItem(from, to)
    }

    fun togglePlay() { controller?.let { if (it.isPlaying) it.pause() else it.play() } }
    fun next() { controller?.seekToNext() }
    fun previous() { controller?.seekToPrevious() }

    /** Bibliothèque audio connue (renseignée par l'écran principal) : sert à trouver les dossiers voisins. */
    var library: List<Track> = emptyList()

    /** Double appui sur Suivant : premier titre du dossier ou de la liste de lecture suivante. */
    fun nextGroup() = jumpGroup(+1)

    /** Double appui sur Précédent : premier titre du dossier ou de la liste de lecture précédente. */
    fun previousGroup() = jumpGroup(-1)

    private fun jumpGroup(direction: Int) {
        val c = controller ?: return
        val lib = library
        if (lib.isEmpty()) return
        val groups = PlayGroups.audio(lib, PlaylistRepository.playlists.value)
        if (groups.size < 2) return
        val queueIds = queue.mapNotNull { it.mediaId.toLongOrNull() }
        val folder = lib.firstOrNull { it.id.toString() == currentMediaId }?.folder
        val target = PlayGroups.neighbour(groups, PlayGroups.current(groups, queueIds, folder), direction) ?: return
        val byId = lib.associateBy { it.id }
        val list = target.ids.mapNotNull { byId[it] }
        if (list.isEmpty()) return
        play(list, 0, shuffled = c.shuffleModeEnabled)
        appContext?.let { android.widget.Toast.makeText(it, target.name, android.widget.Toast.LENGTH_SHORT).show() }
    }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    private fun describeFormat(p: Player): String {
        val group = p.currentTracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected } ?: return ""
        val f = group.getTrackFormat(0)
        val parts = mutableListOf<String>()
        parts += codecName(f.sampleMimeType)
        if (f.sampleRate > 0) parts += String.format(Locale.FRANCE, "%.1f kHz", f.sampleRate / 1000f)
        when (f.pcmEncoding) {
            C.ENCODING_PCM_16BIT -> parts += "16 bits"
            C.ENCODING_PCM_24BIT -> parts += "24 bits"
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> parts += "32 bits"
        }
        when (f.channelCount) {
            1 -> parts += "MONO"
            2 -> parts += "STÉRÉO"
            in 3..Int.MAX_VALUE -> parts += "${f.channelCount} CANAUX"
        }
        if (f.bitrate > 0) parts += "${f.bitrate / 1000} kb/s"
        return parts.joinToString("  ·  ")
    }

    private fun codecName(mime: String?): String = when (mime) {
        "audio/flac" -> "FLAC"
        "audio/mpeg" -> "MP3"
        "audio/mp4a-latm" -> "AAC"
        "audio/opus" -> "OPUS"
        "audio/vorbis" -> "VORBIS"
        "audio/alac" -> "ALAC"
        "audio/raw" -> "PCM"
        null -> "?"
        else -> mime.substringAfter('/').removePrefix("x-").uppercase()
    }
}


/**
 * Recharge dans [c] la dernière file lue (titres, position, aléatoire, répétition) sans la lancer.
 * Utilisée par l'écran au démarrage et par la matinale RFI. Retourne false s'il n'y a rien à reprendre.
 */
fun restoreLastQueue(ctx: Context, c: Player, byId: Map<Long, Track>, fallback: Track? = null): Boolean {
    if (c.mediaItemCount > 0) return true
    val prefs = ctx.getSharedPreferences("last_play", Context.MODE_PRIVATE)
    val ids = prefs.getString("ids", null)?.split(',')?.mapNotNull { it.toLongOrNull() }
    if (ids == null) {
        // Pas d'état enregistré (première ouverture après mise à jour) : dernier titre de l'historique
        if (fallback == null) return false
        c.setMediaItems(listOf(fallback.toMediaItem()), 0, 0L)
        c.prepare()
        return true
    }
    c.shuffleModeEnabled = prefs.getBoolean("shuffle", false)
    c.repeatMode = prefs.getInt("repeat", Player.REPEAT_MODE_OFF)
    val savedIndex = prefs.getInt("index", 0)
    val currentId = ids.getOrNull(savedIndex)
    val tracks = ids.mapNotNull { byId[it] }
    if (tracks.isEmpty()) return false
    // Si le titre repris a été supprimé, on repart du début de la file
    val index = tracks.indexOfFirst { it.id == currentId }
    c.setMediaItems(tracks.map { it.toMediaItem() }, index.coerceAtLeast(0), if (index >= 0) prefs.getLong("pos", 0L) else 0L)
    c.prepare()
    return true
}
