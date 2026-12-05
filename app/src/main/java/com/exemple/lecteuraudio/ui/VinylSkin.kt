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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import com.exemple.lecteuraudio.data.PlaylistKind
import com.exemple.lecteuraudio.data.PlaylistRepository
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
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.sharp.Pause
import androidx.compose.material.icons.sharp.PlayArrow
import androidx.compose.material.icons.sharp.SkipNext
import androidx.compose.material.icons.sharp.SkipPrevious
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.exemple.lecteuraudio.data.PlayStats
import com.exemple.lecteuraudio.data.Track
import kotlinx.coroutines.delay
import androidx.compose.runtime.withFrameNanos

/** Palette « bleu nuit premium » (nuit) et sa variante de jour : mêmes rôles, mêmes dispositions. */
private class NP(val night: Boolean) {
    val bg = if (night) Color(0xFF030711) else Color(0xFFE6F0FA)
    val text = if (night) Color(0xFFF2F5FA) else Color(0xFF0B1B33)
    val soft = if (night) Color(0xFFB5BECC) else Color(0xFF3F5270)
    val line = if (night) Color(0xFF1A4F9A) else Color(0xFF7FA6D6)
    val glow = if (night) Color(0xFF2F86FF) else Color(0xFF1F6FC4)
    val accent = if (night) Color(0xFF398EE0) else Color(0xFF1F6FC4)
    val light = if (night) Color(0xFF75B8EE) else Color(0xFF1F6FC4)
    val panelTop = if (night) Color(0xFF0E244E) else Color(0xFFFFFFFF)
    val panelBottom = if (night) Color(0xFF040C1E) else Color(0xFFE3EEFA)
    val selA = if (night) Color(0xFF1D5CC0) else Color(0xFF2F7BE0)
    val selB = if (night) Color(0xFF123A85) else Color(0xFF1D5CC0)
    val pill1 = if (night) Color(0xFF10306C) else Color(0xFFD8E8FB)
    val pill2 = if (night) Color(0xFF061738) else Color(0xFFB8D3F2)
    val tile1 = Color(0xFF1F5FC4)
    val tile2 = Color(0xFF0A2A66)
}

private fun Modifier.npPanel(p: NP, radius: androidx.compose.ui.unit.Dp = 22.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(p.panelTop, p.panelBottom)))
        .border(1.dp, Brush.verticalGradient(listOf(p.glow.copy(alpha = 0.9f), p.line)), shape)
}

