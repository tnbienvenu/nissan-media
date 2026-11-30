package com.exemple.lecteuraudio.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.exemple.lecteuraudio.normalization.LoudnessStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.exemple.lecteuraudio.data.CoverStore
import com.exemple.lecteuraudio.data.Track
import com.exemple.lecteuraudio.data.PlayStats
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun NowPlayingScreen(
    player: PlayerConnection,
    currentTrack: Track?,
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit,
    allTracks: List<Track> = emptyList(),
    onShowGroup: (TrackGroup) -> Unit = {},
    onLibraryChanged: () -> Unit = {},
) {
    var showQueue by remember { mutableStateOf(false) }
    // Pochette en grand par défaut ; le visualiseur s'active avec son bouton
    var showSpectrum by rememberSaveable { mutableStateOf(false) }
    val tint = rememberArtworkTint(player.currentUri)

    BoxWithConstraints(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(tint.copy(alpha = 0.75f), tint.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.25f)))
        )
    ) {
        val landscape = maxWidth > maxHeight
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.KeyboardArrowDown, "Fermer", Modifier.size(30.dp)) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Lecture en cours", style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f))
                    Text(
                        if (player.queue.isEmpty()) "Nissan Média" else "Titre ${player.currentIndex + 1} sur ${player.queue.size}",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    )
                }
                IconButton(onClick = { showSpectrum = !showSpectrum }) {
                    Icon(Icons.Rounded.GraphicEq, "Visualiseur",
                        tint = if (showSpectrum) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.8f))
                }
                IconButton(onClick = onOpenEqualizer) { Icon(Icons.Rounded.Equalizer, "Égaliseur") }
                CoverMenu(currentTrack)
                TrackMenu(player, currentTrack, allTracks, onShowGroup, onLibraryChanged)
            }

            if (landscape) {
                // Écran de voiture / paysage : file d'attente à gauche, lecteur à droite
                Row(Modifier.fillMaxSize().padding(top = 4.dp)) {
                    QueuePanel(player, Modifier.weight(1f).fillMaxHeight().glass(RoundedCornerShape(24.dp)).padding(top = 8.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BigArtwork(player, showSpectrum, Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true))
                        Spacer(Modifier.height(8.dp))
                        Controls(player, Modifier.fillMaxWidth(), compact = true, onQueue = null)
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(12.dp))
                    BigArtwork(player, showSpectrum,
                        Modifier.weight(1f, fill = false).fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true))
                    Spacer(Modifier.height(20.dp))
                    Controls(player, Modifier.fillMaxWidth(), compact = false, onQueue = { showQueue = true })
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
    if (showQueue) QueueSheet(player) { showQueue = false }
}

/** Couleur dominante de la pochette, assombrie, pour teinter le fond (comme Muzio / Samsung Music). */
@Composable
private fun rememberArtworkTint(uri: android.net.Uri?): Color {
    val context = LocalContext.current
    val coverVersion by CoverStore.version.collectAsStateWithLifecycle()
    val target by produceState(Palette.BleuSombre, uri, coverVersion) {
        val bmp = loadArtwork(context, uri, 160)
        value = if (bmp == null) Palette.BleuSombre else withContext(Dispatchers.Default) {
            val p = androidx.palette.graphics.Palette.from(bmp.asAndroidBitmap()).maximumColorCount(16).generate()
            val argb = p.getDarkVibrantColor(p.getDominantColor(Palette.BleuSombre.toArgb()))
            // Assombrie pour garder le texte blanc lisible
            lerp(Color(argb), Color.Black, 0.35f)
        }
    }
    return animateColorAsState(target, tween(700), label = "teinte").value
}

