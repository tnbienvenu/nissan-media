package com.exemple.lecteuraudio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Favorite
import com.exemple.lecteuraudio.data.PlayStats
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
import androidx.compose.material.icons.rounded.Search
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
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var creating by remember { mutableStateOf(false) }
    var justCreated by remember { mutableStateOf<Long?>(null) }
    var renamingList by remember { mutableStateOf<Playlist?>(null) }
    var deletingList by remember { mutableStateOf<Playlist?>(null) }

    val stats by PlayStats.state.collectAsStateWithLifecycle()
    var smartOpen by remember { mutableStateOf<TrackGroup?>(null) }
    val smart = remember(tracks, stats) {
        listOf(
            SmartList("Les plus joués", PlayStats.mostPlayed(tracks, stats), Icons.Rounded.Whatshot),
            SmartList("Derniers ajoutés", PlayStats.recentlyAdded(tracks), Icons.Rounded.NewReleases),
            SmartList("Joués récemment", PlayStats.recentlyPlayed(tracks, stats), Icons.Rounded.History),
            SmartList("Favoris", PlayStats.favorites(tracks, stats), Icons.Rounded.Favorite),
        )
    }
    smartOpen?.let { g ->
        BackHandler { smartOpen = null }
        // Liste rafraîchie (ex. un favori retiré)
        val fresh = smart.find { it.title == g.title }?.let { TrackGroup(it.title, "${it.tracks.size} chansons", it.tracks) } ?: g
        if (fresh.tracks.isEmpty()) {
            Column(Modifier.fillMaxSize()) {
                IconButton(onClick = { smartOpen = null }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
                Text("« ${g.title} » est vide pour l'instant.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp))
            }
        } else TrackGroupScreen(fresh, player, onBack = { smartOpen = null })
        return
    }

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
            if (LocalSkin.current.flat) {
                SegmentedTabs(listOf("Audio", "Vidéo"), kind.ordinal) { kind = PlaylistKind.entries[it] }
            } else TabRow(
                selectedTabIndex = kind.ordinal,
                containerColor = Color.Transparent,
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

            if (searching) {
                ListSearchField(query, { query = it }, "Rechercher une liste ou un titre") { searching = false; query = "" }
            } else Row(Modifier.fillMaxWidth().padding(end = 8.dp), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { searching = true }) { Icon(Icons.Rounded.Search, "Rechercher une liste") }
            }

            val lists = playlists.filter { it.kind == kind }.filter { p ->
                query.isBlank() || matchesQuery(
                    query, p.name,
                    if (p.kind == PlaylistKind.AUDIO) p.itemIds.mapNotNull { tracksById[it] }.joinToString(" ") { it.title + " " + it.artist }
                    else p.itemIds.mapNotNull { videosById[it] }.joinToString(" ") { it.title },
                )
            }
            val smartShown = if (query.isBlank()) smart else smart.filter { sl ->
                matchesQuery(query, sl.title, sl.tracks.joinToString(" ") { it.title + " " + it.artist })
            }
            if (lists.isEmpty() && smartShown.isEmpty() || (lists.isEmpty() && kind == PlaylistKind.VIDEO)) {
                Text(
                    if (query.isNotBlank()) "Aucun résultat pour « $query »."
                    else if (kind == PlaylistKind.AUDIO)
                        "Aucune liste audio.\nCrée-en une, ou utilise le menu ⋮ d'un titre."
                    else "Aucune liste vidéo.\nCrée-en une, ou utilise le menu ⋮ d'une vidéo.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 96.dp),
            ) {
                if (kind == PlaylistKind.AUDIO) {
                    items(smartShown, key = { "smart_" + it.title }) { sl ->
                        SmartTile(sl,
                            onOpen = { smartOpen = TrackGroup(sl.title, "${sl.tracks.size} chansons", sl.tracks) },
                            onPlay = { player.play(sl.tracks, 0) })
                    }
                    item(span = { GridItemSpan(maxLineSpan) }, key = "titre_listes") {
                        Text("Mes listes de lecture", style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp))
                    }
                }
                items(lists, key = { it.id }) { p ->
                    val firstUri = if (p.kind == PlaylistKind.AUDIO)
                        p.itemIds.firstNotNullOfOrNull { tracksById[it] }?.uri
                    else p.itemIds.firstNotNullOfOrNull { videosById[it] }?.uri
                    PlaylistCard(
                        p, firstUri,
                        onOpen = { openId = p.id },
                        onPlay = { playPlaylist(p) },
                        onRename = { renamingList = p },
                        onDelete = { deletingList = p },
                    )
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

class SmartList(val title: String, val tracks: List<Track>, val icon: androidx.compose.ui.graphics.vector.ImageVector)

/** Tuile illustrée d'une liste automatique (pochette du premier titre, titre, nombre, bouton ▶). */
@Composable
private fun SmartTile(sl: SmartList, onOpen: () -> Unit, onPlay: () -> Unit) {
    Box(
        Modifier
            .padding(4.dp)
            .fillMaxWidth()
            .aspectRatio(1.4f)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
    ) {
        if (sl.tracks.isNotEmpty()) {
            Artwork(sl.tracks.first().uri, Modifier.fillMaxSize(), sizePx = 400, corner = 0.dp, placeholder = sl.icon)
        } else {
            Box(Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(Palette.BleuSombre, Palette.PanneauClair))), contentAlignment = Alignment.Center) {
                Icon(sl.icon, null, tint = Palette.Argent.copy(alpha = 0.5f), modifier = Modifier.size(40.dp))
            }
        }
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))))
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 12.dp, end = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(sl.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${sl.tracks.size} chansons", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
            }
            if (sl.tracks.isNotEmpty()) {
                IconButton(onClick = onPlay) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, "Lire", tint = Color.Black)
                    }
                }
            }
        }
    }
}