/**
 * Écran de lecture paysage « bleu nuit » : file d'attente à gauche, pochette et spectre au centre,
 * titre, options, progression, commandes, Paroles / Vidéo à droite, bandeau heure · vitesse · À venir en bas.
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
    var showLyrics by remember { mutableStateOf(false) }
    LaunchedEffect(player.controller) { while (true) { position = player.position(); delay(250) } }
    val duration = player.durationMs.coerceAtLeast(1L).toFloat()
    val stats by PlayStats.state.collectAsStateWithLifecycle()
    val favorite = player.currentMediaId?.let { it in stats.favorites } == true
    val shown = dragging ?: position.toFloat()
    val skinState by SkinSettings.state.collectAsStateWithLifecycle()
    val night = when (skinState.mode) {
        SkinSettings.Mode.JOUR -> false
        SkinSettings.Mode.NUIT -> true
        SkinSettings.Mode.AUTO -> SkinSettings.isNightHour()
    }
    val p = NP(night)

    CompositionLocalProvider(LocalContentColor provides p.text) {
        BoxWithConstraints(Modifier.fillMaxSize().background(p.bg)) {
          // Écran de voiture : la hauteur utile en dp est plus faible que prévu (barre système, densité élevée).
          // On réduit alors toute la mise en page proportionnellement au lieu d'écraser les boutons.
          val fit = (maxHeight.value / 480f).coerceIn(0.55f, 1f)
          val dn = LocalDensity.current
          CompositionLocalProvider(LocalDensity provides Density(dn.density * fit, dn.fontScale)) {
          Box(Modifier.fillMaxSize()) {
            // courbes lumineuses du bandeau supérieur
            Canvas(Modifier.fillMaxWidth().height(46.dp)) {
                val w = size.width; val h = size.height
                val brush = Brush.horizontalGradient(listOf(Color.Transparent, p.glow, p.light, p.glow, Color.Transparent))
                val path = Path().apply {
                    moveTo(w * 0.04f, h * 0.35f)
                    cubicTo(w * 0.22f, h * 0.2f, w * 0.34f, h * 0.7f, w * 0.44f, h * 0.95f)
                    lineTo(w * 0.56f, h * 0.95f)
                    cubicTo(w * 0.66f, h * 0.7f, w * 0.78f, h * 0.2f, w * 0.96f, h * 0.35f)
                }
                drawPath(path, brush, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round), alpha = 0.25f)
                drawPath(path, brush, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
            }
            Box(Modifier.align(Alignment.TopCenter).padding(top = 2.dp).size(34.dp).border(2.dp, p.text, CircleShape), contentAlignment = Alignment.Center) {
                Text("MÉDIA", color = p.text, fontSize = 7.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 46.dp, bottom = 8.dp)) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    // ───────── File d'attente ─────────
                    NpQueue(player, p, onBack, Modifier.weight(0.33f).fillMaxHeight())
                    Spacer(Modifier.width(10.dp))
                    // ───────── Pochette et spectre ─────────
                    Column(Modifier.weight(0.23f).fillMaxHeight()) {
                        Box(
                            Modifier.fillMaxWidth().weight(if (showSpectrum) 0.52f else 1f)
                                .border(1.5.dp, p.glow, RoundedCornerShape(26.dp)).padding(4.dp)
                                .border(0.5.dp, p.line, RoundedCornerShape(22.dp)).padding(2.dp).clip(RoundedCornerShape(20.dp)),
                        ) { spectrumArtwork(Modifier.fillMaxSize()) }
                        if (showSpectrum) {
                            Spacer(Modifier.height(8.dp))
                            Column(Modifier.fillMaxWidth().weight(0.48f)) {
                                Box(Modifier.fillMaxWidth().weight(1f)) {
                                    SpectrumVisualizer(
                                        isPlaying = player.isPlaying, modifier = Modifier.fillMaxSize(), bars = 24,
                                        colors = listOf(Color(0xFF7CC4FF), Color(0xFF1F86FF), Color(0xFF0A3F9F)),
                                    )
                                }
                                Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    listOf("60", "150", "400", "1k", "2,5k", "6k", "16k").forEach {
                                        Text(it, color = p.soft, fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    // ───────── Titre, options, progression, commandes ─────────
                    Box(Modifier.weight(0.44f).fillMaxHeight().npPanel(p, 24.dp)) {
                        Column(
                            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    (player.metadata.title?.toString() ?: "Aucune piste").uppercase(), color = p.text,
                                    fontSize = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                )
                                Text(
                                    (player.metadata.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Inconnu").uppercase(), color = p.text,
                                    fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            // six commandes secondaires, sans encadré
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                                VIcon(Icons.Outlined.Equalizer, "Égaliseur", onOpenEqualizer, tint = p.text, iconSize = 32.dp)
                                Box(
                                    Modifier.size(48.dp).clip(CircleShape)
                                        .background(if (showSpectrum) Brush.radialGradient(listOf(p.selB, p.selA.copy(alpha = 0.3f))) else Brush.radialGradient(listOf(Color.Transparent, Color.Transparent)))
                                        .clickable(onClick = onToggleSpectrum),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Outlined.GraphicEq, "Visualiseur", Modifier.size(32.dp), tint = if (showSpectrum) p.light else p.text) }
                                VIcon(Icons.Outlined.Speed, "Tempo et son", onOpenEqualizer, tint = p.text, iconSize = 32.dp)
                                VIcon(
                                    if (favorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder, "Favori",
                                    { PlayStats.toggleFavorite(player.currentMediaId) }, tint = if (favorite) p.light else p.text, iconSize = 32.dp,
                                )
                                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { coverMenu() }
                                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                    TrackMenu(player, track, allTracks, onShowGroup, onLibraryChanged)
                                }
                            }
                            Column(Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth()) {
                                    Text(formatTime(shown.toLong()), color = p.text, fontSize = 15.sp)
                                    Spacer(Modifier.weight(1f))
                                    Text(formatTime(player.durationMs), color = p.text, fontSize = 15.sp)
                                }
                                VinylSeekBar(
                                    (shown / duration).coerceIn(0f, 1f), p,
                                    onSeeking = { f -> dragging = f * duration },
                                    onSeekDone = { dragging?.let { player.seekTo(it.toLong()) }; dragging = null },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                VIcon(Icons.Outlined.Shuffle, "Aléatoire", player::toggleShuffle, tint = if (player.shuffle) p.light else p.text, size = 52.dp, iconSize = 36.dp)
                                VIcon(Icons.Sharp.SkipPrevious, "Précédent", player::previous, tint = p.text, size = 56.dp, iconSize = 44.dp)
                                Box(
                                    Modifier.size(84.dp)
                                        .drawBehind { drawCircle(Brush.radialGradient(listOf(p.glow.copy(alpha = 0.30f), Color.Transparent)), radius = size.minDimension * 0.75f) }
                                        .clip(CircleShape)
                                        
                                        .background(Brush.radialGradient(listOf(p.selB, if (p.night) p.bg else p.selA)))
                                        .border(2.dp, p.glow, CircleShape)
                                        .clickable(onClick = player::togglePlay),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(if (player.isPlaying) Icons.Sharp.Pause else Icons.Sharp.PlayArrow, "Lecture / Pause", Modifier.size(48.dp), tint = Color.White)
                                }
                                VIcon(Icons.Sharp.SkipNext, "Suivant", player::next, tint = p.text, size = 56.dp, iconSize = 44.dp)
                                VIcon(
                                    if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat, "Répéter", player::cycleRepeat,
                                    tint = if (player.repeatMode != Player.REPEAT_MODE_OFF) p.light else p.text, size = 52.dp, iconSize = 36.dp,
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                NpPill(Icons.Rounded.Lyrics, "PAROLES", p, track != null, Modifier.weight(1f)) { showLyrics = true }
                                NpPill(Icons.Rounded.PlayCircle, "VIDÉO", p, true, Modifier.weight(1f)) { HomeNav.pending = Section.VIDEOS; onBack() }
                            }
                        }
                    }
                }
                // ───────── Bandeau d'informations en bas ─────────
                val speed by rememberSpeedKmh()
                val clock by produceState("", Unit) {
                    val tf = java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE)
                    val df = java.text.SimpleDateFormat("EEE dd MMM yyyy", java.util.Locale.FRANCE)
                    while (true) { val n = java.util.Date(); value = tf.format(n) + "|" + df.format(n); delay(1000) }
                }
                val next = player.queue.getOrNull(player.currentIndex + 1)
                    ?: if (player.repeatMode == Player.REPEAT_MODE_ALL) player.queue.firstOrNull() else null
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp).npPanel(p, 18.dp).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(0.33f), verticalAlignment = Alignment.Bottom) {
                        Text(clock.substringBefore('|'), color = p.text, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.width(10.dp))
                        Text(clock.substringAfter('|', ""), color = p.soft, fontSize = 12.sp, modifier = Modifier.padding(bottom = 5.dp), maxLines = 1)
                    }
                    Box(Modifier.width(1.dp).height(30.dp).background(p.line))
                    Row(Modifier.weight(0.23f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                        val v = speed
                        val col = when { v == null -> p.text; v > 100 -> Color(0xFFFF4D4D); v > 60 -> Color(0xFFFF9F43); else -> p.accent }
                        Text(v?.toString() ?: "—", color = col, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text("km/h", color = p.text, fontSize = 18.sp, modifier = Modifier.padding(bottom = 3.dp))
                    }
                    Box(Modifier.width(1.dp).height(30.dp).background(p.line))
                    Row(Modifier.weight(0.44f).padding(start = 14.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        Text("À VENIR :", color = p.text, fontSize = 15.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(next?.title ?: "-", color = p.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (next != null) {
                            Spacer(Modifier.width(10.dp))
                            Artwork(next.uri, Modifier.size(40.dp), corner = 9.dp)
                        }
                    }
                }
            }
          }
          }
        }
    }
    if (showLyrics && track != null) LyricsDialog(track, player) { showLyrics = false }
}

/** File d'attente : en-tête avec compteur, vignettes, menu par titre, titre en cours en dégradé lumineux. */
@Composable
private fun NpQueue(player: PlayerConnection, p: NP, onFold: () -> Unit, modifier: Modifier) {
    var saving by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(player.currentIndex) {
        if (player.currentIndex in player.queue.indices) listState.animateScrollToItem((player.currentIndex - 1).coerceAtLeast(0))
    }
    Column(modifier.npPanel(p, 24.dp).padding(horizontal = 8.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onFold), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Replier", Modifier.size(32.dp), tint = p.text)
            }
            Text("File d'attente", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.width(8.dp))
            Text(
                if (player.queue.isEmpty()) "(0)" else "(${player.currentIndex + 1} / ${player.queue.size})",
                color = p.text, fontSize = 19.sp, maxLines = 1, modifier = Modifier.weight(1f),
            )
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(enabled = player.queue.isNotEmpty()) { saving = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Enregistrer la file comme liste", Modifier.size(26.dp), tint = p.light)
            }
        }
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().weight(1f)) {
            itemsIndexed(player.queue) { index, entry ->
                val current = index == player.currentIndex
                var menu by remember { mutableStateOf(false) }
                val shape = RoundedCornerShape(16.dp)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                                .clip(shape)
                        .then(if (current) Modifier.background(Brush.horizontalGradient(listOf(p.selA, p.selB, p.selA))).border(1.dp, p.light, shape) else Modifier)
                        .clickable { player.jumpTo(index) }
                        .padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(58.dp).clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(p.tile1, p.tile2))).border(0.8.dp, p.glow, RoundedCornerShape(12.dp)),
                    ) { Artwork(entry.uri, Modifier.fillMaxSize(), sizePx = 160, corner = 12.dp) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 17.sp,
                            color = if (current) Color.White else p.text, fontWeight = FontWeight.SemiBold)
                        Text(entry.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp,
                            color = if (current) Color.White else p.soft)
                    }
                    Box {
                        Box(Modifier.size(48.dp).clip(CircleShape).clickable { menu = true }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.MoreVert, "Options", Modifier.size(26.dp), tint = if (current) Color.White else p.text)
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Monter") }, leadingIcon = { Icon(Icons.Rounded.KeyboardArrowUp, null) },
                                enabled = index > 0, onClick = { menu = false; player.moveInQueue(index, index - 1) })
                            DropdownMenuItem(text = { Text("Descendre") }, leadingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null) },
                                enabled = index < player.queue.lastIndex, onClick = { menu = false; player.moveInQueue(index, index + 1) })
                            DropdownMenuItem(text = { Text("Retirer de la file") }, leadingIcon = { Icon(Icons.Rounded.Close, null) },
                                onClick = { menu = false; player.removeFromQueue(index) })
                        }
                    }
                }
            }
        }
    }
    if (saving) {
        NameDialog("Enregistrer la file comme liste", "", onDismiss = { saving = false }) { name ->
            PlaylistRepository.create(name, PlaylistKind.AUDIO, player.queue.mapNotNull { it.mediaId.toLongOrNull() })
            saving = false
        }
    }
}

