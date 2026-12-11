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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.exemple.lecteuraudio.data.PlayStats
import com.exemple.lecteuraudio.data.PlaylistKind
import com.exemple.lecteuraudio.data.Track
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * « Blue Silver Glass » : écran lecteur paysage pour l'autoradio 8 pouces.
 * Colonne de navigation à gauche, lecteur au centre, file d'attente à droite, barre d'heure en bas.
 * Les couleurs ne dépendent PAS de la pochette (seule la pochette elle-même garde ses couleurs).
 */
object HomeNavRequest {
    /** Recherche demandée depuis la barre du bas : l'accueil ouvre la recherche de la bibliothèque. */
    var openSearch: Boolean = false
}

/** Palette Blue Silver Glass (jour / nuit). */
data class BsgPalette(
    val night: Boolean,
    val bgTop: Color, val bgBottom: Color,
    val pastel: Color, val control: Color, val controlDeep: Color,
    val silverWhite: Color, val silver: Color,
    val text: Color, val textSoft: Color, val link: Color,
    val onControl: Color,
)

private val BsgDay = BsgPalette(
    night = false,
    bgTop = Color(0xFFC9DDEC), bgBottom = Color(0xFFB9D1E4),
    pastel = Color(0xFFB8D8F2), control = Color(0xFF83B5E0), controlDeep = Color(0xFF5E97CE),
    silverWhite = Color(0xFFF0F5FA), silver = Color(0xFFC8D2DF),
    text = Color(0xFF19243F), textSoft = Color(0xFF4A5566), link = Color(0xFF2D6AA5),
    onControl = Color.White,
)

private val BsgNight = BsgPalette(
    night = true,
    bgTop = Color(0xFF10253A), bgBottom = Color(0xFF0B1929),
    pastel = Color(0xFF98BFE5), control = Color(0xFF34576F), controlDeep = Color(0xFF28465D),
    silverWhite = Color(0xFF192F43), silver = Color(0xFF34576F),
    text = Color(0xFFF0F5FA), textSoft = Color(0xFFBDD2E1), link = Color(0xFF98BFE5),
    onControl = Color(0xFFF0F5FA),
)

@Composable
fun bsgPalette(): BsgPalette = if (LocalSkin.current.bsgNight) BsgNight else BsgDay

/** Fond de l'écran : dégradé bleu glacier (jour) ou bleu nuit (nuit), sans pochette. */
@Composable
fun BsgBackground(modifier: Modifier = Modifier) {
    val p = bsgPalette()
    Box(
        modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom)))
            .background(
                Brush.radialGradient(
                    listOf((if (p.night) p.control else Color.White).copy(alpha = if (p.night) 0.35f else 0.25f), Color.Transparent),
                    center = Offset(300f, 100f), radius = 1100f,
                )
            )
    )
}

/**
 * Panneau de verre : translucide, dégradé doux, reflet blanc sur le bord haut, liseré argenté,
 * ombre diffuse. Le réglage Transparence (Ultra clair ↔ Teinté) règle l'opacité.
 */
fun Modifier.bsgPanel(shape: Shape = RoundedCornerShape(28.dp), elevation: Dp = 10.dp): Modifier = composed {
    val p = bsgPalette()
    val g by GlassSettings.state.collectAsStateWithLifecycle()
    val t = if (g.enabled) g.tint else 1f
    val fillTop: Color
    val fillBottom: Color
    val borderTop: Color
    val borderBottom: Color
    if (p.night) {
        fillTop = p.control.copy(alpha = 0.30f + 0.40f * t)
        fillBottom = p.silverWhite.copy(alpha = 0.45f + 0.40f * t)
        borderTop = Color.White.copy(alpha = 0.30f)
        borderBottom = p.silver.copy(alpha = 0.40f)
    } else {
        fillTop = Color(0xFFDCE8F2).copy(alpha = 0.55f + 0.30f * t)
        fillBottom = Color(0xFFCBDAE8).copy(alpha = 0.40f + 0.35f * t)
        borderTop = Color.White.copy(alpha = 0.70f)
        borderBottom = p.silver.copy(alpha = 0.75f)
    }
    this
        .shadow(
            elevation, shape, clip = false,
            ambientColor = (if (p.night) Color.Black else p.controlDeep).copy(alpha = 0.35f),
            spotColor = (if (p.night) Color.Black else p.controlDeep).copy(alpha = 0.35f),
        )
        .clip(shape)
        .background(Brush.verticalGradient(listOf(fillTop, fillBottom)))
        .border(1.5.dp, Brush.verticalGradient(listOf(borderTop, borderBottom)), shape)
}