/** Bouton « Pochette » : choisir une image dans la galerie pour ce titre, son album ou son dossier. */
@Composable
private fun CoverMenu(track: Track?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<Pair<CoverStore.Scope, String>?>(null) }
    val version by CoverStore.version.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val t = target
        if (uri != null && t != null) scope.launch {
            val ok = CoverStore.save(context, uri, t.first, t.second)
            Toast.makeText(context, if (ok) "Pochette enregistrée" else "Image illisible", Toast.LENGTH_SHORT).show()
        }
    }
    fun pick(s: CoverStore.Scope) {
        val t = track ?: return
        target = s to CoverStore.keyFor(s, t)
        open = false
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    Box {
        IconButton(onClick = { open = true }, enabled = track != null) { Icon(Icons.Rounded.Image, "Pochette") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val t = track ?: return@DropdownMenu
            Text("POCHETTE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            DropdownMenuItem(text = { Text("Choisir pour ce titre") }, onClick = { pick(CoverStore.Scope.TRACK) })
            if (t.album != "Album inconnu") {
                DropdownMenuItem(text = { Text("Choisir pour l'album « ${t.album} »") }, onClick = { pick(CoverStore.Scope.ALBUM) })
            }
            DropdownMenuItem(text = { Text("Choisir pour le dossier « ${t.folder} »") }, onClick = { pick(CoverStore.Scope.FOLDER) })
            val existing = CoverStore.Scope.entries.filter { it != CoverStore.Scope.PLAYLIST && CoverStore.has(it, CoverStore.keyFor(it, t)) && version >= 0 }
            existing.forEach { s ->
                val label = when (s) {
                    CoverStore.Scope.TRACK -> "du titre"
                    CoverStore.Scope.ALBUM -> "de l'album"
                    else -> "du dossier"
                }
                DropdownMenuItem(text = { Text("Retirer la pochette $label") }, onClick = {
                    open = false
                    CoverStore.remove(s, CoverStore.keyFor(s, t))
                })
            }
        }
    }
}

@Composable
private fun BigArtwork(player: PlayerConnection, showSpectrum: Boolean, modifier: Modifier) {
    val embedded = remember(player.metadata.artworkData) {
        player.metadata.artworkData?.let { bytes ->
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }
    val shape = RoundedCornerShape(24.dp)
    val coverVersion by CoverStore.version.collectAsStateWithLifecycle()
    val custom = remember(player.currentUri, coverVersion) { player.currentUri?.let { CoverStore.customFor(it) } }
    Box(
        modifier
            .shadow(24.dp, shape)
            .clip(shape)
    ) {
        if (embedded != null && custom == null) {
            Image(embedded, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Artwork(player.currentUri, Modifier.fillMaxSize(), sizePx = 900, corner = 24.dp)
        }
        if (showSpectrum) {
            // Voile sombre en bas de la pochette + spectre animé
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.38f)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE605070A))))
            )
            SpectrumVisualizer(
                isPlaying = player.isPlaying,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.3f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun Controls(player: PlayerConnection, modifier: Modifier, compact: Boolean, onQueue: (() -> Unit)?) {
    var position by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(player.controller) {
        while (true) {
            position = player.position()
            delay(250)
        }
    }
    val duration = player.durationMs.coerceAtLeast(1L).toFloat()
    val stats by PlayStats.state.collectAsStateWithLifecycle()
    val favorite = player.currentMediaId?.let { it in stats.favorites } == true
    val dim = Color.White.copy(alpha = 0.7f)

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // Cœur · titre / artiste · file d'attente
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { PlayStats.toggleFavorite(player.currentMediaId) }, enabled = player.hasMedia) {
                Icon(
                    if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                    tint = if (favorite) Color(0xFFFF4D6D) else dim, modifier = Modifier.size(28.dp),
                )
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    player.metadata.title?.toString() ?: "Aucune piste",
                    style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
                Text(
                    listOfNotNull(player.metadata.artist, player.metadata.albumTitle).joinToString("  ·  "),
                    color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
            }
            if (onQueue != null) {
                IconButton(onClick = onQueue) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, "File d'attente", tint = dim) }
            } else Spacer(Modifier.size(48.dp))
        }
        if (!compact) {
            val norm by LoudnessStore.status.collectAsStateWithLifecycle()
            val info = listOfNotNull(
                player.formatInfo.takeIf { it.isNotEmpty() },
                norm?.takeIf { !it.isVideo }?.let { "NORM. " + describeNormalization(it) },
            ).joinToString("   ·   ")
            if (info.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(info, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.5f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(if (compact) 2.dp else 10.dp))

        Slider(
            value = (dragging ?: position.toFloat()).coerceIn(0f, duration),
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { player.seekTo(it.toLong()) }
                dragging = null
            },
            valueRange = 0f..duration,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
            ),
        )
        val shown = dragging?.toLong() ?: position
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(formatTime(shown), style = MaterialTheme.typography.labelMedium, color = dim)
            Spacer(Modifier.weight(1f))
            Text("-" + formatTime((player.durationMs - shown).coerceAtLeast(0)), style = MaterialTheme.typography.labelMedium, color = dim)
        }
        Spacer(Modifier.height(if (compact) 2.dp else 12.dp))

        // Gros boutons, utilisables en conduite : répéter · précédent · lecture · suivant · aléatoire
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = player::cycleRepeat, modifier = Modifier.size(56.dp)) {
                Icon(
                    if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    "Répéter", modifier = Modifier.size(28.dp),
                    tint = if (player.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else dim,
                )
            }
            IconButton(onClick = player::previous, modifier = Modifier.size(64.dp)) {
                Icon(Icons.Rounded.SkipPrevious, "Précédent", modifier = Modifier.size(44.dp))
            }
            FilledIconButton(
                onClick = player::togglePlay,
                modifier = Modifier.size(if (compact) 72.dp else 84.dp).glassCircle(),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = Color.Transparent, contentColor = Color.White,
                ),
            ) {
                Icon(
                    if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    "Lecture", modifier = Modifier.size(48.dp),
                )
            }
            IconButton(onClick = player::next, modifier = Modifier.size(64.dp)) {
                Icon(Icons.Rounded.SkipNext, "Suivant", modifier = Modifier.size(44.dp))
            }
            IconButton(onClick = player::toggleShuffle, modifier = Modifier.size(56.dp)) {
                Icon(
                    Icons.Rounded.Shuffle, "Aléatoire", modifier = Modifier.size(28.dp),
                    tint = if (player.shuffle) MaterialTheme.colorScheme.primary else dim,
                )
            }
        }
    }
}