@Composable
private fun NpPill(icon: ImageVector, label: String, p: NP, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.height(52.dp)
                        .clip(shape)
            .background(Brush.verticalGradient(listOf(p.pill1, p.pill2)))
            .border(1.dp, p.glow, shape)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(26.dp), tint = if (enabled) p.text else p.soft)
        Spacer(Modifier.width(10.dp))
        Text(label, color = if (enabled) p.text else p.soft, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun VIcon(
    icon: ImageVector, description: String, onClick: () -> Unit,
    tint: Color, size: androidx.compose.ui.unit.Dp = 48.dp, iconSize: androidx.compose.ui.unit.Dp = 22.dp,
) {
    Box(Modifier.size(size).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(iconSize), tint = tint)
    }
}

/** Barre de progression fine en dégradé bleu, curseur lumineux, large zone tactile. */
@Composable
private fun VinylSeekBar(fraction: Float, p: NP, onSeeking: (Float) -> Unit, onSeekDone: () -> Unit, modifier: Modifier) {
    var active by remember { mutableStateOf(false) }
    val seeking by rememberUpdatedState(onSeeking)
    val done by rememberUpdatedState(onSeekDone)
    Canvas(
        modifier.height(40.dp)
            .pointerInput(Unit) { detectTapGestures(onTap = { o -> seeking((o.x / size.width).coerceIn(0f, 1f)); done() }) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> active = true; seeking((o.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = { active = false; done() },
                    onDragCancel = { active = false; done() },
                ) { c, _ -> c.consume(); seeking((c.position.x / size.width).coerceIn(0f, 1f)) }
            }
    ) {
        val r = (if (active) 12.dp else 9.dp).toPx()
        val y = size.height / 2
        val x = r + (size.width - 2 * r) * fraction
        drawLine(p.line.copy(alpha = 0.6f), Offset(r, y), Offset(size.width - r, y), 3.dp.toPx(), StrokeCap.Round)
        drawLine(Brush.horizontalGradient(listOf(Color(0xFF1E5AD0), p.light), startX = r, endX = x.coerceAtLeast(r + 1f)), Offset(r, y), Offset(x, y), 3.dp.toPx(), StrokeCap.Round)
        drawCircle(p.glow.copy(alpha = 0.35f), r * 1.7f, Offset(x, y))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF8FCBFF), p.glow), center = Offset(x - r * 0.3f, y - r * 0.3f), radius = r * 1.4f), r, Offset(x, y))
    }
}
