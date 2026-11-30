package com.exemple.lecteuraudio.ui

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.exemple.lecteuraudio.data.Lyrics
import com.exemple.lecteuraudio.data.PlaylistKind
import com.exemple.lecteuraudio.data.Track
import com.exemple.lecteuraudio.normalization.LoudnessStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

/** Menu ⋮ du titre en cours : liste, infos, paroles, artiste, album, dossier, suppression. */
@Composable
fun TrackMenu(
    player: PlayerConnection,
    track: Track?,
    allTracks: List<Track>,
    onShowGroup: (TrackGroup) -> Unit,
    onLibraryChanged: () -> Unit,
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var addRequest by remember { mutableStateOf<AddRequest?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun afterDelete() {
        player.removeFromQueue(player.currentIndex)
        onLibraryChanged()
        Toast.makeText(context, "Fichier supprimé", Toast.LENGTH_SHORT).show()
    }
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) afterDelete()
    }
    fun delete(t: Track) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                // Android affiche sa propre demande de confirmation
                val pi = MediaStore.createDeleteRequest(context.contentResolver, listOf(t.uri))
                deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            } else if (context.contentResolver.delete(t.uri, null, null) > 0) {
                afterDelete()
            }
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= 29 && e is RecoverableSecurityException) {
                deleteLauncher.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
            } else {
                Toast.makeText(context, "Suppression impossible", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun group(title: String, subtitle: String, filter: (Track) -> Boolean, sort: Comparator<Track>) {
        val list = allTracks.filter(filter).sortedWith(sort)
        if (list.isNotEmpty()) onShowGroup(TrackGroup(title, subtitle.replace("#", "${list.size}"), list))
    }

    Box {
        IconButton(onClick = { open = true }, enabled = track != null) { Icon(Icons.Rounded.MoreVert, "Options du titre") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val t = track ?: return@DropdownMenu
            DropdownMenuItem(text = { Text("Ajouter à une liste de lecture") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                onClick = { open = false; addRequest = AddRequest(PlaylistKind.AUDIO, listOf(t.id)) })
            DropdownMenuItem(text = { Text("Infos / Tags") }, leadingIcon = { Icon(Icons.Rounded.Info, null) },
                onClick = { open = false; showInfo = true })
            DropdownMenuItem(text = { Text("Paroles") }, leadingIcon = { Icon(Icons.Rounded.MusicNote, null) },
                onClick = { open = false; showLyrics = true })
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Titres de l'artiste") }, leadingIcon = { Icon(Icons.Rounded.Person, null) },
                onClick = {
                    open = false
                    group(t.artist, "Artiste  ·  # titres", { it.artist == t.artist },
                        compareBy({ it.album.lowercase() }, { it.trackNumber }))
                })
            DropdownMenuItem(text = { Text("Titres de l'album") }, leadingIcon = { Icon(Icons.Rounded.Album, null) },
                onClick = {
                    open = false
                    group(t.album, "${t.artist}  ·  # titres", { it.albumId == t.albumId }, compareBy({ it.trackNumber }, { it.title.lowercase() }))
                })
            DropdownMenuItem(text = { Text("Titres du dossier") }, leadingIcon = { Icon(Icons.Rounded.Folder, null) },
                onClick = {
                    open = false
                    val dir = t.path.substringBeforeLast('/', "")
                    group(t.folder, "Dossier  ·  # titres",
                        { if (dir.isNotEmpty()) it.path.substringBeforeLast('/', "") == dir else it.folder == t.folder },
                        compareBy { it.title.lowercase() })
                })
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Supprimer le fichier") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                onClick = {
                    open = false
                    if (Build.VERSION.SDK_INT >= 30) delete(t) else confirmDelete = true
                })
        }
    }

    addRequest?.let { AddToPlaylistDialog(it) { addRequest = null } }
    if (showInfo && track != null) TrackInfoDialog(track, player) { showInfo = false }
    if (showLyrics && track != null) LyricsDialog(track, player) { showLyrics = false }
    if (confirmDelete && track != null) {
        ConfirmDialog("Supprimer définitivement « ${track.title} » du téléphone ?", onDismiss = { confirmDelete = false }) {
            delete(track)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Infos / tags
// ---------------------------------------------------------------------------------------------

private fun sizeOf(context: Context, t: Track): String = runCatching {
    context.contentResolver.query(t.uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val b = c.getLong(0)
            if (b > 1_000_000) "%.1f Mo".format(b / 1_000_000.0).replace('.', ',') else "${b / 1000} Ko"
        } else null
    }
}.getOrNull() ?: "?"

@Composable
fun TrackInfoDialog(t: Track, player: PlayerConnection, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val status by LoudnessStore.status.collectAsStateWithLifecycle()
    val entry = LoudnessStore.get(t.uri.toString())
    val rows = buildList {
        add("Titre" to t.title)
        add("Artiste" to t.artist)
        add("Album" to t.album)
        if (t.trackNumber > 0) add("Piste" to t.trackNumber.toString())
        add("Durée" to formatTime(t.durationMs))
        if (player.currentMediaId == t.id.toString() && player.formatInfo.isNotEmpty()) add("Format" to player.formatInfo)
        add("Taille" to sizeOf(context, t))
        add("Dossier" to t.folder)
        if (t.path.isNotEmpty()) add("Fichier" to t.path)
        entry?.takeIf { !it.lufs.isNaN() }?.let {
            add("Sonie" to "%.1f LUFS".format(it.lufs).replace('.', ','))
            if (!it.peakDb.isNaN()) add("Crête" to "%.1f dBTP".format(it.peakDb).replace('.', ','))
        }
        status?.takeIf { it.key == t.uri.toString() }?.let { add("Normalisation" to describeNormalization(it)) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Infos / Tags") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                rows.forEach { (k, v) ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text(k, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))
                        Text(v, modifier = Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("FERMER") } },
    )
}

// ---------------------------------------------------------------------------------------------
// Paroles
// ---------------------------------------------------------------------------------------------

@Composable
fun LyricsDialog(t: Track, player: PlayerConnection, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<Lyrics.Result?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }
    var position by remember { mutableLongStateOf(0L) }

    LaunchedEffect(t.uri, reload) {
        loading = true
        result = Lyrics.load(context, t)
        loading = false
    }
    LaunchedEffect(Unit) {
        while (true) { position = player.position(); delay(200) }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val ok = Lyrics.import(context, t, uri)
            Toast.makeText(context, if (ok) "Paroles importées" else "Fichier illisible", Toast.LENGTH_SHORT).show()
            reload++
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Fermer") }
                    Column(Modifier.weight(1f)) {
                        Text("PAROLES", style = SectionTitle, color = MaterialTheme.colorScheme.secondary)
                        Text("${t.title}  ·  ${t.artist}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(onClick = { importer.launch(arrayOf("*/*")) }) { Text("IMPORTER .LRC") }
                }
                AccentLine()
                val r = result
                when {
                    loading -> Box(Modifier.fillMaxSize()) { CircularProgressIndicator(Modifier.align(Alignment.Center)) }
                    r == null || r.lines.isEmpty() -> Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text("Aucune parole trouvée pour ce titre.", textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Les paroles sont lues dans le fichier (tags) ou dans un fichier .lrc du même nom. " +
                                "Tu peux aussi importer un fichier .lrc ou .txt.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { importer.launch(arrayOf("*/*")) }) { Text("IMPORTER UN FICHIER") }
                    }
                    r.synced -> SyncedLyrics(r, position) { ms -> player.seekTo(ms) }
                    else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        r.lines.forEach { Text(it.text, fontSize = 18.sp, lineHeight = 28.sp) }
                    }
                }
                if (r != null && Lyrics.hasImported(context, t)) {
                    OutlinedButton(onClick = { Lyrics.removeImported(context, t); reload++ },
                        modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("SUPPRIMER LES PAROLES IMPORTÉES") }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyrics(r: Lyrics.Result, position: Long, onSeek: (Long) -> Unit) {
    val current = r.lines.indexOfLast { (it.timeMs ?: 0L) <= position + 250 }
    val listState = rememberLazyListState()
    LaunchedEffect(current) { if (current >= 0) listState.animateScrollToItem(max(0, current - 3)) }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 24.dp)) {
        itemsIndexed(r.lines) { i, line ->
            val isCurrent = i == current
            Text(
                line.text.ifEmpty { "♪" },
                fontSize = if (isCurrent) 24.sp else 19.sp,
                lineHeight = 32.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isCurrent -> MaterialTheme.colorScheme.primary
                    i < current -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.fillMaxWidth().clickable { line.timeMs?.let(onSeek) }.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
}
