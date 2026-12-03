package com.exemple.lecteuraudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.exemple.lecteuraudio.data.PlayStats
import com.exemple.lecteuraudio.data.Track
import kotlinx.coroutines.delay
import androidx.compose.runtime.withFrameNanos

/** Couleurs du skin « Disque vinyle » (noir, blanc, point bleu) d'après la photo de l'autoradio. */
private val VBg1 = Color(0xFF17181B)
private val VBg2 = Color(0xFF050506)
private val VText = Color(0xFFF2F2F4)
private val VSoft = Color(0xFF9B9BA3)
private val VLine = Color(0xFF55565C)
private val VAccent = Color(0xFF2F8CFF)

/**
 * Skin « Disque vinyle » (paysage) : platine à gauche (la pochette est l'étiquette du disque, bras de lecture),
 * infos, options, progression, commandes, Paroles et File d'attente à droite ; la file d'attente de l'application reste à gauche.
 * Les options sont celles de l'application : égaliseur, visualiseur, tempo, favori, pochette, menu du titre.
 */
@Composable
fun VinylNowPlaying(
    player: PlayerConnection,
    track: Track?,
    allTracks: List<Track>,
    onShowGroup: (TrackGroup) -> Unit,
    onLibraryChanged: () -> Unit,
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit,
    showSpectrum: Boolean,
    onToggleSpectrum: () -> Unit,
    coverMenu: @Composable () -> Unit,
    spectrumArtwork: @Composable (Modifier) -> Unit,
) {
    var position by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(player.controller) { while (true) { position = player.position(); delay(250) } }
    // Le disque tourne pendant la lecture (≈ 33 tours/min)
    LaunchedEffect(player.isPlaying) {
        if (!player.isPlaying) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { t ->
                if (last != 0L) angle = (angle + (t - last) / 1_000_000_000f * 120f) % 360f
                last = t
            }
        }
    }
    val duration = player.durationMs.coerceAtLeast(1L).toFloat()
    val stats by PlayStats.state.collectAsStateWithLifecycle()
    val favorite = player.currentMediaId?.let { it in stats.favorites } == true
    val shown = dragging ?: position.toFloat()

    CompositionLocalProvider(LocalContentColor provides VText) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(VBg1, VBg2)))) {
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                // ───────── Options de gauche de l'application : file d'attente ─────────
                Column(Modifier.weight(0.30f).fillMaxHeight().glass(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))) {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "Fermer", Modifier.size(30.dp), tint = VText)
                    }
                    QueuePanel(player, Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(12.dp))
                // ───────── Platine ─────────
                Box(Modifier.weight(0.32f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true)) {
                        if (showSpectrum) {
                            spectrumArtwork(Modifier.fillMaxSize().padding(12.dp))
                        } else {
                            Turntable(player, angle, Modifier.fillMaxSize())
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                // ───────── Infos et commandes ─────────
                Column(Modifier.weight(0.38f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            player.metadata.title?.toString() ?: "Aucune piste", color = VText,
                            fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        )
                        Text(
                            player.metadata.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Inconnu", color = VSoft,
                            fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // Options
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        VIcon(Icons.Rounded.Equalizer, "Égaliseur", onOpenEqualizer)
                        VIcon(Icons.Rounded.GraphicEq, "Visualiseur", onToggleSpectrum, tint = if (showSpectrum) VAccent else VText)
                        VIcon(Icons.Rounded.Speed, "Tempo et son", onOpenEqualizer)
                        VIcon(
                            if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favori",
                            { PlayStats.toggleFavorite(player.currentMediaId) }, tint = if (favorite) VAccent else VText,
                        )
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { coverMenu() }
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            TrackMenu(player, track, allTracks, onShowGroup, onLibraryChanged)
                        }
                    }
                    // Progression
                    Column(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth()) {
                            Text(formatTime(shown.toLong()), color = VText, fontSize = 15.sp)
                            Spacer(Modifier.weight(1f))
                            Text(formatTime(player.durationMs), color = VText, fontSize = 15.sp)
                        }
                        VinylSeekBar(
                            (shown / duration).coerceIn(0f, 1f),
                            onSeeking = { f -> dragging = f * duration },
                            onSeekDone = { dragging?.let { player.seekTo(it.toLong()) }; dragging = null },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    // Commandes
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        VIcon(Icons.Rounded.Shuffle, "Aléatoire", player::toggleShuffle, tint = if (player.shuffle) VAccent else VSoft)
                        VIcon(Icons.Rounded.SkipPrevious, "Précédent", player::previous, size = 56.dp, iconSize = 34.dp)
                        Box(
                            Modifier.size(76.dp).clip(CircleShape).border(2.5.dp, VText, CircleShape).clickable(onClick = player::togglePlay),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Lecture / Pause", Modifier.size(44.dp), tint = VText)
                        }
                        VIcon(Icons.Rounded.SkipNext, "Suivant", player::next, size = 56.dp, iconSize = 34.dp)
                        VIcon(
                            if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Répéter", player::cycleRepeat,
                            tint = if (player.repeatMode != Player.REPEAT_MODE_OFF) VAccent else VSoft,
                        )
                    }
                    // Paroles · File d'attente
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        VTextButton(Icons.Rounded.Lyrics, "PAROLES", enabled = track != null) { showLyrics = true }
                        VTextButton(Icons.AutoMirrored.Rounded.QueueMusic, "FILE D'ATTENTE") { showQueue = true }
                    }
                }
            }
        }
    }
    if (showQueue) QueueSheet(player) { showQueue = false }
    if (showLyrics && track != null) LyricsDialog(track, player) { showLyrics = false }
}