private fun Modifier.bsgControlFill(shape: Shape, p: BsgPalette): Modifier =
    this.clip(shape)
        .background(
            Brush.verticalGradient(
                if (p.night) listOf(Color(0xFF4F7DA3), p.control) else listOf(Color(0xFF8CBBE4), p.controlDeep)
            )
        )
        .border(1.5.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (p.night) 0.40f else 0.85f), Color.White.copy(alpha = 0.10f))), shape)

/** Bouton rond de verre (zone tactile = sa taille). */
@Composable
private fun BsgRoundButton(
    icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    primary: Boolean = false, tint: Color? = null, enabled: Boolean = true, iconFraction: Float = 0.5f,
) {
    val p = bsgPalette()
    val shape = CircleShape
    Box(
        modifier
            .aspectRatio(1f)
            .then(if (primary) Modifier.shadow(14.dp, shape, ambientColor = p.controlDeep, spotColor = p.controlDeep).bsgControlFill(shape, p) else Modifier.bsgPanel(shape, 8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                icon, description, Modifier.size(maxWidth * iconFraction),
                tint = tint ?: if (primary) p.onControl else p.text,
            )
        }
    }
}

/** Logo multimédia original (barres de son + triangle de lecture), sans le logo Nissan. */
@Composable
private fun BsgLogo(modifier: Modifier) {
    val p = bsgPalette()
    val shape = RoundedCornerShape(22.dp)
    Canvas(modifier.shadow(10.dp, shape, ambientColor = p.controlDeep, spotColor = p.controlDeep).bsgControlFill(shape, p)) {
        val w = size.width
        val h = size.height
        val c = p.onControl
        val bw = w * 0.055f
        val xs = listOf(0.16f, 0.255f, 0.35f, 0.445f)
        val hs = listOf(0.22f, 0.40f, 0.30f, 0.18f)
        xs.forEachIndexed { i, x ->
            drawRoundRect(c, Offset(w * x, h * (0.5f - hs[i] / 2)), Size(bw, h * hs[i]), CornerRadius(bw / 2, bw / 2))
        }
        val tri = Path().apply {
            moveTo(w * 0.56f, h * 0.27f); lineTo(w * 0.86f, h * 0.5f); lineTo(w * 0.56f, h * 0.73f); close()
        }
        drawPath(tri, c)
    }
}

private data class NavItem(val icon: ImageVector, val label: String, val onClick: () -> Unit, val active: Boolean = false)

@Composable
private fun BsgNavColumn(
    h: Dp, modifier: Modifier,
    onSection: (Section) -> Unit, onEqualizer: () -> Unit, onSettings: () -> Unit, onAbout: () -> Unit,
) {
    val p = bsgPalette()
    val unit = h.value
    val logo = (unit * 0.15f).coerceIn(48f, 78f).dp
    val big = (unit * 0.10f).coerceIn(52f, 76f).dp
    val small = (unit * 0.068f).coerceIn(48f, 60f).dp
    val secondary = listOf(
        NavItem(Icons.Rounded.LibraryMusic, "Bibliothèque", { onSection(Section.MUSIQUE) }),
        NavItem(Icons.AutoMirrored.Rounded.QueueMusic, "Listes de lecture", { onSection(Section.LISTES) }),
        NavItem(Icons.Rounded.Equalizer, "Égaliseur", onEqualizer),
        NavItem(Icons.Rounded.Settings, "Réglages", onSettings),
        NavItem(Icons.Rounded.Info, "À propos", onAbout),
    )
    Column(
        modifier.bsgPanel(RoundedCornerShape(28.dp)).verticalScroll(rememberScrollState()).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BsgLogo(Modifier.size(logo))
        Spacer(Modifier.height(10.dp))
        // Les deux menus principaux, plus grands
        BsgMainButton(Icons.Rounded.MusicNote, "Musique", active = true, height = big) { onSection(Section.MUSIQUE) }
        Spacer(Modifier.height(8.dp))
        BsgMainButton(Icons.Rounded.VideoLibrary, "Vidéos", active = false, height = big) { onSection(Section.VIDEOS) }
        Spacer(Modifier.height(8.dp))
        secondary.forEachIndexed { i, item ->
            Row(
                Modifier.fillMaxWidth().height(small).clip(RoundedCornerShape(14.dp)).clickable(onClick = item.onClick)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(item.icon, null, Modifier.size(22.dp), tint = p.textSoft)
                Spacer(Modifier.width(8.dp))
                Text(item.label, color = p.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (i < secondary.lastIndex) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(p.silver.copy(alpha = 0.55f)))
            }
        }
    }
}

