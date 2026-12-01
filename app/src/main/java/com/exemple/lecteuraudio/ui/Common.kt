package com.exemple.lecteuraudio.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import com.exemple.lecteuraudio.data.CoverStore
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.withContext

// ---------- Pochettes ----------

private class Art(val bitmap: ImageBitmap?)
private val artCache = LruCache<String, Art>(120)

suspend fun loadArtwork(context: Context, uri: Uri?, sizePx: Int): ImageBitmap? {
    if (uri == null) return null
    val key = "$uri@$sizePx@${CoverStore.version.value}"
    artCache.get(key)?.let { return it.bitmap }
    val bmp = withContext(Dispatchers.IO) {
        // 0. Image locale directe (pochette d'une liste de lecture)
        (if (uri.scheme == "file") uri.path?.let { decodeFile(java.io.File(it), sizePx) } else null)
        // 1. Pochette choisie par l'utilisateur (titre, album ou dossier)
        ?: CoverStore.customFor(uri)?.let { f -> decodeFile(f, sizePx) }
            // 2. Miniature Android (pochette intégrée, mise en cache par le système)
            ?: (if (Build.VERSION.SDK_INT >= 29) runCatching {
                context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
            }.getOrNull() else null)
            // 3. Image intégrée au fichier, ou image d'une vidéo
            ?: runCatching { embedded(context, uri, sizePx) }.getOrNull()
            // 4. Image du dossier (cover.jpg, folder.jpg…)
            ?: CoverStore.folderOf(uri)?.let { dir ->
                FOLDER_IMAGES.asSequence().map { java.io.File(dir, it) }
                    .firstOrNull { runCatching { it.canRead() }.getOrDefault(false) }
                    ?.let { decodeFile(it, sizePx) }
            }
    }?.asImageBitmap()
    artCache.put(key, Art(bmp))
    return bmp
}

private val FOLDER_IMAGES = listOf(
    "cover.jpg", "Cover.jpg", "folder.jpg", "Folder.jpg", "front.jpg", "Front.jpg",
    "albumart.jpg", "AlbumArt.jpg", "cover.png", "folder.png", "front.png",
)

private fun decodeFile(f: java.io.File, sizePx: Int): android.graphics.Bitmap? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, o)
    var sample = 1
    while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= sizePx) sample *= 2
    BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

private fun embedded(context: Context, uri: Uri, sizePx: Int): android.graphics.Bitmap? {
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(context, uri)
        r.embeddedPicture?.let { bytes ->
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            var sample = 1
            while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= sizePx) sample *= 2
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        // Vidéo : image extraite à 2 secondes
        return r.getFrameAtTime(2_000_000)?.let { frame ->
            val ratio = sizePx.toFloat() / maxOf(frame.width, frame.height)
            if (ratio >= 1f) frame
            else android.graphics.Bitmap.createScaledBitmap(frame, (frame.width * ratio).toInt(), (frame.height * ratio).toInt(), true)
        }
    } finally {
        r.release()
    }
}

@Composable
fun Artwork(
    uri: Uri?,
    modifier: Modifier = Modifier,
    sizePx: Int = 160,
    corner: Dp = 8.dp,
    placeholder: ImageVector = Icons.Rounded.MusicNote,
) {
    val context = LocalContext.current
    val coverVersion by CoverStore.version.collectAsState()
    val bitmap by produceState<ImageBitmap?>(null, uri, sizePx, coverVersion) {
        value = loadArtwork(context, uri, sizePx)
    }
    Box(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(
                LocalSkin.current.let { sk ->
                    when {
                        !sk.flat -> Brush.linearGradient(listOf(Palette.PanneauClair, Palette.BleuSombre.copy(alpha = 0.6f)))
                        sk.night -> Brush.linearGradient(listOf(Color(0xFF1E3250), Color(0xFF2A4670)))
                        else -> Brush.linearGradient(listOf(Color(0xFFC6DBF3), Color(0xFFA9C7EA)))
                    }
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        val b = bitmap
        if (b != null) {
            Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(placeholder, null, tint = if (LocalSkin.current.flatDay) Color.White else Palette.Gris)
        }
    }
}

// ---------- Curseur vertical (égaliseur) ----------

@Composable
fun VerticalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        enabled = enabled,
        modifier = modifier
            .graphicsLayer {
                rotationZ = 270f
                transformOrigin = TransformOrigin(0f, 0f)
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = constraints.minHeight,
                        maxWidth = constraints.maxHeight,
                        minHeight = constraints.minWidth,
                        maxHeight = constraints.maxWidth,
                    )
                )
                layout(placeable.height, placeable.width) { placeable.place(-placeable.width, 0) }
            }
    )
}

/** Fine ligne bleue lumineuse, façon filet de tableau de bord. */
@Composable
fun AccentLine(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                    )
                )
            )
    )
}

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
