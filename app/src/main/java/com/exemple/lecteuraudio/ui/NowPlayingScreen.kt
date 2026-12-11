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
import com.exemple.lecteuraudio.data.PlaylistKind
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.luminance
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.blur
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
    onOpenSettings: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
) {
    var showQueue by remember { mutableStateOf(false) }
    // Pochette en grand par défaut ; le visualiseur s'active avec son bouton
    val vinylDefault = LocalSkin.current.vinyl
    var showSpectrum by rememberSaveable { mutableStateOf(vinylDefault) }
    val pc = rememberPastelColors(player.currentUri)

    val topIcons: @Composable () -> Unit = {
        IconButton(onClick = { showSpectrum = !showSpectrum }) {
            Icon(Icons.Rounded.GraphicEq, "Visualiseur",
                tint = if (showSpectrum) pc.accent else Ink.copy(alpha = 0.75f))
        }
        IconButton(onClick = onOpenEqualizer) { Icon(Icons.Rounded.Equalizer, "Égaliseur", tint = Ink) }
        CompositionLocalProvider(LocalContentColor provides Ink) {
            CoverMenu(currentTrack)
            TrackMenu(player, currentTrack, allTracks, onShowGroup, onLibraryChanged)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(pc.bottom)) {
        // Pochette floutée qui transparaît sous le pastel (verre iOS 27)
        if (!LocalSkin.current.flatNight) PastelArtLayer(player.currentUri)
        val landscape = maxWidth > maxHeight
        if (landscape && LocalSkin.current.bsg) {
            // Blue Silver Glass : navigation | lecteur | file d'attente, barre d'heure en bas
            BsgBackground()
            BsgNowPlaying(
                player, currentTrack, allTracks, onShowGroup, onLibraryChanged, onBack,
                onOpenEqualizer, onOpenSettings, onOpenAbout,
                coverMenu = { CoverMenu(currentTrack) },
                artwork = { m -> BigArtwork(player, false, m) },
            )
        } else if (landscape && LocalSkin.current.vinyl) {
            // Disque vinyle : platine à gauche, infos et commandes à droite
            VinylNowPlaying(
                player, currentTrack, allTracks, onShowGroup, onLibraryChanged, onBack, onOpenEqualizer,
                showSpectrum = showSpectrum, onToggleSpectrum = { showSpectrum = !showSpectrum },
                coverMenu = { CoverMenu(currentTrack) },
                spectrumArtwork = { m -> BigArtwork(player, false, m) },
            )
        } else if (landscape) {
            // Style Samsung Music (écran de voiture) : file d'attente sur fond clair à gauche,
            // lecteur sur la couleur vive de la pochette à droite
            Row(
                // Couleurs vives translucides : la pochette floutée du fond transparaît (iOS 27)
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        0f to pc.bottom.copy(alpha = 0.88f),
                        0.45f to pc.middle.copy(alpha = 0.88f),
                        1f to pc.top.copy(alpha = 0.88f),
                    )
                )
            ) {
                Column(
                    Modifier.weight(0.38f).fillMaxHeight().padding(10.dp)
                        .frostedGlass(RoundedCornerShape(28.dp)).padding(start = 4.dp, top = 4.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "Fermer", Modifier.size(30.dp), tint = Color(0xFF1B1D22))
                    }
                    QueuePanel(player, Modifier.fillMaxSize(), light = !LocalSkin.current.flatNight, accent = pc.accent)
                }
                // Autoradio : commandes au milieu, grande pochette à droite
                Column(
                    Modifier.weight(0.62f).fillMaxHeight().padding(end = 12.dp, top = 4.dp, bottom = 10.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { topIcons() }
                    // Lecteur au milieu, pochette à droite
                    Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Controls(player, currentTrack, pc.accent,
                            Modifier.weight(1f).frostedGlass(RoundedCornerShape(26.dp)).padding(horizontal = 10.dp, vertical = 10.dp),
                            compact = true, onQueue = null)
                        Spacer(Modifier.width(16.dp))
                        BigArtwork(player, showSpectrum,
                            Modifier.fillMaxHeight(0.92f).aspectRatio(1f, matchHeightConstraintsFirst = true))
                    }
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to pc.top.copy(alpha = 0.88f),
                            0.55f to pc.middle.copy(alpha = 0.88f),
                            1f to pc.bottom.copy(alpha = 0.88f),
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "Fermer", Modifier.size(30.dp), tint = Ink)
                    }
                    Spacer(Modifier.weight(1f))
                    topIcons()
                }
                Spacer(Modifier.height(12.dp))
                BigArtwork(player, showSpectrum,
                    Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = 12.dp)
                        .aspectRatio(1f, matchHeightConstraintsFirst = true))
                Spacer(Modifier.height(24.dp))
                Controls(player, currentTrack, pc.accent,
                    Modifier.fillMaxWidth().frostedGlass(RoundedCornerShape(28.dp)).padding(horizontal = 10.dp, vertical = 14.dp),
                    compact = false, onQueue = { showQueue = true })
                Spacer(Modifier.height(16.dp))
            }
        }
    }
    if (showQueue) QueueSheet(player) { showQueue = false }
}

