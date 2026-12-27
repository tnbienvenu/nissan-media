package com.exemple.lecteuraudio.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.exemple.lecteuraudio.MainActivity
import com.exemple.lecteuraudio.R
import com.exemple.lecteuraudio.data.Track

/** Ordre de la liste des dossiers (réglage « Options de la liste »). */
enum class FolderSort(val label: String) {
    NOM_AZ("Nom (A → Z)"), NOM_ZA("Nom (Z → A)"), PLUS("Plus de titres d'abord"), MOINS("Moins de titres d'abord");

    fun sort(groups: List<TrackGroup>): List<TrackGroup> = when (this) {
        NOM_AZ -> groups.sortedBy { it.title.lowercase() }
        NOM_ZA -> groups.sortedByDescending { it.title.lowercase() }
        PLUS -> groups.sortedWith(compareByDescending<TrackGroup> { it.tracks.size }.thenBy { it.title.lowercase() })
        MOINS -> groups.sortedWith(compareBy<TrackGroup> { it.tracks.size }.thenBy { it.title.lowercase() })
    }

    companion object {
        fun saved(c: Context) = UiPrefs.get(c, "folder_sort")?.let { runCatching { valueOf(it) }.getOrNull() } ?: NOM_AZ
    }
}

/** Raccourci du lanceur qui rouvre l'application sur l'onglet Dossiers. */
fun pinFoldersShortcut(context: Context) {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
        Toast.makeText(context, "Le lanceur de cet appareil ne permet pas d'ajouter un raccourci.", Toast.LENGTH_LONG).show()
        return
    }
    val intent = Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_VIEW)
        .putExtra(MainActivity.EXTRA_OPEN_TAB, "DOSSIERS")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val info = ShortcutInfoCompat.Builder(context, "dossiers")
        .setShortLabel("Dossiers")
        .setLongLabel("Nissan Média : Dossiers")
        .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
        .setIntent(intent)
        .build()
    ShortcutManagerCompat.requestPinShortcut(context, info, null)
}

/** Onglet Dossiers : liste, menu (Sélectionner, Rescanner, Ajouter à l'accueil, Options de la liste). */
@Composable
fun FoldersTab(
    allFolders: List<TrackGroup>,
    player: PlayerConnection,
    sort: FolderSort,
    onSort: (FolderSort) -> Unit,
    onRescan: () -> Unit,
    onAddToPlaylist: (List<Track>) -> Unit,
    onOpen: (TrackGroup) -> Unit,
) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var options by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val folders = remember(allFolders, query) {
        if (query.isBlank()) allFolders
        else allFolders.filter { g -> matchesQuery(query, g.title, g.tracks.joinToString(" ") { it.title + " " + it.artist }) }
    }
    val chosen = folders.filter { it.title in selected }
    val chosenTracks = chosen.flatMap { it.tracks }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (selecting) "${selected.size} sélectionné(s)" else if (query.isBlank()) "${folders.size} dossiers" else "${folders.size} sur ${allFolders.size} dossiers",
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (selecting) {
                IconButton(onClick = { selecting = false; selected = emptySet() }) { Icon(Icons.Rounded.Close, "Annuler la sélection") }
            } else IconButton(onClick = { searching = !searching; if (!searching) query = "" }, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.Search, "Rechercher un dossier")
            }
            if (!selecting) Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(52.dp)) { Icon(Icons.Rounded.MoreVert, "Menu des dossiers") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Sélectionner") }, leadingIcon = { Icon(Icons.Rounded.Checklist, null) },
                        onClick = { menu = false; selecting = true })
                    DropdownMenuItem(text = { Text("Rescanner") }, leadingIcon = { Icon(Icons.Rounded.Refresh, null) },
                        onClick = { menu = false; onRescan() })
                    DropdownMenuItem(text = { Text("Ajouter à l'accueil") }, leadingIcon = { Icon(Icons.Rounded.DriveFileMove, null) },
                        onClick = { menu = false; pinFoldersShortcut(ctx) })
                    DropdownMenuItem(text = { Text("Options de la liste") }, leadingIcon = { Icon(Icons.Rounded.Tune, null) },
                        onClick = { menu = false; options = true })
                }
            }
        }
        if (searching) ListSearchField(query, { query = it }, "Rechercher un dossier ou un titre") { searching = false; query = "" }
        LazyColumn(Modifier.weight(1f)) {
            items(folders, key = { it.title }) { g ->
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { if (selecting) selected = if (g.title in selected) selected - g.title else selected + g.title else onOpen(g) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selecting) {
                        Checkbox(checked = g.title in selected, onCheckedChange = {
                            selected = if (it) selected + g.title else selected - g.title
                        })
                        Spacer(Modifier.width(6.dp))
                    }
                    Artwork(g.tracks.first().uri, Modifier.size(60.dp), corner = 10.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        Text(g.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    if (!selecting) IconButton(onClick = { player.play(g.tracks, 0) }) {
                        Icon(Icons.Rounded.PlayArrow, "Lire", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        if (selecting && selected.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { player.play(chosenTracks, 0); selecting = false; selected = emptySet() }) { Text("LIRE") }
                TextButton(onClick = { player.enqueue(chosenTracks); selecting = false; selected = emptySet() }) { Text("À LA FILE") }
                TextButton(onClick = { onAddToPlaylist(chosenTracks); selecting = false; selected = emptySet() }) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null); Spacer(Modifier.width(4.dp)); Text("À UNE LISTE")
                }
            }
        }
    }

    if (options) AlertDialog(
        onDismissRequest = { options = false },
        title = { Text("Options de la liste") },
        text = {
            Column {
                Text("Trier les dossiers", fontWeight = FontWeight.SemiBold)
                FolderSort.entries.forEach { s ->
                    Row(Modifier.fillMaxWidth().clickable { onSort(s); options = false }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = sort == s, onClick = { onSort(s); options = false })
                        Text(s.label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { options = false }) { Text("FERMER") } },
    )
}

/** Relance l'analyse du stockage : les fichiers audio trouvés sont soumis au scanner média, puis la bibliothèque est rechargée. */
fun rescanLibrary(context: Context, silent: Boolean = false, reload: () -> Unit) {
    if (!silent) Toast.makeText(context, "Analyse de la bibliothèque…", Toast.LENGTH_SHORT).show()
    val app = context.applicationContext
    Thread {
        val exts = setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav", "wma", "ape")
        val found = ArrayList<String>()
        fun walk(dir: java.io.File, depth: Int) {
            if (depth > 6 || found.size > 20000) return
            dir.listFiles()?.forEach { f ->
                if (f.name.startsWith(".")) return@forEach
                if (f.isDirectory) { if (f.name != "Android") walk(f, depth + 1) }
                else if (f.extension.lowercase() in exts) found += f.absolutePath
            }
        }
        runCatching { walk(android.os.Environment.getExternalStorageDirectory(), 0) }
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        if (found.isEmpty()) { handler.post { reload() }; return@Thread }
        android.media.MediaScannerConnection.scanFile(app, found.toTypedArray(), null) { _, _ -> }
        handler.postDelayed({ reload() }, 3000)
        handler.postDelayed({ reload() }, 8000)
    }.start()
}
