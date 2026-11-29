package com.exemple.lecteuraudio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.exemple.lecteuraudio.data.LibraryViewModel
import com.exemple.lecteuraudio.data.Playlist
import com.exemple.lecteuraudio.data.PlaylistKind
import com.exemple.lecteuraudio.data.PlaylistRepository
import com.exemple.lecteuraudio.data.Track
import com.exemple.lecteuraudio.data.Video

/** Section « Listes » : listes de lecture audio et vidéo. */
@Composable
fun PlaylistsSection(
    vm: LibraryViewModel,
    player: PlayerConnection,
    onPlayVideos: (List<Video>, Int) -> Unit,
) {
    val playlists by PlaylistRepository.playlists.collectAsStateWithLifecycle()
    val tracks by vm.tracks.collectAsStateWithLifecycle()
    val videos by vm.videos.collectAsStateWithLifecycle()
    val tracksById = remember(tracks) { tracks.associateBy { it.id } }
    val videosById = remember(videos) { videos.associateBy { it.id } }

    var kind by rememberSaveable { mutableStateOf(PlaylistKind.AUDIO) }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var creating by remember { mutableStateOf(false) }
    var justCreated by remember { mutableStateOf<Long?>(null) }
    var renamingList by remember { mutableStateOf<Playlist?>(null) }
    var deletingList by remember { mutableStateOf<Playlist?>(null) }

    val open = playlists.find { it.id == openId }
    if (open != null) {
        BackHandler { openId = null }
        PlaylistEditor(
            p = open, tracks = tracks, videos = videos,
            tracksById = tracksById, videosById = videosById,
            player = player, onPlayVideos = onPlayVideos,
            startWithAdd = justCreated == open.id,
            onBack = { openId = null; justCreated = null },
        )
        return
    }

    fun playPlaylist(p: Playlist, shuffled: Boolean = false) {
        if (p.kind == PlaylistKind.AUDIO) {
            val list = p.itemIds.mapNotNull { tracksById[it] }
            player.play(list, 0, shuffled)
        } else {
            val list = p.itemIds.mapNotNull { videosById[it] }
            if (list.isNotEmpty()) onPlayVideos(list, 0)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TabRow(
                selectedTabIndex = kind.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
                indicator = { positions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(positions[kind.ordinal]),
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
                divider = {},
            ) {
                Tab(
                    selected = kind == PlaylistKind.AUDIO, onClick = { kind = PlaylistKind.AUDIO },
                    icon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                    text = { Text("AUDIO", style = MaterialTheme.typography.labelSmall) },
                    selectedContentColor = MaterialTheme.colorScheme.primary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Tab(
                    selected = kind == PlaylistKind.VIDEO, onClick = { kind = PlaylistKind.VIDEO },
                    icon = { Icon(Icons.Rounded.VideoLibrary, null) },
                    text = { Text("VIDÉO", style = MaterialTheme.typography.labelSmall) },
                    selectedContentColor = MaterialTheme.colorScheme.primary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val lists = playlists.filter { it.kind == kind }
            if (lists.isEmpty()) {
                Text(
                    if (kind == PlaylistKind.AUDIO)
                        "Aucune liste audio.\nCrée-en une, ou utilise le menu ⋮ d'un titre."
                    else "Aucune liste vidéo.\nCrée-en une, ou utilise le menu ⋮ d'une vidéo.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                items(lists, key = { it.id }) { p ->
                    val firstUri = if (p.kind == PlaylistKind.AUDIO)
                        p.itemIds.firstNotNullOfOrNull { tracksById[it] }?.uri
                    else p.itemIds.firstNotNullOfOrNull { videosById[it] }?.uri
                    Row(
                        Modifier.fillMaxWidth().clickable { openId = p.id }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(
                            firstUri, Modifier.size(60.dp),
                            placeholder = if (p.kind == PlaylistKind.AUDIO) Icons.AutoMirrored.Rounded.QueueMusic else Icons.Rounded.Movie,
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${p.itemIds.size} éléments", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { playPlaylist(p) }) {
                            Icon(Icons.Rounded.PlayArrow, "Lire", tint = MaterialTheme.colorScheme.primary)
                        }
                        Box {
                            var menu by remember { mutableStateOf(false) }
                            IconButton(onClick = { menu = true }) {
                                Icon(Icons.Rounded.MoreVert, "Options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Ouvrir et modifier") }, onClick = { menu = false; openId = p.id })
                                DropdownMenuItem(text = { Text("Renommer") }, onClick = { menu = false; renamingList = p })
                                DropdownMenuItem(text = { Text("Supprimer la liste") }, onClick = { menu = false; deletingList = p })
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { creating = true },
            icon = { Icon(Icons.Rounded.Add, null) },
            text = { Text("NOUVELLE LISTE") },
            containerColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    renamingList?.let { p ->
        NameDialog("Renommer la liste", p.name, onDismiss = { renamingList = null }) { name ->
            PlaylistRepository.rename(p.id, name)
            renamingList = null
        }
    }
    deletingList?.let { p ->
        ConfirmDialog("Supprimer la liste « ${p.name} » ? Les fichiers ne seront pas effacés.",
            onDismiss = { deletingList = null }) { PlaylistRepository.delete(p.id) }
    }

    if (creating) {
        NameDialog(
            title = if (kind == PlaylistKind.AUDIO) "Nouvelle liste audio" else "Nouvelle liste vidéo",
            initial = "",
            onDismiss = { creating = false },
            onConfirm = { name ->
                val p = PlaylistRepository.create(name, kind)
                creating = false
                justCreated = p.id // ouvre directement le choix des titres
                openId = p.id
            },
        )
    }
}