/** Encre : texte foncé sur le pastel, clair sur le thème Flat nuit. */
private val Ink: Color @Composable get() = if (LocalSkin.current.flatNight) FlatColors.NightText else Color(0xFF1B2330)
private val InkSoft: Color @Composable get() = if (LocalSkin.current.flatNight) FlatColors.NightTextSoft else Color(0xFF4A5566)

/** Couleurs de l'écran de lecture : bleu pastel, teinté en haut par la couleur de la pochette. */
private data class PastelColors(val top: Color, val middle: Color, val bottom: Color, val accent: Color)

private fun hsl(h: Float, s: Float, l: Float) = Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(h, s, l)))

/** Sans pochette (ou pochette grise) : tout en bleu pastel Nissan. */
private val PastelBlue = PastelColors(hsl(212f, 0.55f, 0.86f), hsl(212f, 0.58f, 0.90f), hsl(212f, 0.50f, 0.94f), hsl(212f, 0.70f, 0.45f))

/** Variante nuit (Flat design) : bleu nuit, teinte de la pochette discrète en haut, accent clair lisible. */
private val NightBlue = PastelColors(hsl(214f, 0.45f, 0.17f), FlatColors.NightBackground, FlatColors.NightBackground, FlatColors.NightAccent)

@Composable
private fun rememberPastelColors(uri: android.net.Uri?): PastelColors {
    val context = LocalContext.current
    val coverVersion by CoverStore.version.collectAsStateWithLifecycle()
    val night = LocalSkin.current.flatNight
    val base = if (night) NightBlue else PastelBlue
    val target by produceState(base, uri, coverVersion, night) {
        val bmp = loadArtwork(context, uri, 160)
        value = if (bmp == null) base else withContext(Dispatchers.Default) {
            val p = androidx.palette.graphics.Palette.from(bmp.asAndroidBitmap()).maximumColorCount(24).generate()
            val sw = p.vibrantSwatch ?: p.dominantSwatch ?: p.mutedSwatch
            val hslv = sw?.hsl
            if (hslv == null || hslv[1] < 0.15f) base else if (night) {
                val h = hslv[0]
                PastelColors(hsl(h, 0.40f, 0.18f), base.middle, base.bottom, hsl(h, 0.75f, 0.70f))
            } else {
                val h = hslv[0]
                // Jaunes et dorés assombris pour rester lisibles sur fond clair
                val accentL = if (h > 35f && h < 75f) 0.38f else 0.45f
                PastelColors(
                    top = hsl(h, 0.60f, 0.87f),
                    middle = PastelBlue.middle,
                    bottom = PastelBlue.bottom,
                    accent = hsl(h, 0.70f, accentL),
                )
            }
        }
    }
    val t = animateColorAsState(target.top, tween(700), label = "haut").value
    val a = animateColorAsState(target.accent, tween(700), label = "accent").value
    return PastelColors(t, target.middle, target.bottom, a)
}