@Composable
private fun BsgMainButton(icon: ImageVector, label: String, active: Boolean, height: Dp, onClick: () -> Unit) {
    val p = bsgPalette()
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().height(height)
            .then(
                if (active) Modifier.shadow(10.dp, shape, ambientColor = p.controlDeep, spotColor = p.controlDeep).bsgControlFill(shape, p)
                else Modifier.bsgPanel(shape, 6.dp)
            )
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val c = if (active) p.onControl else p.text
        Icon(icon, null, Modifier.size(24.dp), tint = if (active) c else p.link)
        Spacer(Modifier.width(8.dp))
        Text(label, color = c, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Barre de progression épaisse à gros curseur rond, comme sur la maquette. */
@Composable
private fun BsgSeekBar(fraction: Float, onSeeking: (Float) -> Unit, onSeekDone: () -> Unit, modifier: Modifier) {
    val p = bsgPalette()
    var active by remember { mutableStateOf(false) }
    val seeking by rememberUpdatedState(onSeeking)
    val done by rememberUpdatedState(onSeekDone)
    Canvas(
        modifier.heightIn(min = 48.dp)
            .pointerInput(Unit) { detectTapGestures(onTap = { o -> seeking((o.x / size.width).coerceIn(0f, 1f)); done() }) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> active = true; seeking((o.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = { active = false; done() },
                    onDragCancel = { active = false; done() },
                ) { c, _ -> c.consume(); seeking((c.position.x / size.width).coerceIn(0f, 1f)) }
            }
    ) {
        val r = (if (active) 15.dp else 13.dp).toPx()
        val y = size.height / 2
        val x = r + (size.width - 2 * r) * fraction
        val w = 9.dp.toPx()
        drawLine(p.silver.copy(alpha = if (p.night) 0.55f else 0.70f), Offset(r, y), Offset(size.width - r, y), w, StrokeCap.Round)
        drawLine(
            Brush.horizontalGradient(listOf(p.pastel, p.control), startX = r, endX = x.coerceAtLeast(r + 1f)),
            Offset(r, y), Offset(x, y), w, StrokeCap.Round,
        )
        drawCircle(Color.Black.copy(alpha = 0.12f), r + 2.dp.toPx(), Offset(x, y + 2.dp.toPx()))
        drawCircle(if (p.night) p.pastel else p.control, r, Offset(x, y))
        drawCircle(Color.White.copy(alpha = if (p.night) 0.55f else 0.9f), r, Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
    }
}

@Composable
fun BsgNowPlaying(
    player: PlayerConnection,
    track: Track?,
    allTracks: List<Track>,
    onShowGroup: (TrackGroup) -> Unit,
    onLibraryChanged: () -> Unit,
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    coverMenu: @Composable () -> Unit,
    artwork: @Composable (Modifier) -> Unit,
) {
    val p = bsgPalette()
    var position by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var addRequest by remember { mutableStateOf<AddRequest?>(null) }
    var showQueueSheet by remember { mutableStateOf(false) }
    LaunchedEffect(player.controller) {
        while (true) { position = player.position(); delay(250) }
    }
    val duration = player.durationMs.coerceAtLeast(1L).toFloat()
    val stats by PlayStats.state.collectAsStateWithLifecycle()
    val favorite = player.currentMediaId?.let { it in stats.favorites } == true
    val durations = remember(allTracks) { allTracks.associate { it.id.toString() to it.durationMs } }

    fun goHome(s: Section) { HomeNav.pending = s; onBack() }

    CompositionLocalProvider(LocalContentColor provides p.text) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val gap = 10.dp
            val barH = (maxHeight * 0.125f).coerceIn(64.dp, 104.dp)
            val bodyH = maxHeight - barH - gap * 3
            Column(Modifier.fillMaxSize().padding(gap)) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    BsgNavColumn(
                        bodyH, Modifier.weight(0.19f).fillMaxHeight(),
                        onSection = ::goHome, onEqualizer = onOpenEqualizer, onSettings = onOpenSettings, onAbout = onOpenAbout,
                    )
                    Spacer(Modifier.width(gap))
                    // ───────── Centre : lecteur ─────────
                    Column(Modifier.weight(0.46f).fillMaxHeight()) {
                        Row(Modifier.weight(0.50f).fillMaxWidth()) {
                            Box(Modifier.fillMaxHeight().aspectRatio(1f)) {
                                artwork(Modifier.fillMaxSize())
                                Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(44.dp).bsgPanel(CircleShape, 4.dp), contentAlignment = Alignment.Center) { coverMenu() }
                            }
                            Spacer(Modifier.width(18.dp))
                            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text(
                                        player.metadata.title?.toString() ?: "Aucune piste",
                                        color = p.text, fontWeight = FontWeight.ExtraBold,
                                        fontSize = (bodyH.value * 0.058f).coerceIn(18f, 30f).sp, lineHeight = (bodyH.value * 0.064f).coerceIn(21f, 34f).sp,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        player.metadata.artist?.toString().orEmpty(),
                                        color = p.text, fontSize = (bodyH.value * 0.045f).coerceIn(14f, 22f).sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    val info = listOfNotNull(
                                        track?.genre?.takeIf { it.isNotBlank() },
                                        player.formatInfo.takeIf { it.isNotEmpty() },
                                    ).joinToString("  |  ")
                                    if (info.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.MusicNote, null, Modifier.size(20.dp), tint = p.textSoft)
                                            Spacer(Modifier.width(6.dp))
                                            Text(info, color = p.textSoft, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth().height((bodyH * 0.12f).coerceIn(48.dp, 64.dp)), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    BsgRoundButton(Icons.AutoMirrored.Rounded.PlaylistAdd, "File d'attente", { showQueueSheet = true }, Modifier.fillMaxHeight())
                                    BsgRoundButton(
                                        if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                                        { PlayStats.toggleFavorite(player.currentMediaId) }, Modifier.fillMaxHeight(),
                                        tint = if (favorite) p.controlDeep else null, enabled = player.hasMedia,
                                    )
                                    BsgRoundButton(Icons.Rounded.Add, "Ajouter à une liste",
                                        { track?.let { addRequest = AddRequest(PlaylistKind.AUDIO, listOf(it.id)) } }, Modifier.fillMaxHeight(), enabled = track != null)
                                }
                            }
                        }
                        // Progression
                        val shown = dragging ?: position.toFloat()
                        Row(Modifier.weight(0.13f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(formatTime(shown.toLong()), color = p.text, fontSize = 20.sp)
                            BsgSeekBar(
                                (shown / duration).coerceIn(0f, 1f),
                                onSeeking = { f -> dragging = f * duration },
                                onSeekDone = { dragging?.let { player.seekTo(it.toLong()) }; dragging = null },
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            )
                            Text(formatTime(player.durationMs), color = p.text, fontSize = 20.sp)
                        }
                        // Commandes
                        Row(
                            Modifier.weight(0.37f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BsgRoundButton(Icons.Rounded.Shuffle, "Aléatoire", player::toggleShuffle, Modifier.fillMaxHeight(0.50f),
                                tint = if (player.shuffle) p.link else null, iconFraction = 0.50f)
                            BsgRoundButton(Icons.Rounded.SkipPrevious, "Précédent", rememberDoubleClick(player::previous, player::previousGroup), Modifier.fillMaxHeight(0.56f), iconFraction = 0.52f)
                            BsgRoundButton(
                                if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Lecture / Pause",
                                player::togglePlay, Modifier.fillMaxHeight(0.74f), primary = true, iconFraction = 0.50f,
                            )
                            BsgRoundButton(Icons.Rounded.SkipNext, "Suivant", rememberDoubleClick(player::next, player::nextGroup), Modifier.fillMaxHeight(0.56f), iconFraction = 0.52f)
                            BsgRoundButton(
                                if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                "Répéter", player::cycleRepeat, Modifier.fillMaxHeight(0.50f),
                                tint = if (player.repeatMode != Player.REPEAT_MODE_OFF) p.link else null, iconFraction = 0.50f,
                            )
                        }
                    }
                    Spacer(Modifier.width(gap))
                    BsgQueue(player, durations, Modifier.weight(0.33f).fillMaxHeight())
                }
                Spacer(Modifier.height(gap))
                BsgBottomBar(
                    player, track, allTracks, onShowGroup, onLibraryChanged,
                    onSearch = { HomeNavRequest.openSearch = true; goHome(Section.MUSIQUE) },
                    onEqualizer = onOpenEqualizer,
                    onFavorites = { goHome(Section.LISTES) },
                    modifier = Modifier.fillMaxWidth().height(barH),
                )
            }
        }
    }
    if (showQueueSheet) QueueSheet(player) { showQueueSheet = false }
    addRequest?.let { AddToPlaylistDialog(it) { addRequest = null } }
}

@Composable
private fun BsgQueue(player: PlayerConnection, durations: Map<String, Long>, modifier: Modifier) {
    val p = bsgPalette()
    val listState = rememberLazyListState()
    LaunchedEffect(player.currentIndex) {
        if (player.currentIndex in player.queue.indices) listState.animateScrollToItem((player.currentIndex - 1).coerceAtLeast(0))
    }
    Column(modifier.bsgPanel(RoundedCornerShape(32.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, Modifier.size(32.dp), tint = p.text)
            Spacer(Modifier.width(10.dp))
            Text("File d'attente", color = p.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
            Text(
                if (player.queue.isEmpty()) "0" else "${player.currentIndex + 1} / ${player.queue.size}",
                color = p.textSoft, fontSize = 20.sp,
            )
        }
        if (player.queue.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("La file d'attente est vide", color = p.textSoft, fontSize = 18.sp, textAlign = TextAlign.Center)
            }
            return@Column
        }
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().weight(1f)) {
            itemsIndexed(player.queue) { index, entry ->
                val current = index == player.currentIndex
                var menu by remember { mutableStateOf(false) }
                val rowShape = RoundedCornerShape(20.dp)
                val titleColor = if (current) p.onControl else p.text
                val subColor = if (current) p.onControl.copy(alpha = 0.92f) else p.link
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 2.dp)
                        .then(if (current) Modifier.bsgControlFill(rowShape, p) else Modifier.clip(rowShape))
                        .clickable { player.jumpTo(index) }
                        .padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(entry.uri, Modifier.size(60.dp), corner = 14.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.title, color = titleColor, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(entry.subtitle, color = subColor, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    durations[entry.mediaId]?.let {
                        Text(formatTime(it), color = if (current) p.onControl else p.textSoft, fontSize = 17.sp, modifier = Modifier.padding(horizontal = 6.dp))
                    }
                    Box {
                        Box(Modifier.size(48.dp).clip(CircleShape).clickable { menu = true }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.MoreVert, "Options", tint = if (current) p.onControl else p.text)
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
}

@Composable
private fun BsgBottomBar(
    player: PlayerConnection, track: Track?, allTracks: List<Track>,
    onShowGroup: (TrackGroup) -> Unit, onLibraryChanged: () -> Unit,
    onSearch: () -> Unit, onEqualizer: () -> Unit, onFavorites: () -> Unit,
    modifier: Modifier,
) {
    val p = bsgPalette()
    val now by produceState(Date()) { while (true) { value = Date(); delay(10_000) } }
    val clock = remember(now) { SimpleDateFormat("HH:mm", Locale.FRANCE).format(now) }
    val date = remember(now) {
        SimpleDateFormat("EEE dd MMM yyyy", Locale.FRANCE).format(now).replaceFirstChar { it.uppercase() }
    }
    BoxWithConstraints(modifier) {
        val h = maxHeight
        Row(Modifier.fillMaxSize().bsgPanel(RoundedCornerShape(36.dp)), verticalAlignment = Alignment.CenterVertically) {
            // Heure et date, sans pictogramme de voiture
            Row(Modifier.weight(0.40f).padding(start = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(clock, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = (h.value * 0.62f).sp, maxLines = 1)
                Spacer(Modifier.width(18.dp))
                Box(Modifier.width(2.dp).height(h * 0.38f).background(p.text.copy(alpha = 0.55f)))
                Spacer(Modifier.width(18.dp))
                Text(date, color = p.text, fontSize = (h.value * 0.26f).coerceAtLeast(15f).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // Visualiseur existant, dans les bleus autorisés
            Box(
                Modifier.weight(0.26f).fillMaxHeight(0.84f)
                    .clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
                    .background(Brush.verticalGradient(listOf(p.pastel.copy(alpha = if (p.night) 0.30f else 0.75f), Color.Transparent)))
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                SpectrumVisualizer(
                    isPlaying = player.isPlaying, modifier = Modifier.fillMaxSize(), bars = 26,
                    colors = listOf(if (p.night) p.pastel else p.pastel, p.control, if (p.night) p.control else p.controlDeep),
                    peakColor = p.silver,
                )
            }
            // Recherche · égaliseur · favoris · menu
            Row(
                Modifier.weight(0.34f).fillMaxHeight().padding(horizontal = 10.dp, vertical = 8.dp)
                    .bsgPanel(RoundedCornerShape(30.dp), 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
            ) {
                BarIcon(Icons.Rounded.Search, "Recherche", onSearch)
                BarIcon(Icons.Rounded.Equalizer, "Égaliseur", onEqualizer)
                BarIcon(Icons.Rounded.FavoriteBorder, "Favoris", onFavorites)
                CompositionLocalProvider(LocalContentColor provides p.text) {
                    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                        TrackMenu(player, track, allTracks, onShowGroup, onLibraryChanged)
                    }
                }
            }
        }
    }
}

@Composable
private fun BarIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    val p = bsgPalette()
    Box(Modifier.size(56.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(32.dp), tint = p.text)
    }
}