@Composable
private fun VIcon(
    icon: ImageVector, description: String, onClick: () -> Unit,
    tint: Color = VText, size: androidx.compose.ui.unit.Dp = 48.dp, iconSize: androidx.compose.ui.unit.Dp = 26.dp,
) {
    Box(Modifier.size(size).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(iconSize), tint = tint)
    }
}

@Composable
private fun VTextButton(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = if (enabled) VText else VSoft)
        Spacer(Modifier.width(8.dp))
        Text(label, color = if (enabled) VText else VSoft, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Fine ligne de progression avec petit curseur bleu (comme sur la photo). */
@Composable
private fun VinylSeekBar(fraction: Float, onSeeking: (Float) -> Unit, onSeekDone: () -> Unit, modifier: Modifier) {
    var active by remember { mutableStateOf(false) }
    val seeking by rememberUpdatedState(onSeeking)
    val done by rememberUpdatedState(onSeekDone)
    Canvas(
        modifier.height(36.dp)
            .pointerInput(Unit) { detectTapGestures(onTap = { o -> seeking((o.x / size.width).coerceIn(0f, 1f)); done() }) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> active = true; seeking((o.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = { active = false; done() },
                    onDragCancel = { active = false; done() },
                ) { c, _ -> c.consume(); seeking((c.position.x / size.width).coerceIn(0f, 1f)) }
            }
    ) {
        val r = (if (active) 10.dp else 7.dp).toPx()
        val y = size.height / 2
        val x = r + (size.width - 2 * r) * fraction
        drawLine(VLine, Offset(r, y), Offset(size.width - r, y), 2.dp.toPx(), StrokeCap.Round)
        drawLine(VAccent, Offset(r, y), Offset(x, y), 2.dp.toPx(), StrokeCap.Round)
        drawCircle(VAccent, r, Offset(x, y))
    }
}

/** Platine : disque noir à sillons, pochette en étiquette (tourne), bras de lecture. */
@Composable
private fun Turntable(player: PlayerConnection, angle: Float, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val s = maxWidth
        val disc = s * 0.82f
        // Disque
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width * 0.5f, size.height * 0.58f)
            val r = size.width * 0.41f
            drawCircle(Color(0xFF2A2B2F), r, c, style = Stroke(3.dp.toPx()))
            drawCircle(Color(0xFF121214), r - 3.dp.toPx(), c)
            var rr = r * 0.97f
            while (rr > r * 0.66f) {
                drawCircle(Color.White.copy(alpha = 0.05f), rr, c, style = Stroke(1.dp.toPx()))
                rr -= r * 0.045f
            }
        }
        // Étiquette = pochette (tourne)
        Box(
            Modifier.align(Alignment.TopStart)
                .padding(start = (s - disc * 0.60f) / 2, top = s * 0.58f - disc * 0.30f)
                .size(disc * 0.60f)
                .graphicsLayer { rotationZ = angle }
                .clip(CircleShape),
        ) {
            Artwork(player.currentUri, Modifier.fillMaxSize(), sizePx = 600, corner = 0.dp)
        }
        // Trou central
        Box(Modifier.align(Alignment.TopStart).padding(start = s / 2 - 5.dp, top = s * 0.58f - 5.dp).size(10.dp).clip(CircleShape).background(VBg2))
        // Bras de lecture
        Canvas(Modifier.fillMaxSize()) {
            val pivot = Offset(size.width * 0.52f, size.height * 0.07f)
            val head = Offset(size.width * 0.80f, size.height * 0.40f)
            val bend = Offset(size.width * 0.52f + size.width * 0.12f, size.height * 0.07f + size.height * 0.22f)
            drawLine(VText, pivot, bend, 3.dp.toPx(), StrokeCap.Round)
            drawLine(VText, bend, head, 3.dp.toPx(), StrokeCap.Round)
            drawCircle(VBg2, 11.dp.toPx(), pivot)
            drawCircle(VText, 11.dp.toPx(), pivot, style = Stroke(3.dp.toPx()))
            drawCircle(VText, 6.dp.toPx(), head)
        }
    }
}