/** Pochette très floue, à demi visible sous le pastel. */
@Composable
private fun PastelArtLayer(uri: android.net.Uri?) {
    val context = LocalContext.current
    val coverVersion by CoverStore.version.collectAsStateWithLifecycle()
    val art by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, uri, coverVersion) {
        value = loadArtwork(context, uri, 48)
    }
    art?.let {
        androidx.compose.foundation.Image(
            it, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            alpha = 0.55f,
            modifier = Modifier.fillMaxSize()
                .then(if (android.os.Build.VERSION.SDK_INT >= 31) Modifier.blur(50.dp) else Modifier),
        )
    }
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
private fun Controls(player: PlayerConnection, track: Track?, accent: Color, modifier: Modifier, compact: Boolean, onQueue: (() -> Unit)?) {
    var position by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var addRequest by remember { mutableStateOf<AddRequest?>(null) }
    LaunchedEffect(player.controller) {
        while (true) {
            position = player.position()
            delay(250)
        }
    }
    val duration = player.durationMs.coerceAtLeast(1L).toFloat()
    val stats by PlayStats.state.collectAsStateWithLifecycle()
    val favorite = player.currentMediaId?.let { it in stats.favorites } == true
    val dim = InkSoft

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            player.metadata.title?.toString() ?: "Aucune piste",
            style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
            color = Ink, maxLines = if (compact) 2 else 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        Text(
            listOfNotNull(player.metadata.artist, player.metadata.albumTitle).joinToString("  ·  "),
            style = MaterialTheme.typography.titleMedium,
            color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        if (!compact) {
            val norm by LoudnessStore.status.collectAsStateWithLifecycle()
            val info = listOfNotNull(
                player.formatInfo.takeIf { it.isNotEmpty() },
                norm?.takeIf { !it.isVideo }?.let { "NORM. " + describeNormalization(it) },
            ).joinToString("   ·   ")
            if (info.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(info, style = MaterialTheme.typography.labelSmall, color = Ink.copy(alpha = 0.45f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(if (compact) 4.dp else 14.dp))

        // File d'attente · favori · ajouter à une liste (comme Samsung Music)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            if (onQueue != null) {
                IconButton(onClick = onQueue) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, "File d'attente", tint = Ink, modifier = Modifier.size(28.dp))
                }
            }
            IconButton(onClick = { PlayStats.toggleFavorite(player.currentMediaId) }, enabled = player.hasMedia) {
                Icon(
                    if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                    tint = if (favorite) accent else Ink, modifier = Modifier.size(30.dp),
                )
            }
            IconButton(onClick = { track?.let { addRequest = AddRequest(PlaylistKind.AUDIO, listOf(it.id)) } }, enabled = track != null) {
                Icon(Icons.Rounded.Add, "Ajouter à une liste", tint = Ink, modifier = Modifier.size(30.dp))
            }
        }

        ThinSeekBar(
            fraction = ((dragging ?: position.toFloat()) / duration).coerceIn(0f, 1f),
            color = accent,
            onSeeking = { f -> dragging = f * duration },
            onSeekDone = {
                dragging?.let { player.seekTo(it.toLong()) }
                dragging = null
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        )
        val shown = dragging?.toLong() ?: position
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(formatTime(shown), style = MaterialTheme.typography.labelLarge, color = dim)
            Spacer(Modifier.weight(1f))
            Text(formatTime(player.durationMs), style = MaterialTheme.typography.labelLarge, color = dim)
        }
        Spacer(Modifier.height(if (compact) 2.dp else 10.dp))

        // aléatoire · précédent · lecture · suivant · répéter
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = player::toggleShuffle, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.Shuffle, "Aléatoire", modifier = Modifier.size(28.dp),
                    tint = if (player.shuffle) accent else Ink.copy(alpha = 0.45f))
            }
            IconButton(onClick = rememberDoubleClick(player::previous, player::previousGroup), modifier = Modifier.size(64.dp)) {
                Icon(Icons.Rounded.SkipPrevious, "Précédent", modifier = Modifier.size(46.dp), tint = Ink)
            }
            IconButton(onClick = player::togglePlay,
                modifier = Modifier.size(if (compact) 68.dp else 76.dp).shadow(10.dp, CircleShape).background(accent, CircleShape)) {
                Icon(
                    if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    "Lecture", modifier = Modifier.size(if (compact) 44.dp else 50.dp),
                    tint = if (LocalSkin.current.flatNight) FlatColors.NightBackground else Color.White,
                )
            }
            IconButton(onClick = rememberDoubleClick(player::next, player::nextGroup), modifier = Modifier.size(64.dp)) {
                Icon(Icons.Rounded.SkipNext, "Suivant", modifier = Modifier.size(46.dp), tint = Ink)
            }
            IconButton(onClick = player::cycleRepeat, modifier = Modifier.size(56.dp)) {
                Icon(
                    if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    "Répéter", modifier = Modifier.size(28.dp),
                    tint = if (player.repeatMode != Player.REPEAT_MODE_OFF) accent else Ink.copy(alpha = 0.45f),
                )
            }
        }
    }
    addRequest?.let { AddToPlaylistDialog(it) { addRequest = null } }
}

/** Barre de progression fine (4 dp) à petit curseur rond, style Samsung Music. Glisser ou toucher pour aller à un endroit. */
@Composable
private fun ThinSeekBar(
    fraction: Float,
    color: Color,
    onSeeking: (Float) -> Unit,
    onSeekDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var active by remember { mutableStateOf(false) }
    val trackColor = Ink.copy(alpha = 0.15f)
    val seeking by androidx.compose.runtime.rememberUpdatedState(onSeeking)
    val done by androidx.compose.runtime.rememberUpdatedState(onSeekDone)
    androidx.compose.foundation.Canvas(
        modifier.height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { o -> seeking((o.x / size.width).coerceIn(0f, 1f)); done() })
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> active = true; seeking((o.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = { active = false; done() },
                    onDragCancel = { active = false; done() },
                ) { c, _ -> c.consume(); seeking((c.position.x / size.width).coerceIn(0f, 1f)) }
            }
    ) {
        val r = (if (active) 9.dp else 7.dp).toPx()
        val y = size.height / 2
        val x = r + (size.width - 2 * r) * fraction
        val w = 4.dp.toPx()
        drawLine(trackColor, Offset(r, y), Offset(size.width - r, y), w, StrokeCap.Round)
        drawLine(color, Offset(r, y), Offset(x, y), w, StrokeCap.Round)
        drawCircle(color, r, Offset(x, y))
    }
}
