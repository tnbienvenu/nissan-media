package com.exemple.lecteuraudio.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.exemple.lecteuraudio.VideoPlayerActivity
import com.exemple.lecteuraudio.data.LibraryViewModel
import com.exemple.lecteuraudio.data.Video

/** Section à afficher à l'ouverture de l'accueil (demandée depuis l'écran lecteur). */
object HomeNav { var pending: Section? = null }

enum class Section(val title: String, val label: String, val icon: ImageVector) {
    MUSIQUE("MUSIQUE", "MUSIQUE", Icons.Rounded.LibraryMusic),
    VIDEOS("VIDÉOS", "VIDÉOS", Icons.Rounded.VideoLibrary),
    LISTES("LISTES DE LECTURE", "LISTES", Icons.AutoMirrored.Rounded.QueueMusic),
}

@Composable
fun HomeScreen(
    vm: LibraryViewModel,
    player: PlayerConnection,
    musicGranted: Boolean,
    videoGranted: Boolean,
    onRequestPermission: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    var section by rememberSaveable {
        mutableStateOf(UiPrefs.get(context, "section")?.let { runCatching { Section.valueOf(it) }.getOrNull() } ?: Section.MUSIQUE)
    }
    LaunchedEffect(section) { UiPrefs.put(context, "section", section.name) }
    var addRequest by remember { mutableStateOf<AddRequest?>(null) }
    // Demande venue de l'écran lecteur (menu Musique / Vidéos / Listes)
    LaunchedEffect(Unit) { HomeNav.pending?.let { section = it; HomeNav.pending = null } }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (HomeNavRequest.openSearch) { searchOpen = true; HomeNavRequest.openSearch = false } }

    val playVideos = { list: List<Video>, index: Int ->
        player.controller?.pause()
        context.startActivity(VideoPlayerActivity.intent(context, list, index))
    }

    val content: @Composable (Modifier) -> Unit = { m ->
        Box(m) {
            when (section) {
                Section.MUSIQUE ->
                    if (musicGranted) MusicSection(vm, player, { addRequest = it }, searchOpen, onCloseSearch = { searchOpen = false }) { PlaylistsSection(vm, player, playVideos) }
                    else CenterMessage("L'application a besoin d'accéder à ta musique.", "AUTORISER", onRequestPermission)
                Section.VIDEOS ->
                    if (videoGranted) VideoSection(vm, playVideos, { addRequest = it }) { PlaylistsSection(vm, player, playVideos) }
                    else CenterMessage("L'application a besoin d'accéder à tes vidéos.", "AUTORISER", onRequestPermission)
                Section.LISTES -> PlaylistsSection(vm, player, playVideos)
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight && LocalSkin.current.flat) {
            // Flat design (pack autoradio) : titre de section en haut, menu latéral avec libellés
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(section.title.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f))
                    if (section == Section.MUSIQUE && musicGranted) {
                        IconButton(onClick = { searchOpen = !searchOpen }, modifier = Modifier.size(56.dp)) {
                            Icon(Icons.Rounded.Search, "Rechercher", modifier = Modifier.size(28.dp))
                        }
                    }
                    Box {
                        var menu by remember { mutableStateOf(false) }
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(56.dp)) {
                            Icon(Icons.Rounded.MoreVert, "Menu", modifier = Modifier.size(28.dp))
                        }
                        HomeMenu(menu, { menu = false }, onOpenSettings, onOpenAbout)
                    }
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        Modifier.width(176.dp).fillMaxHeight().glass(RoundedCornerShape(24.dp)).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Section.entries.forEach { s ->
                            FlatMenuItem(s.icon, s.label.lowercase().replaceFirstChar { it.uppercase() }, section == s) { section = s }
                        }
                        FlatMenuItem(Icons.Rounded.Equalizer, "Égaliseur", false, onOpenEqualizer)
                        FlatMenuItem(Icons.Rounded.Settings, "Paramètres", false, onOpenSettings)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        content(Modifier.weight(1f).fillMaxWidth())
                        MiniPlayer(player, onOpenPlayer, extended = true)
                    }
                }
            }
        } else if (maxWidth > maxHeight) {
            // Autoradio (paysage) : onglets en colonne à gauche, pas de titre, mini-lecteur pleine largeur
            Row(Modifier.fillMaxSize().padding(8.dp)) {
                Column(
                    Modifier.width(96.dp).fillMaxHeight().glass(RoundedCornerShape(26.dp)).padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    // Icônes seules, réparties sur toute la hauteur ; « Listes » est le premier onglet des bibliothèques
                    LiquidIcon(Section.MUSIQUE.icon, "Musique", Color(0xFFA8C8FF), section == Section.MUSIQUE || section == Section.LISTES) { section = Section.MUSIQUE }
                    LiquidIcon(Section.VIDEOS.icon, "Vidéos", Color(0xFFFFB3A7), section == Section.VIDEOS) { section = Section.VIDEOS }
                    if (section != Section.VIDEOS) {
                        if (musicGranted) LiquidIcon(Icons.Rounded.Search, "Chercher", Color(0xFFE6ECF8), searchOpen) { searchOpen = !searchOpen }
                        LiquidIcon(Icons.Rounded.Equalizer, "Égaliseur", Color(0xFFA8E6C8), false, onClick = onOpenEqualizer)
                    }
                    LiquidIcon(Icons.Rounded.Settings, "Paramètres", Color(0xFFD3D9E6), false, onClick = onOpenSettings)
                    LiquidIcon(Icons.Rounded.Info, "À propos", Color(0xFFA8E3FF), false, onClick = onOpenAbout)
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    content(Modifier.weight(1f).fillMaxWidth())
                    MiniPlayer(player, onOpenPlayer, extended = true)
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                0f to (if (LocalSkin.current.flat) Color.Transparent else Palette.BleuSombre.copy(alpha = 0.35f)),
                0.3f to Color.Transparent,
            )
                )
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 10.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Nissan Média", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f))
                    if (section == Section.MUSIQUE && musicGranted) {
                        IconButton(onClick = { searchOpen = !searchOpen }) { Icon(Icons.Rounded.Search, "Rechercher") }
                    }
                    IconButton(onClick = onOpenEqualizer) { Icon(Icons.Rounded.Equalizer, "Égaliseur") }
                    Box {
                        var menu by remember { mutableStateOf(false) }
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Rounded.MoreVert, "Menu", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HomeMenu(menu, { menu = false }, onOpenSettings, onOpenAbout)
                    }
                }
                content(Modifier.weight(1f).fillMaxWidth())
                MiniPlayer(player, onOpenPlayer)
                // Barre d'onglets flottante en verre (hauteur fixe : ne recouvre plus le mini-lecteur)
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp, top = 2.dp)
                        .glass(RoundedCornerShape(32.dp)).height(64.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Section.entries.forEach { s ->
                        RailItem(s.icon, s.label, section == s, Modifier.weight(1f)) { section = s }
                    }
                }
            }
        }
    }

    addRequest?.let { req -> AddToPlaylistDialog(req) { addRequest = null } }
}

