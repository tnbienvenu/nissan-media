package com.exemple.lecteuraudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exemple.lecteuraudio.data.PlaylistKind
import com.exemple.lecteuraudio.data.PlaylistRepository

/** File d'attente modifiable, en panneau du bas (téléphone). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(player: PlayerConnection, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        QueuePanel(player, Modifier.fillMaxHeight(0.8f))
    }
}

/**
 * Liste de la file d'attente avec pochettes : sauter à un titre, déplacer, retirer, enregistrer en liste.
 * Utilisée dans le panneau du bas et, en paysage (écran de voiture), à gauche du lecteur.
 */
@Composable
fun QueuePanel(player: PlayerConnection, modifier: Modifier = Modifier, light: Boolean = false, accent: Color? = null, compact: Boolean = false) {
    // light = posé sur un fond clair (écran de lecture en paysage, style Samsung Music)
    val cText = if (light) Color(0xFF1B1D22) else MaterialTheme.colorScheme.onSurface
    val cSub = if (light) Color(0xFF5B6270) else MaterialTheme.colorScheme.onSurfaceVariant
    val cCur = accent ?: if (light) Color(0xFF1667D9) else MaterialTheme.colorScheme.primary
    var saving by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(player.currentIndex) {
        if (player.currentIndex in player.queue.indices) listState.animateScrollToItem((player.currentIndex - 2).coerceAtLeast(0))
    }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("File d'attente", style = MaterialTheme.typography.titleMedium, fontSize = if (compact) 15.sp else androidx.compose.ui.unit.TextUnit.Unspecified, color = cSub, modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (player.queue.isEmpty()) "0" else "${player.currentIndex + 1}/${player.queue.size}",
                style = MaterialTheme.typography.labelLarge, color = cText,
            )
            IconButton(onClick = { saving = true }, enabled = player.queue.isNotEmpty()) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Enregistrer la file comme liste", tint = cCur)
            }
        }
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().weight(1f)) {
            itemsIndexed(player.queue) { index, entry ->
                val current = index == player.currentIndex
                var menu by remember { mutableStateOf(false) }
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { player.jumpTo(index) }
                        .background(
                            if (current) (if (light) Color.White.copy(alpha = 0.6f) else cCur.copy(alpha = 0.16f))
                            else Color.Transparent
                        )
                        .padding(start = 16.dp, end = 0.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(entry.uri, Modifier.size(if (compact) 44.dp else 52.dp), corner = if (compact) 8.dp else 10.dp)
                    Spacer(Modifier.width(if (compact) 10.dp else 14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = if (compact) 14.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
                            color = if (current) cCur else cText,
                            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal)
                        Text(entry.subtitle, maxLines = 1, style = MaterialTheme.typography.bodyMedium,
                            fontSize = if (compact) 11.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
                            color = if (current) cCur.copy(alpha = 0.8f) else cSub)
                    }
                    if (current) Icon(Icons.Rounded.GraphicEq, null, tint = cCur)
                    androidx.compose.foundation.layout.Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Rounded.MoreVert, "Options", tint = cSub)
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Monter") }, leadingIcon = { Icon(Icons.Rounded.KeyboardArrowUp, null) },
                                enabled = index > 0, onClick = { menu = false; player.moveInQueue(index, index - 1) })
                            DropdownMenuItem(text = { Text("Descendre") }, leadingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null) },
                                enabled = index < player.queue.lastIndex, onClick = { menu = false; player.moveInQueue(index, index + 1) })
                            DropdownMenuItem(text = { Text("Retirer de la file") }, leadingIcon = { Icon(Icons.Rounded.Close, null) },
                                onClick = { menu = false; player.removeFromQueue(index) })
                        }
                    }
                }
            }
        }
    }
    if (saving) {
        NameDialog("Enregistrer la file comme liste", "", onDismiss = { saving = false }) { name ->
            PlaylistRepository.create(name, PlaylistKind.AUDIO, player.queue.mapNotNull { it.mediaId.toLongOrNull() })
            saving = false
        }
    }
}
