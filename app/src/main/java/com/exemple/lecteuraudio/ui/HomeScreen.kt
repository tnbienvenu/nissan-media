package com.exemple.lecteuraudio.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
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
    var section by rememberSaveable { mutableStateOf(Section.MUSIQUE) }
    var addRequest by remember { mutableStateOf<AddRequest?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }

    val playVideos = { list: List<Video>, index: Int ->
        player.controller?.pause()
        context.startActivity(VideoPlayerActivity.intent(context, list, index))
    }

    Column(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(0f to Palette.BleuSombre.copy(alpha = 0.35f), 0.3f to Color.Transparent)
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
            IconButton(onClick = onOpenEqualizer) {
                Icon(Icons.Rounded.Equalizer, "Égaliseur")
            }
            Box {
                var menu by remember { mutableStateOf(false) }
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, "Menu", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Paramètres") },
                        leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                        onClick = { menu = false; onOpenSettings() },
                    )
                    DropdownMenuItem(
                        text = { Text("À propos") },
                        leadingIcon = { Icon(Icons.Rounded.Info, null) },
                        onClick = { menu = false; onOpenAbout() },
                    )
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (section) {
                Section.MUSIQUE ->
                    if (musicGranted) MusicSection(vm, player, { addRequest = it }, searchOpen, onCloseSearch = { searchOpen = false })
                    else CenterMessage("L'application a besoin d'accéder à ta musique.", "AUTORISER", onRequestPermission)
                Section.VIDEOS ->
                    if (videoGranted) VideoSection(vm, playVideos) { addRequest = it }
                    else CenterMessage("L'application a besoin d'accéder à tes vidéos.", "AUTORISER", onRequestPermission)
                Section.LISTES -> PlaylistsSection(vm, player, playVideos)
            }
        }

        MiniPlayer(player, onOpenPlayer)

        // Barre d'onglets flottante en verre
        NavigationBar(
            containerColor = Color.Transparent,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets(0),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp, top = 2.dp)
                .glass(RoundedCornerShape(32.dp)).height(68.dp),
        ) {
            Section.entries.forEach { s ->
                NavigationBarItem(
                    selected = section == s,
                    onClick = { section = s },
                    icon = { Icon(s.icon, null) },
                    label = { Text(s.label, style = MaterialTheme.typography.labelSmall) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }

    addRequest?.let { req -> AddToPlaylistDialog(req) { addRequest = null } }
}
