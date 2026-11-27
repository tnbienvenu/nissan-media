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

    val open = playlists.find { it.id == openId }
    if (open != null) {
        BackHandler { openId = null }
        PlaylistDetail(open, tracksById, videosById, player, onPlayVideos, onBack = { openId = null })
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

    if (creating) {
        NameDialog(
            title = if (kind == PlaylistKind.AUDIO) "Nouvelle liste audio" else "Nouvelle liste vidéo",
            initial = "",
            onDismiss = { creating = false },
            onConfirm = { name ->
                val p = PlaylistRepository.create(name, kind)
                creating = false
                openId = p.id
            },
        )
    }
}

@Composable
private fun PlaylistDetail(
    p: Playlist,
    tracksById: Map<Long, Track>,
    videosById: Map<Long, Video>,
    player: PlayerConnection,
    onPlayVideos: (List<Video>, Int) -> Unit,
    onBack: () -> Unit,
) {
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val isAudio = p.kind == PlaylistKind.AUDIO

    // Éléments toujours présents sur l'appareil (les fichiers supprimés sont ignorés à la lecture)
    val audio = p.itemIds.mapNotNull { tracksById[it] }
    val video = p.itemIds.mapNotNull { videosById[it] }

    fun playFrom(itemIndex: Int, shuffled: Boolean = false) {
        if (isAudio) {
            val idx = p.itemIds.take(itemIndex).count { tracksById.containsKey(it) }
            player.play(audio, idx, shuffled)
        } else {
            val idx = p.itemIds.take(itemIndex).count { videosById.containsKey(it) }
            if (video.isNotEmpty()) onPlayVideos(video, idx.coerceAtMost(video.lastIndex))
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
            Text(p.name.uppercase(), style = SectionTitle, color = MaterialTheme.colorScheme.secondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = { renaming = true }) { Icon(Icons.Rounded.Edit, "Renommer") }
            IconButton(onClick = { deleting = true }) { Icon(Icons.Rounded.Delete, "Supprimer") }
        }
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = { playFrom(0) }, enabled = p.itemIds.isNotEmpty()) {
                Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("LIRE")
            }
            if (isAudio) {
                OutlinedButton(onClick = { playFrom(0, shuffled = true) }, enabled = p.itemIds.isNotEmpty()) {
                    Icon(Icons.Rounded.Shuffle, null)
                }
            }
            Text("${p.itemIds.size} éléments", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (p.itemIds.isEmpty()) {
            Text(
                if (isAudio) "Liste vide. Ajoute des titres depuis l'onglet Musique (menu ⋮)."
                else "Liste vide. Ajoute des vidéos depuis l'onglet Vidéos (menu ⋮).",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        }

        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(p.itemIds) { index, id ->
                val t = tracksById[id]
                val v = videosById[id]
                val title = if (isAudio) t?.title else v?.title
                val subtitle = if (isAudio) t?.let { "${it.artist}  ·  ${formatTime(it.durationMs)}" }
                               else v?.let { "${formatTime(it.durationMs)}  ·  ${it.folder}" }
                val uri = if (isAudio) t?.uri else v?.uri
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(enabled = title != null) { playFrom(index) }
                        .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(
                        uri, Modifier.size(width = if (isAudio) 48.dp else 80.dp, height = 48.dp),
                        placeholder = if (isAudio) Icons.AutoMirrored.Rounded.QueueMusic else Icons.Rounded.Movie,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title ?: "Fichier introuvable", maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (title == null) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurface)
                        if (subtitle != null) {
                            Text(subtitle, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                    IconButton(onClick = { PlaylistRepository.move(p.id, index, index - 1) }, enabled = index > 0) {
                        Icon(Icons.Rounded.KeyboardArrowUp, "Monter")
                    }
                    IconButton(onClick = { PlaylistRepository.move(p.id, index, index + 1) },
                        enabled = index < p.itemIds.lastIndex) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "Descendre")
                    }
                    IconButton(onClick = { PlaylistRepository.removeAt(p.id, index) }) {
                        Icon(Icons.Rounded.Close, "Retirer", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (renaming) {
        NameDialog("Renommer la liste", p.name, onDismiss = { renaming = false }) { name ->
            PlaylistRepository.rename(p.id, name)
            renaming = false
        }
    }
    if (deleting) {
        ConfirmDialog("Supprimer la liste « ${p.name} » ? Les fichiers ne seront pas effacés.",
            onDismiss = { deleting = false }) {
            PlaylistRepository.delete(p.id)
            onBack()
        }
    }
}