/** Onglet (barre du bas ou colonne de gauche) : icône + libellé, grande zone tactile. */
@Composable
private fun RailItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(14.dp))
                .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) { Icon(icon, null, tint = color, modifier = Modifier.size(26.dp)) }
        Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
}

@Composable
private fun HomeMenu(open: Boolean, onDismiss: () -> Unit, onOpenSettings: () -> Unit, onOpenAbout: () -> Unit) {
    DropdownMenu(expanded = open, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Paramètres") },
            leadingIcon = { Icon(Icons.Rounded.Settings, null) },
            onClick = { onDismiss(); onOpenSettings() },
        )
        DropdownMenuItem(
            text = { Text("À propos") },
            leadingIcon = { Icon(Icons.Rounded.Info, null) },
            onClick = { onDismiss(); onOpenAbout() },
        )
    }
}

/** Entrée du menu latéral Flat design : icône + libellé, ligne pleine largeur, 56 dp de haut. */
@Composable
private fun FlatMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = color,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

/** Icône de la barre gauche : puce de verre liquide pastel (reflet, bord clair, lueur colorée). */
@Composable
private fun LiquidIcon(
    icon: ImageVector,
    description: String,
    tint: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.size(width = 60.dp, height = 50.dp)
            .drawBehind { drawRoundRect(tint.copy(alpha = if (selected) 0.40f else 0.22f), topLeft = androidx.compose.ui.geometry.Offset(-4.dp.toPx(), -2.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width + 8.dp.toPx(), size.height + 8.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx())) }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = if (selected) 0.85f else 0.6f), tint.copy(alpha = if (selected) 0.5f else 0.28f))))
            .border(if (selected) 2.dp else 1.dp, Color.White.copy(alpha = if (selected) 0.95f else 0.45f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // reflet blanc en haut
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(22.dp)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent))))
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(30.dp))
    }
}
