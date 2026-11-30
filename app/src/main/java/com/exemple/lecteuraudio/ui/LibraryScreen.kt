package com.exemple.lecteuraudio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Checkbox
import com.exemple.lecteuraudio.data.Duplicates
import com.exemple.lecteuraudio.data.LibrarySettings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.exemple.lecteuraudio.data.LibraryViewModel
import com.exemple.lecteuraudio.data.PlaylistKind
import com.exemple.lecteuraudio.data.Track

private enum class LibTab(val label: String, val icon: ImageVector) {
    TITRES("TITRES", Icons.Rounded.MusicNote),
    ARTISTES("ARTISTES", Icons.Rounded.Person),
    DOSSIERS("DOSSIERS", Icons.Rounded.Folder),
}

data class TrackGroup(val title: String, val subtitle: String, val tracks: List<Track>)

/** Section « Musique » : titres, artistes, dossiers. */
@Composable
fun MusicSection(
    vm: LibraryViewModel,
    player: PlayerConnection,
    onAddToPlaylist: (AddRequest) -> Unit,
) {
    val allTracks by vm.tracks.collectAsStateWithLifecycle()
    val libSettings by LibrarySettings.state.collectAsStateWithLifecycle()
    // Doublons (même titre, même durée) masqués si l'option est active
    val tracks = remember(allTracks, libSettings.hideDuplicates) {
        if (libSettings.hideDuplicates) Duplicates.filter(allTracks) else allTracks
    }
    val loading by vm.loading.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(LibTab.TITRES) }
    var openGroup by remember { mutableStateOf<TrackGroup?>(null) }
    BackHandler(enabled = openGroup != null) { openGroup = null }

    val artists = remember(tracks) {
        tracks.groupBy { it.artist }.map { (name, t) ->
            TrackGroup(name, "${t.map { it.albumId }.distinct().size} albums  ·  ${t.size} titres",
                t.sortedWith(compareBy({ it.album.lowercase() }, { it.trackNumber })))
        }.sortedBy { it.title.lowercase() }
    }
    val folders = remember(tracks) {
        tracks.groupBy { it.folder }.map { (name, t) ->
            TrackGroup(name, "${t.size} titres", t.sortedBy { it.title.lowercase() })
        }.sortedBy { it.title.lowercase() }
    }

    val addTracks = { list: List<Track> -> onAddToPlaylist(AddRequest(PlaylistKind.AUDIO, list.map { it.id })) }

    Box(Modifier.fillMaxSize()) {
        val group = openGroup
        when {
            loading && tracks.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            tracks.isEmpty() -> CenterMessage("Aucun fichier audio trouvé sur l'appareil.", "ACTUALISER") { vm.load() }
            group != null -> GroupDetail(group, player, onBack = { openGroup = null }, onAdd = addTracks)
            else -> Column(Modifier.fillMaxSize()) {
                TabRow(
                    selectedTabIndex = tab.ordinal,
                    containerColor = MaterialTheme.colorScheme.background,
                    indicator = { positions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(positions[tab.ordinal]),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    },
                    divider = {},
                ) {
                    LibTab.entries.forEach { t ->
                        Tab(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Icon(t.icon, null) },
                            text = { Text(t.label, style = MaterialTheme.typography.labelSmall) },
                            selectedContentColor = MaterialTheme.colorScheme.primary,
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                when (tab) {
                    LibTab.TITRES -> AllTracks(tracks, player, addTracks)
                    LibTab.ARTISTES -> GroupList(artists, player) { openGroup = it }
                    LibTab.DOSSIERS -> GroupList(folders, player) { openGroup = it }
                }
            }
        }
    }
}

@Composable
fun CenterMessage(text: String, action: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun AllTracks(tracks: List<Track>, player: PlayerConnection, onAdd: (List<Track>) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(tracks, query) {
        if (query.isBlank()) tracks else tracks.filter {
            it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true)
        }
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Rechercher un titre, un artiste, un album") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        TrackList(filtered, player, onAdd)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackList(
    tracks: List<Track>,
    player: PlayerConnection,
    onAdd: (List<Track>) -> Unit,
    header: (@Composable () -> Unit)? = null,
) {
    // Mode Sélection : appui long sur un titre
    var selected by remember(tracks) { mutableStateOf<Set<Long>>(emptySet()) }
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }
    fun chosen() = tracks.filter { it.id in selected }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = if (selecting) 120.dp else 8.dp)) {
            if (header != null) item { header() }
            itemsIndexed(tracks, key = { _, t -> t.id }) { index, t ->
                TrackRow(
                    t,
                    isCurrent = player.currentMediaId == t.id.toString(),
                    selected = if (selecting) t.id in selected else null,
                    onClick = { if (selecting) selected = selected.toggle(t.id) else player.play(tracks, index) },
                    onLongClick = { selected = selected.toggle(t.id) },
                    onPlayNext = { player.playNext(listOf(t)) },
                    onEnqueue = { player.enqueue(listOf(t)) },
                    onAddToPlaylist = { onAdd(listOf(t)) },
                )
            }
        }
        if (selecting) {
            SelectionBar(
                count = selected.size, total = tracks.size,
                onToggleAll = { selected = if (selected.size == tracks.size) emptySet() else tracks.map { it.id }.toSet() },
                actions = listOf(
                    SelectionAction("Lire", Icons.Rounded.PlayArrow) { player.play(chosen(), 0); selected = emptySet() },
                    SelectionAction("Lire ensuite", Icons.Rounded.SkipNext) { player.playNext(chosen()); selected = emptySet() },
                    SelectionAction("File d'attente", Icons.Rounded.Add) { player.enqueue(chosen()); selected = emptySet() },
                    SelectionAction("Ajouter à une liste", Icons.AutoMirrored.Rounded.PlaylistAdd) { onAdd(chosen()); selected = emptySet() },
                ),
                onClose = { selected = emptySet() },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackRow(
    t: Track,
    isCurrent: Boolean,
    selected: Boolean?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlayNext: () -> Unit,
    onEnqueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .background(
                when {
                    selected == true -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    else -> MaterialTheme.colorScheme.background
                }
            )
            .padding(start = if (selected != null) 4.dp else 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected != null) Checkbox(checked = selected, onCheckedChange = { onClick() })
        Artwork(t.uri, Modifier.size(52.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                t.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
            )
            Text(
                "${t.artist}  ·  ${formatTime(t.durationMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected == null) Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreVert, "Options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Lire ensuite") }, onClick = { menu = false; onPlayNext() })
                DropdownMenuItem(text = { Text("Ajouter à la file d'attente") }, onClick = { menu = false; onEnqueue() })
                DropdownMenuItem(text = { Text("Ajouter à une liste de lecture") }, onClick = { menu = false; onAddToPlaylist() })
            }
        }
    }
}

@Composable
private fun GroupList(groups: List<TrackGroup>, player: PlayerConnection, onOpen: (TrackGroup) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(groups) { g ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(g) }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(g.tracks.first().uri, Modifier.size(60.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(g.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        g.subtitle, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    )
                }
                IconButton(onClick = { player.play(g.tracks, 0) }) {
                    Icon(Icons.Rounded.PlayArrow, "Lire", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/** Écran d'un groupe de titres (artiste, album, dossier), ouvert depuis le lecteur. */
@Composable
fun TrackGroupScreen(group: TrackGroup, player: PlayerConnection, onBack: () -> Unit) {
    var addRequest by remember { mutableStateOf<AddRequest?>(null) }
    GroupDetail(group, player, onBack) { list -> addRequest = AddRequest(PlaylistKind.AUDIO, list.map { it.id }) }
    addRequest?.let { AddToPlaylistDialog(it) { addRequest = null } }
}

@Composable
private fun GroupDetail(
    group: TrackGroup,
    player: PlayerConnection,
    onBack: () -> Unit,
    onAdd: (List<Track>) -> Unit,
) {
    TrackList(group.tracks, player, onAdd, header = {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
                Text(group.title.uppercase(), style = SectionTitle, color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(group.tracks.first().uri, Modifier.size(96.dp), sizePx = 320, corner = 12.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(group.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(group.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { player.play(group.tracks, 0) }) {
                            Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("LIRE")
                        }
                        OutlinedButton(onClick = { player.play(group.tracks, 0, shuffled = true) }) {
                            Icon(Icons.Rounded.Shuffle, null)
                        }
                        OutlinedButton(onClick = { onAdd(group.tracks) }) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Ajouter à une liste")
                        }
                    }
                }
            }
        }
    })
}

@Composable
fun MiniPlayer(player: PlayerConnection, onOpen: () -> Unit) {
    if (!player.hasMedia) return
    Column {
        AccentLine()
        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onOpen)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(player.currentUri, Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(player.metadata.title?.toString() ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    player.metadata.artist?.toString() ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
            IconButton(onClick = player::togglePlay, modifier = Modifier.size(56.dp)) {
                Icon(
                    if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    "Lecture", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp),
                )
            }
            IconButton(onClick = player::next, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipNext, "Suivant", modifier = Modifier.size(30.dp))
            }
        }
    }
}
