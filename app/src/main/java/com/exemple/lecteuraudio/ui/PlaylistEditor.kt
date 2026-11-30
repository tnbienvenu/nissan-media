package com.exemple.lecteuraudio.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import com.exemple.lecteuraudio.data.Duplicates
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.exemple.lecteuraudio.data.Playlist
import com.exemple.lecteuraudio.data.PlaylistKind
import com.exemple.lecteuraudio.data.PlaylistRepository
import com.exemple.lecteuraudio.data.Track
import com.exemple.lecteuraudio.data.Video

/** Une ligne affichable d'une liste (titre audio ou vidéo). */
private class Item(val id: Long, val title: String, val subtitle: String, val uri: Uri, val sortKeys: Map<String, Comparable<*>>)

private fun Track.toItem() = Item(
    id, title, "$artist  ·  ${formatTime(durationMs)}", uri,
    mapOf("titre" to title.lowercase(), "artiste" to artist.lowercase(), "album" to album.lowercase(), "duree" to durationMs, "dossier" to folder.lowercase()),
)

private fun Video.toItem() = Item(
    id, title, "${formatTime(durationMs)}  ·  $folder", uri,
    mapOf("titre" to title.lowercase(), "duree" to durationMs, "dossier" to folder.lowercase()),
)

private data class SortOption(val label: String, val key: String?, val descending: Boolean = false)

private val AUDIO_SORTS = listOf(
    SortOption("Titre (A → Z)", "titre"),
    SortOption("Artiste", "artiste"),
    SortOption("Album", "album"),
    SortOption("Durée (courte → longue)", "duree"),
    SortOption("Durée (longue → courte)", "duree", descending = true),
    SortOption("Dossier", "dossier"),
)
private val VIDEO_SORTS = listOf(
    SortOption("Titre (A → Z)", "titre"),
    SortOption("Durée (courte → longue)", "duree"),
    SortOption("Durée (longue → courte)", "duree", descending = true),
    SortOption("Dossier", "dossier"),
)

