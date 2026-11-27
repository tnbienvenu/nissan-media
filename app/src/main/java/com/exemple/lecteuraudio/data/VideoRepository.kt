package com.exemple.lecteuraudio.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class Video(
    val id: Long,
    val uri: Uri,
    val title: String,
    val durationMs: Long,
    val folder: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
) {
    val resolution: String
        get() = when {
            height >= 2160 || width >= 3840 -> "4K"
            height >= 1080 || width >= 1920 -> "1080p"
            height >= 720 || width >= 1280 -> "720p"
            height > 0 -> "${height}p"
            else -> ""
        }
}

object VideoRepository {

    @Suppress("DEPRECATION")
    suspend fun loadVideos(context: Context): List<Video> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= 29)
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Video.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
        )
        val result = ArrayList<Video>()
        context.contentResolver.query(
            collection, projection, null, null,
            "${MediaStore.Video.Media.DISPLAY_NAME} COLLATE NOCASE ASC"
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
            val iName = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val iDuration = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val iData = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
            val iW = c.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val iH = c.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val iSize = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val name = c.getString(iName)?.substringBeforeLast('.')
                result += Video(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    title = c.getString(iTitle)?.takeUnless { it.isBlank() } ?: name ?: "Vidéo",
                    durationMs = c.getLong(iDuration),
                    folder = c.getString(iData)?.let { File(it).parentFile?.name } ?: "Racine",
                    width = c.getInt(iW),
                    height = c.getInt(iH),
                    sizeBytes = c.getLong(iSize),
                )
            }
        }
        result
    }
}
