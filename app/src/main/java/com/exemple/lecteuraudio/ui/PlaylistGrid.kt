package com.exemple.lecteuraudio.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.exemple.lecteuraudio.data.CoverStore
import com.exemple.lecteuraudio.data.Playlist
import com.exemple.lecteuraudio.data.PlaylistKind
import kotlinx.coroutines.launch

/** Vignette d'une liste de lecture : pochette (personnalisable), nom, nombre d'éléments. */
@Composable
fun PlaylistCard(
    p: Playlist,
    firstUri: Uri?,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by CoverStore.version.collectAsStateWithLifecycle()
    val custom = remember(p.id, version) { CoverStore.fileFor(CoverStore.Scope.PLAYLIST, p.id.toString()) }
    var menu by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val ok = CoverStore.save(context, uri, CoverStore.Scope.PLAYLIST, p.id.toString())
            Toast.makeText(context, if (ok) "Pochette enregistrée" else "Image illisible", Toast.LENGTH_SHORT).show()
        }
    }
    Column(Modifier.clickable(onClick = onOpen).padding(6.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Artwork(
                custom?.let { Uri.fromFile(it) } ?: firstUri, Modifier.fillMaxSize(), sizePx = 480, corner = 16.dp,
                placeholder = if (p.kind == PlaylistKind.AUDIO) Icons.AutoMirrored.Rounded.QueueMusic else Icons.Rounded.Movie,
            )
            FilledIconButton(
                onClick = onPlay, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(44.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) { Icon(Icons.Rounded.PlayArrow, "Lire") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(top = 6.dp, start = 4.dp)) {
                Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text("${p.itemIds.size} ${if (p.kind == PlaylistKind.AUDIO) "titres" else "vidéos"}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, "Options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Ouvrir et modifier") }, onClick = { menu = false; onOpen() })
                    DropdownMenuItem(text = { Text("Renommer") }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text("Changer la pochette") }, onClick = {
                        menu = false
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    })
                    if (custom != null) DropdownMenuItem(text = { Text("Pochette automatique") }, onClick = {
                        menu = false
                        CoverStore.remove(CoverStore.Scope.PLAYLIST, p.id.toString())
                    })
                    DropdownMenuItem(text = { Text("Supprimer la liste") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}
