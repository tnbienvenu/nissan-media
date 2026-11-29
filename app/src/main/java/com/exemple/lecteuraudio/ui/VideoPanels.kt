package com.exemple.lecteuraudio.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.exemple.lecteuraudio.data.Playlist
import com.exemple.lecteuraudio.data.PlaylistKind
import com.exemple.lecteuraudio.data.PlaylistRepository

/** Une vidéo de la liste en cours dans le lecteur vidéo. */
data class VideoEntry(val uri: Uri?, val title: String, val mediaStoreId: Long?)

/** Panneau latéral « Liste de lecture » ouvert par-dessus la vidéo en cours. */
@Composable
fun VideoListPanel(
    queue: List<VideoEntry>,
    currentIndex: Int,
    onSelect: (Int) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onClose: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    var addRequest by remember { mutableStateOf<AddRequest?>(null) }
    val playlists by PlaylistRepository.playlists.collectAsStateWithLifecycle()
    val videoLists = playlists.filter { it.kind == PlaylistKind.VIDEO }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "LISTE DE LECTURE", style = SectionTitle,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Fermer") }
        }
        AccentLine()
        TabRow(
            selectedTabIndex = tab,
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            indicator = { positions ->
                TabRowDefaults.SecondaryIndicator(
                    Modifier.tabIndicatorOffset(positions[tab]),
                    color = MaterialTheme.colorScheme.primary,
                )
            },
            divider = {},
        ) {
            Tab(
                selected = tab == 0, onClick = { tab = 0 },
                text = { Text("EN COURS (${queue.size})", style = MaterialTheme.typography.labelSmall) },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Tab(
                selected = tab == 1, onClick = { tab = 1 },
                text = { Text("MES LISTES (${videoLists.size})", style = MaterialTheme.typography.labelSmall) },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))

        if (tab == 0) {
            val current = queue.getOrNull(currentIndex)
            val currentId = current?.mediaStoreId
            if (currentId != null) {
                OutlinedButton(
                    onClick = { addRequest = AddRequest(PlaylistKind.VIDEO, listOf(currentId)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null)
                    Spacer(Modifier.width(8.dp))
                    Text("AJOUTER CETTE VIDÉO À UNE LISTE", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(8.dp))
            }
            val listState = rememberLazyListState()
            LaunchedEffect(currentIndex) {
                if (currentIndex in queue.indices) listState.animateScrollToItem(currentIndex)
            }
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 12.dp)) {
                itemsIndexed(queue) { i, e ->
                    val isCurrent = i == currentIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(i) }
                            .background(
                                if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else androidx.compose.ui.graphics.Color.Transparent
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(
                            e.uri, Modifier.size(width = 96.dp, height = 54.dp),
                            sizePx = 320, corner = 8.dp, placeholder = Icons.Rounded.Movie,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            e.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        if (isCurrent) {
                            Icon(Icons.Rounded.GraphicEq, "En cours", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        } else {
            if (videoLists.isEmpty()) {
                Text(
                    "Aucune liste vidéo.\nUtilise « Ajouter cette vidéo à une liste » dans l'onglet En cours.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 12.dp)) {
                items(videoLists, key = { it.id }) { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenPlaylist(p) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.VideoLibrary, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${p.itemIds.size} vidéos", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Rounded.PlayArrow, "Lire", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    addRequest?.let { req -> AddToPlaylistDialog(req) { addRequest = null } }
}