/** Écran d'une liste de lecture : lecture, ajout, tri, modification, sélection. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistEditor(
    p: Playlist,
    tracks: List<Track>,
    videos: List<Video>,
    tracksById: Map<Long, Track>,
    videosById: Map<Long, Video>,
    player: PlayerConnection,
    onPlayVideos: (List<Video>, Int) -> Unit,
    startWithAdd: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val isAudio = p.kind == PlaylistKind.AUDIO
    var editing by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable(p.id) { mutableStateOf(startWithAdd) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var headerMenu by remember { mutableStateOf(false) }
    // Mode Sélection (appui long) : positions sélectionnées dans la liste
    var selected by remember(p.itemIds) { mutableStateOf<Set<Int>>(emptySet()) }
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }

    val items: List<Item?> = p.itemIds.map { id ->
        if (isAudio) tracksById[id]?.toItem() else videosById[id]?.toItem()
    }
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

    fun sortBy(o: SortOption) {
        // Les fichiers introuvables restent en fin de liste
        @Suppress("UNCHECKED_CAST")
        fun cmp(a: Item?, b: Item?): Int {
            val ka = a?.sortKeys?.get(o.key) as Comparable<Any>?
            val kb = b?.sortKeys?.get(o.key) as Comparable<Any>?
            return when {
                ka == null && kb == null -> 0
                ka == null -> 1
                kb == null -> -1
                o.descending -> kb.compareTo(ka)
                else -> ka.compareTo(kb)
            }
        }
        val sorted = p.itemIds.zip(items).sortedWith { a, b -> cmp(a.second, b.second) }
        PlaylistRepository.setItems(p.id, sorted.map { it.first })
        Toast.makeText(context, "Liste triée : ${o.label.lowercase()}", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize()) {
        // En-tête
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
            Column(Modifier.weight(1f)) {
                Text(p.name.uppercase(), style = SectionTitle, color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${p.itemIds.size} ${if (isAudio) "titres" else "vidéos"}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { headerMenu = true }) { Icon(Icons.Rounded.MoreVert, "Options") }
                DropdownMenu(expanded = headerMenu, onDismissRequest = { headerMenu = false }) {
                    DropdownMenuItem(text = { Text("Renommer la liste") }, onClick = { headerMenu = false; renaming = true })
                    DropdownMenuItem(text = { Text("Effacer les doublons") }, enabled = p.itemIds.size > 1, onClick = {
                        headerMenu = false
                        val seen = HashSet<String>()
                        val kept = p.itemIds.filterIndexed { i, id ->
                            val it = items[i]
                            val key = if (it == null) "id:$id"
                                else Duplicates.key(it.title, (it.sortKeys["duree"] as? Long) ?: 0L)
                            seen.add(key)
                        }
                        val removed = p.itemIds.size - kept.size
                        if (removed > 0) PlaylistRepository.setItems(p.id, kept)
                        Toast.makeText(context, if (removed == 0) "Aucun doublon" else "$removed doublon${if (removed > 1) "s" else ""} retiré${if (removed > 1) "s" else ""}",
                            Toast.LENGTH_SHORT).show()
                    })
                    DropdownMenuItem(text = { Text("Vider la liste") }, enabled = p.itemIds.isNotEmpty(),
                        onClick = { headerMenu = false; clearing = true })
                    DropdownMenuItem(text = { Text("Supprimer la liste") }, onClick = { headerMenu = false; deleting = true })
                }
            }
        }

        // Barre d'actions
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (editing) {
                Button(onClick = { editing = false }) {
                    Icon(Icons.Rounded.Check, null); Spacer(Modifier.width(4.dp)); Text("TERMINÉ")
                }
                Text("Monte, descends ou retire les éléments.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Button(onClick = { playFrom(0) }, enabled = p.itemIds.isNotEmpty()) {
                    Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("LIRE")
                }
                if (isAudio) {
                    OutlinedButton(onClick = { playFrom(0, shuffled = true) }, enabled = p.itemIds.isNotEmpty()) {
                        Icon(Icons.Rounded.Shuffle, "Lecture aléatoire")
                    }
                }
                OutlinedButton(onClick = { adding = true }) {
                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text("AJOUTER")
                }
                Box {
                    OutlinedButton(onClick = { sortMenu = true }, enabled = p.itemIds.size > 1) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, null); Spacer(Modifier.width(4.dp)); Text("TRIER")
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        (if (isAudio) AUDIO_SORTS else VIDEO_SORTS).forEach { o ->
                            DropdownMenuItem(text = { Text(o.label) }, onClick = { sortMenu = false; sortBy(o) })
                        }
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Inverser l'ordre") }, onClick = {
                            sortMenu = false; PlaylistRepository.setItems(p.id, p.itemIds.reversed())
                        })
                        DropdownMenuItem(text = { Text("Mélanger") }, onClick = {
                            sortMenu = false; PlaylistRepository.setItems(p.id, p.itemIds.shuffled())
                        })
                    }
                }
                OutlinedButton(onClick = { editing = true }, enabled = p.itemIds.isNotEmpty()) {
                    Icon(Icons.Rounded.Edit, null); Spacer(Modifier.width(4.dp)); Text("MODIFIER")
                }
            }
        }

        if (p.itemIds.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Cette liste est vide.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { adding = true }) {
                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp))
                    Text(if (isAudio) "AJOUTER DES TITRES" else "AJOUTER DES VIDÉOS")
                }
            }
        }

        Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = if (selecting) 120.dp else 16.dp)) {
            itemsIndexed(p.itemIds) { index, id ->
                val item = items[index]
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(
                            enabled = !editing,
                            onClick = { if (selecting) selected = selected.toggle(index) else if (item != null) playFrom(index) },
                            onLongClick = { selected = selected.toggle(index) },
                        )
                        .background(
                            if (index in selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            else androidx.compose.ui.graphics.Color.Transparent
                        )
                        .padding(start = if (selecting) 4.dp else 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selecting) Checkbox(checked = index in selected, onCheckedChange = { selected = selected.toggle(index) })
                    if (editing) {
                        Text("${index + 1}", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(28.dp))
                    }
                    Artwork(
                        item?.uri, Modifier.size(width = if (isAudio) 48.dp else 80.dp, height = 48.dp),
                        placeholder = if (isAudio) Icons.AutoMirrored.Rounded.QueueMusic else Icons.Rounded.Movie,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item?.title ?: "Fichier introuvable", maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (item == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                        item?.let { i ->
                            Text(i.subtitle, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                    if (editing) {
                        IconButton(onClick = { PlaylistRepository.move(p.id, index, index - 1) }, enabled = index > 0) {
                            Icon(Icons.Rounded.KeyboardArrowUp, "Monter")
                        }
                        IconButton(onClick = { PlaylistRepository.move(p.id, index, index + 1) }, enabled = index < p.itemIds.lastIndex) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Descendre")
                        }
                        IconButton(onClick = { PlaylistRepository.removeAt(p.id, index) }) {
                            Icon(Icons.Rounded.Close, "Retirer", tint = MaterialTheme.colorScheme.error)
                        }
                    } else if (!selecting) {
                        ItemMenu(
                            onTop = { PlaylistRepository.move(p.id, index, 0) },
                            canTop = index > 0,
                            onRemove = { PlaylistRepository.removeAt(p.id, index) },
                        )
                    }
                }
            }
        }
        if (selecting) {
            val order = selected.sorted()
            SelectionBar(
                count = selected.size, total = p.itemIds.size,
                onToggleAll = { selected = if (selected.size == p.itemIds.size) emptySet() else p.itemIds.indices.toSet() },
                actions = listOf(
                    SelectionAction("Lire", Icons.Rounded.PlayArrow) {
                        if (isAudio) player.play(order.mapNotNull { tracksById[p.itemIds[it]] }, 0)
                        else order.mapNotNull { videosById[p.itemIds[it]] }.takeIf { it.isNotEmpty() }?.let { onPlayVideos(it, 0) }
                        selected = emptySet()
                    },
                    SelectionAction("En tête", Icons.Rounded.VerticalAlignTop) {
                        val top = order.map { p.itemIds[it] }
                        val rest = p.itemIds.filterIndexed { i, _ -> i !in selected }
                        PlaylistRepository.setItems(p.id, top + rest)
                        selected = emptySet()
                    },
                    SelectionAction("Retirer", Icons.Rounded.Close) {
                        PlaylistRepository.setItems(p.id, p.itemIds.filterIndexed { i, _ -> i !in selected })
                        selected = emptySet()
                    },
                ),
                onClose = { selected = emptySet() },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        }
    }

    if (adding) {
        val candidates = remember(tracks, videos, isAudio) {
            if (isAudio) tracks.sortedBy { it.title.lowercase() }.map { it.toItem() }
            else videos.sortedBy { it.title.lowercase() }.map { it.toItem() }
        }
        AddItemsDialog(
            title = if (isAudio) "AJOUTER DES TITRES" else "AJOUTER DES VIDÉOS",
            candidates = candidates,
            alreadyIn = p.itemIds.toSet(),
            placeholder = if (isAudio) Icons.AutoMirrored.Rounded.QueueMusic else Icons.Rounded.Movie,
            onDismiss = { adding = false },
            onAdd = { ids ->
                val n = PlaylistRepository.addNew(p.id, ids)
                adding = false
                Toast.makeText(context, "$n ajouté${if (n > 1) "s" else ""} à « ${p.name} »", Toast.LENGTH_SHORT).show()
            },
        )
    }
    if (renaming) {
        NameDialog("Renommer la liste", p.name, onDismiss = { renaming = false }) { name ->
            PlaylistRepository.rename(p.id, name)
            renaming = false
        }
    }
    if (clearing) {
        ConfirmDialog("Retirer tous les éléments de « ${p.name} » ? Les fichiers ne seront pas effacés.",
            onDismiss = { clearing = false }) { PlaylistRepository.setItems(p.id, emptyList()) }
    }
    if (deleting) {
        ConfirmDialog("Supprimer la liste « ${p.name} » ? Les fichiers ne seront pas effacés.",
            onDismiss = { deleting = false }) {
            PlaylistRepository.delete(p.id)
            onBack()
        }
    }
}

@Composable
private fun ItemMenu(onTop: () -> Unit, canTop: Boolean, onRemove: () -> Unit) {
    Box {
        var open by remember { mutableStateOf(false) }
        IconButton(onClick = { open = true }) {
            Icon(Icons.Rounded.MoreVert, "Options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Placer en tête de liste") }, enabled = canTop,
                leadingIcon = { Icon(Icons.Rounded.VerticalAlignTop, null) },
                onClick = { open = false; onTop() },
            )
            DropdownMenuItem(
                text = { Text("Retirer de la liste") },
                leadingIcon = { Icon(Icons.Rounded.Close, null) },
                onClick = { open = false; onRemove() },
            )
        }
    }
}

/** Sélection multiple, avec recherche, des titres ou vidéos à ajouter. */
@Composable
private fun AddItemsDialog(
    title: String,
    candidates: List<Item>,
    alreadyIn: Set<Long>,
    placeholder: ImageVector,
    onDismiss: () -> Unit,
    onAdd: (List<Long>) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(linkedSetOf<Long>()) }
    val shown = remember(candidates, query) {
        if (query.isBlank()) candidates
        else candidates.filter { it.title.contains(query, true) || it.subtitle.contains(query, true) }
    }
    val selectable = shown.filter { it.id !in alreadyIn }
    val allShownSelected = selectable.isNotEmpty() && selectable.all { it.id in selected }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Annuler") }
                    Text(title, style = SectionTitle, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                    Button(onClick = { onAdd(selected.toList()) }, enabled = selected.isNotEmpty()) {
                        Text("AJOUTER (${selected.size})")
                    }
                }
                AccentLine()
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text("Rechercher") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true, shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${shown.size} résultat${if (shown.size > 1) "s" else ""}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    TextButton(enabled = selectable.isNotEmpty(), onClick = {
                        selected = LinkedHashSet(selected).apply {
                            if (allShownSelected) selectable.forEach { remove(it.id) } else selectable.forEach { add(it.id) }
                        }
                    }) { Text(if (allShownSelected) "TOUT DÉSÉLECTIONNER" else "TOUT SÉLECTIONNER") }
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(shown, key = { it.id }) { c ->
                        val inList = c.id in alreadyIn
                        val checked = inList || c.id in selected
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(enabled = !inList) {
                                    selected = LinkedHashSet(selected).apply { if (!add(c.id)) remove(c.id) }
                                }
                                .background(
                                    if (checked && !inList) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                    else androidx.compose.ui.graphics.Color.Transparent
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, enabled = !inList, onCheckedChange = { v ->
                                selected = LinkedHashSet(selected).apply { if (v) add(c.id) else remove(c.id) }
                            })
                            Artwork(c.uri, Modifier.size(44.dp), placeholder = placeholder)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (checked && !inList) FontWeight.SemiBold else FontWeight.Normal)
                                Text(if (inList) "Déjà dans la liste" else c.subtitle, maxLines = 1,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (inList) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
