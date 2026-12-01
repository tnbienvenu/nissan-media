package com.exemple.lecteuraudio.data

import android.app.Application
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.os.bundleOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class Track(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val folder: String,
    val trackNumber: Int,
    /** Chemin du fichier (pour retrouver une image de pochette dans son dossier). */
    val path: String = "",
    /** Date d'ajout sur l'appareil (secondes). */
    val dateAdded: Long = 0L,
    val genre: String = "",
) {
    fun toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setExtras(bundleOf("albumId" to albumId))
                // Pochette personnalisée : affichée aussi sur la notification et l'écran de verrouillage
                .setArtworkUri(CoverStore.customFor(uri)?.let { Uri.fromFile(it) })
                .build()
        )
        .build()
}

object MusicRepository {

    @Suppress("DEPRECATION")
    suspend fun loadTracks(context: Context): List<Track> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= 29)
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
        ) + (if (Build.VERSION.SDK_INT >= 30) arrayOf(MediaStore.Audio.Media.GENRE) else emptyArray())
        val result = ArrayList<Track>()
        context.contentResolver.query(
            collection, projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val iDuration = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val iTrack = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val iData = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val iAdded = c.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
            val iGenre = if (Build.VERSION.SDK_INT >= 30) c.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val tagArtist = c.getString(iArtist)?.takeUnless { it.isBlank() || it == "<unknown>" }
                var title = c.getString(iTitle)?.takeUnless { it.isBlank() } ?: "Sans titre"
                var artist = tagArtist ?: "Artiste inconnu"
                var fromFile = false
                // Titre réduit à un numéro (« 1 », « 02 ») : on prend le nom du fichier
                if (title.matches(Regex("\\d{1,3}"))) {
                    val path = c.getString(iData)
                    val base = path?.substringAfterLast('/')?.substringBeforeLast('.')
                    if (!base.isNullOrBlank() && !base.matches(Regex("\\d{1,3}"))) {
                        val guess = FileNameTags.parse(base)
                        title = guess.title.ifEmpty { title }
                        if (tagArtist == null) guess.artist?.let { artist = it }
                        fromFile = true
                    }
                }
                if (tagArtist == null && !fromFile) {
                    // Pas de tags : titre et artiste déduits du nom de fichier
                    val guess = FileNameTags.parse(title)
                    title = guess.title.ifEmpty { title }
                    guess.artist?.let { artist = it }
                }
                result += Track(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    title = title,
                    artist = artist,
                    album = c.getString(iAlbum)?.takeUnless { it.isBlank() } ?: "Album inconnu",
                    albumId = c.getLong(iAlbumId),
                    durationMs = c.getLong(iDuration),
                    folder = c.getString(iData)?.let { File(it).parentFile?.name } ?: "Racine",
                    trackNumber = c.getInt(iTrack) % 1000,
                    path = c.getString(iData) ?: "",
                    dateAdded = if (iAdded >= 0) c.getLong(iAdded) else 0L,
                    genre = (if (iGenre >= 0) c.getString(iGenre) else null)?.trim()?.takeUnless { it.isEmpty() || it == "<unknown>" } ?: "",
                )
            }
        }
        result
    }
}

class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks

    private val _videos = MutableStateFlow<List<Video>>(emptyList())
    val videos: StateFlow<List<Video>> = _videos

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading

    private val _loadingVideos = MutableStateFlow(false)
    val loadingVideos: StateFlow<Boolean> = _loadingVideos

    fun load() {
        if (_loading.value) return
        viewModelScope.launch {
            _loading.value = true
            val list = runCatching { MusicRepository.loadTracks(getApplication()) }.getOrDefault(emptyList())
            CoverStore.index(list)
            _tracks.value = list
            _loading.value = false
        }
    }

    fun loadVideos() {
        if (_loadingVideos.value) return
        viewModelScope.launch {
            _loadingVideos.value = true
            _videos.value = runCatching { VideoRepository.loadVideos(getApplication()) }
                .getOrDefault(emptyList())
            _loadingVideos.value = false
        }
    }
}
