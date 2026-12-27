package com.exemple.lecteuraudio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.FloatingActionButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.ui.draw.clip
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
import androidx.compose.runtime.LaunchedEffect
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
    LISTES("Listes", Icons.Rounded.MusicNote),
    TITRES("Chansons", Icons.Rounded.MusicNote),
    ARTISTES("Artistes", Icons.Rounded.Person),
    DOSSIERS("Dossiers", Icons.Rounded.Folder),
    GENRES("Genres", Icons.Rounded.MusicNote),
}

private enum class SortBy(val label: String) {
    TITRE("Titre"), ARTISTE("Artiste"), AJOUT("Date ajoutée"), DUREE("Durée");

    fun sort(list: List<Track>): List<Track> = when (this) {
        TITRE -> list.sortedBy { it.title.lowercase() }
        ARTISTE -> list.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
        AJOUT -> list.sortedByDescending { it.dateAdded }
        DUREE -> list.sortedByDescending { it.durationMs }
    }
}

/** [chain] : pour un dossier, ses titres puis ceux des dossiers suivants (ordre de l'onglet Dossiers). */
data class TrackGroup(val title: String, val subtitle: String, val tracks: List<Track>, val chain: List<Track>? = null)

/** Section « Musique » : titres, artistes, dossiers. */
@Composable
fun MusicSection(
    vm: LibraryViewModel,
    player: PlayerConnection,
    onAddToPlaylist: (AddRequest) -> Unit,
    searchOpen: Boolean = false,
    onCloseSearch: () -> Unit = {},
    playlists: @Composable () -> Unit = {},
) {
    val allTracks by vm.tracks.collectAsStateWithLifecycle()
    val libSettings by LibrarySettings.state.collectAsStateWithLifecycle()
    // Doublons (même titre, même durée) masqués si l'option est active
    val tracks = remember(allTracks, libSettings.hideDuplicates) {
        if (libSettings.hideDuplicates) Duplicates.filter(allTracks) else allTracks
    }
    val loading by vm.loading.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var tab by rememberSaveable {
        mutableStateOf(UiPrefs.get(ctx, "libtab")?.let { runCatching { LibTab.valueOf(it) }.getOrNull() } ?: LibTab.TITRES)
    }
    LaunchedEffect(tab) { UiPrefs.put(ctx, "libtab", tab.name) }
    var openGroup by remember { mutableStateOf<TrackGroup?>(null) }
    BackHandler(enabled = openGroup != null) { openGroup = null }

    val artists = remember(tracks) {
        tracks.groupBy { it.artist }.map { (name, t) ->
            TrackGroup(name, "${t.map { it.albumId }.distinct().size} albums  ·  ${t.size} titres",
                t.sortedWith(compareBy({ it.album.lowercase() }, { it.trackNumber })))
        }.sortedBy { it.title.lowercase() }
    }
    var folderSort by remember { mutableStateOf(FolderSort.saved(ctx)) }
    val folders = remember(tracks, folderSort) {
        val base = folderSort.sort(tracks.groupBy { it.folder }.map { (name, t) ->
            TrackGroup(name, "${t.size} titres", t.sortedBy { it.title.lowercase() })
        })
        // Lecture enchaînée : le dossier choisi, puis les suivants
        base.mapIndexed { i, g -> g.copy(chain = base.drop(i).flatMap { it.tracks }) }
    }

    val genres = remember(tracks) {
        tracks.groupBy { it.genre.ifEmpty { "Genre inconnu" } }.map { (name, t) ->
            TrackGroup(name, "${t.size} chansons", t.sortedBy { it.title.lowercase() })
        }.sortedWith(compareBy({ it.title == "Genre inconnu" }, { it.title.lowercase() }))
    }
    if (searchOpen && tab != LibTab.TITRES) tab = LibTab.TITRES

    val addTracks = { list: List<Track> -> onAddToPlaylist(AddRequest(PlaylistKind.AUDIO, list.map { it.id })) }

    Box(Modifier.fillMaxSize()) {
        val group = openGroup
        when {
            loading && tracks.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            tracks.isEmpty() -> CenterMessage("Aucun fichier audio trouvé sur l'appareil.", "ACTUALISER") { vm.load() }
            group != null -> GroupDetail(group, player, onBack = { openGroup = null }, onAdd = addTracks)
            else -> Column(Modifier.fillMaxSize()) {
                if (LocalSkin.current.flat) {
                    // Flat design : onglets en segments dans un panneau
                    SegmentedTabs(LibTab.entries.map { it.label }, tab.ordinal) { tab = LibTab.entries[it] }
                } else ScrollableTabRow(
                    selectedTabIndex = tab.ordinal,
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    edgePadding = 8.dp,
                    indicator = { positions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(positions[tab.ordinal]),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    },
                    divider = { AccentLine() },
                ) {
                    LibTab.entries.forEach { t ->
                        Tab(
                            selected = tab == t,
                            onClick = { tab = t },
                            text = {
                                Text(t.label, style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (tab == t) FontWeight.SemiBold else FontWeight.Normal)
                            },
                            selectedContentColor = MaterialTheme.colorScheme.onSurface,
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                when (tab) {
                    LibTab.LISTES -> playlists()
                    LibTab.TITRES -> AllTracks(tracks, player, addTracks, searchOpen, onCloseSearch)
                    LibTab.ARTISTES -> GroupList(artists, player) { openGroup = it }
                    LibTab.DOSSIERS -> FoldersTab(
                        allFolders = folders, player = player, sort = folderSort,
                        onSort = { folderSort = it; UiPrefs.put(ctx, "folder_sort", it.name) },
                        onRescan = { rescanLibrary(ctx) { vm.load() } },
                        onAddToPlaylist = addTracks,
                        onOpen = { openGroup = it },
                    )
                    LibTab.GENRES -> GroupList(genres, player) { openGroup = it }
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
private fun AllTracks(
    tracks: List<Track>,
    player: PlayerConnection,
    onAdd: (List<Track>) -> Unit,
    searchOpen: Boolean,
    onCloseSearch: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var sortBy by rememberSaveable { mutableStateOf(SortBy.TITRE) }
    var sortMenu by remember { mutableStateOf(false) }
    if (!searchOpen && query.isNotEmpty()) query = ""
    val filtered = remember(tracks, query, sortBy) {
        sortBy.sort(
            if (query.isBlank()) tracks else tracks.filter {
                it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true)
            }
        )
    }
    Column(Modifier.fillMaxSize()) {
        if (searchOpen) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Rechercher un titre, un artiste, un album") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { IconButton(onClick = onCloseSearch) { Icon(Icons.Rounded.Close, "Fermer la recherche") } },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${filtered.size} chanson${if (filtered.size > 1) "s" else ""}",
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Box {
                androidx.compose.material3.TextButton(onClick = { sortMenu = true }) {
                    Text(sortBy.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(Icons.AutoMirrored.Rounded.Sort, "Trier", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp).size(20.dp))
                }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    SortBy.entries.forEach { o ->
                        DropdownMenuItem(
                            text = { Text(o.label, fontWeight = if (o == sortBy) FontWeight.SemiBold else FontWeight.Normal) },
                            onClick = { sortBy = o; sortMenu = false },
                        )
                    }
                }
            }
        }
        TrackList(filtered, player, onAdd, fab = {
            FloatingActionButton(
                onClick = { player.play(filtered, 0, shuffled = true) },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
            ) { Icon(Icons.Rounded.Shuffle, "Tout lire en aléatoire") }
        })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackList(
    tracks: List<Track>,
    player: PlayerConnection,
    onAdd: (List<Track>) -> Unit,
    header: (@Composable () -> Unit)? = null,
    fab: (@Composable () -> Unit)? = null,
    chain: List<Track>? = null,
) {
    // Mode Sélection : appui long sur un titre
    var selected by remember(tracks) { mutableStateOf<Set<Long>>(emptySet()) }
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }
    fun chosen() = tracks.filter { it.id in selected }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = if (selecting) 120.dp else if (fab != null) 88.dp else 8.dp)) {
            if (header != null) item { header() }
            itemsIndexed(tracks, key = { _, t -> t.id }) { index, t ->
                TrackRow(
                    t,
                    isCurrent = player.currentMediaId == t.id.toString(),
                    selected = if (selecting) t.id in selected else null,
                    onClick = { if (selecting) selected = selected.toggle(t.id) else if (chain != null) player.play(chain, chain.indexOfFirst { it.id == t.id }.coerceAtLeast(0)) else player.play(tracks, index) },
                    onLongClick = { selected = selected.toggle(t.id) },
                    onPlayNext = { player.playNext(listOf(t)) },
                    onEnqueue = { player.enqueue(listOf(t)) },
                    onAddToPlaylist = { onAdd(listOf(t)) },
                )
            }
        }
        if (!selecting && fab != null) Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) { fab() }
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
                    else -> androidx.compose.ui.graphics.Color.Transparent
                }
            )
            .padding(start = if (selected != null) 4.dp else 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected != null) Checkbox(checked = selected, onCheckedChange = { onClick() })
        Artwork(t.uri, Modifier.size(56.dp), corner = 10.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                t.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val hasLyrics by androidx.compose.runtime.produceState(false, t.id) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.exemple.lecteuraudio.data.Lyrics.quickHas(context, t)
                    }
                }
                if (hasLyrics) {
                    Text(
                        "PAROLES", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(50))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    "${t.artist}  ·  ${formatTime(t.durationMs)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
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
                Artwork(g.tracks.first().uri, Modifier.size(60.dp), corner = 10.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(g.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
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
    TrackList(group.tracks, player, onAdd, chain = group.chain, header = {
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
                        Button(onClick = { player.play(group.chain ?: group.tracks, 0) }) {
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
fun MiniPlayer(player: PlayerConnection, onOpen: () -> Unit, extended: Boolean = false) {
    if (!player.hasMedia) return
    var showQueue by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(player.controller) {
        while (true) {
            progress = if (player.durationMs > 0) (player.position().toFloat() / player.durationMs).coerceIn(0f, 1f) else 0f
            kotlinx.coroutines.delay(500)
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .glass(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(player.currentUri, Modifier.size(50.dp), corner = 10.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(player.metadata.title?.toString() ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium)
                Text(
                    player.metadata.artist?.toString() ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (extended) {
                IconButton(onClick = rememberDoubleClick(player::previous, player::previousGroup), modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, "Précédent", modifier = Modifier.size(34.dp))
                }
            }
            IconButton(onClick = player::togglePlay, modifier = Modifier.size(if (extended) 60.dp else 52.dp)) {
                Icon(
                    if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    "Lecture", modifier = Modifier.size(if (extended) 40.dp else 34.dp),
                )
            }
            if (extended) {
                IconButton(onClick = rememberDoubleClick(player::next, player::nextGroup), modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.SkipNext, "Suivant", modifier = Modifier.size(34.dp))
                }
            }
            IconButton(onClick = { showQueue = true }, modifier = Modifier.size(52.dp)) {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, "File d'attente", modifier = Modifier.size(28.dp))
            }
        }
        // Avancement du titre
        Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxWidth(progress).height(2.dp).background(MaterialTheme.colorScheme.primary))
        }
    }
    if (showQueue) QueueSheet(player) { showQueue = false }
}

/** Onglets « segments » du Flat design : un panneau, l'onglet actif sur fond teinté. */
@Composable
fun SegmentedTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)
            .glass(RoundedCornerShape(20.dp)).padding(4.dp),
    ) {
        labels.forEachIndexed { i, l ->
            val on = i == selected
            Box(
                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (on) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(l, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}
