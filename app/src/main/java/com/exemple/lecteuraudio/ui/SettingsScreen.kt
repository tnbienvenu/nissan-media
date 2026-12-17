package com.exemple.lecteuraudio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.exemple.lecteuraudio.data.Track
import com.exemple.lecteuraudio.data.Duplicates
import com.exemple.lecteuraudio.data.LibrarySettings
import com.exemple.lecteuraudio.MediaKeys
import androidx.compose.ui.text.font.FontFamily
import com.exemple.lecteuraudio.loudness.GainSource
import com.exemple.lecteuraudio.loudness.NormMode
import com.exemple.lecteuraudio.normalization.LoudnessAnalyzer
import com.exemple.lecteuraudio.normalization.LoudnessSettings
import com.exemple.lecteuraudio.normalization.LoudnessStore
import com.exemple.lecteuraudio.normalization.NormStatus
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(tracks: List<Track>, onBack: () -> Unit, onOpenMatinale: () -> Unit = {}) {
    val s by LoudnessSettings.state.collectAsStateWithLifecycle()
    val progress by LoudnessAnalyzer.progress.collectAsStateWithLifecycle()
    val count by LoudnessStore.count.collectAsStateWithLifecycle()
    val status by LoudnessStore.status.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
            Text("PARAMÈTRES", style = SectionTitle, color = MaterialTheme.colorScheme.secondary)
        }
        AccentLine()
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onOpenMatinale, modifier = Modifier.fillMaxWidth()) { Text("MATINALE RFI : FLASH INFO PUIS MUSIQUE  ›") }
        Spacer(Modifier.height(16.dp))

        Text("NORMALISATION DU VOLUME", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        SwitchRow(
            "Activer la normalisation",
            "Même niveau sonore perçu pour tous les titres, sans réglage manuel (ITU-R BS.1770).",
            s.enabled,
        ) { v -> LoudnessSettings.update { it.copy(enabled = v) } }

        // Niveau cible
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Niveau cible", modifier = Modifier.weight(1f))
            Text(formatLufs(s.targetLufs), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
        }
        Slider(
            value = s.targetLufs.toFloat(),
            onValueChange = { v -> LoudnessSettings.update { it.copy(targetLufs = v.roundToInt().toDouble()) } },
            valueRange = -23f..-8f, steps = 14, enabled = s.enabled,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(-14 to "STREAMING", -16 to "APPLE", -18 to "REPLAYGAIN", -23 to "EBU R128")) { (v, label) ->
                FilterChip(
                    selected = s.targetLufs == v.toDouble(), enabled = s.enabled,
                    onClick = { LoudnessSettings.update { it.copy(targetLufs = v.toDouble()) } },
                    label = { Text("$label  $v", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White,
                    ),
                )
            }
        }

        // Mode
        Spacer(Modifier.height(16.dp))
        Text("Mode")
        Spacer(Modifier.height(6.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            NormMode.entries.forEachIndexed { i, m ->
                SegmentedButton(
                    selected = s.mode == m, enabled = s.enabled,
                    onClick = { LoudnessSettings.update { it.copy(mode = m) } },
                    shape = SegmentedButtonDefaults.itemShape(i, NormMode.entries.size),
                ) { Text(if (m == NormMode.TRACK) "PAR CHANSON" else "PAR ALBUM", style = MaterialTheme.typography.labelMedium) }
            }
        }
        Text(
            if (s.mode == NormMode.TRACK) "Chaque titre est ramené au niveau cible."
            else "Un seul gain pour tout l'album : les écarts voulus entre titres (intro douce, final fort) sont conservés.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )

        Spacer(Modifier.height(12.dp))
        SwitchRow("Utiliser les tags ReplayGain", "Si le fichier en contient (ReplayGain, R128). Sinon, analyse automatique.",
            s.useTags, s.enabled) { v -> LoudnessSettings.update { it.copy(useTags = v) } }
        SwitchRow("Préserver la dynamique", "Un titre doux n'est remonté que tant que ses crêtes restent sous −1 dBTP : jamais de compression.",
            s.preserveDynamics, s.enabled) { v -> LoudnessSettings.update { it.copy(preserveDynamics = v) } }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Gain maximal", modifier = Modifier.weight(1f))
            Text("+${s.maxBoostDb.roundToInt()} dB", color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = s.maxBoostDb.toFloat(),
            onValueChange = { v -> LoudnessSettings.update { it.copy(maxBoostDb = v.roundToInt().toDouble()) } },
            valueRange = 0f..15f, steps = 14, enabled = s.enabled,
        )
        SwitchRow("Appliquer aussi aux vidéos", "Le son des vidéos est normalisé de la même façon.",
            s.applyToVideos, s.enabled) { v -> LoudnessSettings.update { it.copy(applyToVideos = v) } }

        Text(
            "Protection anti-saturation : limiteur True Peak à −1 dBTP, actif dès qu'un gain est appliqué. " +
                "Les fichiers d'origine ne sont jamais modifiés ; tout fonctionne hors connexion.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )

        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text("ANALYSE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        Text("$count fichier${if (count > 1) "s" else ""} mesuré${if (count > 1) "s" else ""} et mis en cache.")
        Text(
            "Les titres sont analysés automatiquement juste avant d'être joués. Tu peux aussi analyser toute ta musique à l'avance.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        if (progress.running) {
            Text("Analyse en cours : ${progress.done} / ${progress.total}")
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { if (progress.total > 0) progress.done.toFloat() / progress.total else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { LoudnessAnalyzer.cancelLibraryScan() }) { Text("ARRÊTER") }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { LoudnessAnalyzer.requestLibrary(tracks.map { it.uri.toString() }) },
                    enabled = s.enabled && tracks.isNotEmpty(),
                ) { Text("ANALYSER TOUTE LA MUSIQUE") }
                OutlinedButton(onClick = { confirmClear = true }) { Text("VIDER LE CACHE") }
            }
            if (progress.total > 0) {
                Text("Dernière analyse : ${progress.done} / ${progress.total}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Affichage : verre liquide (style iOS 27)
        val glass by com.exemple.lecteuraudio.ui.GlassSettings.state.collectAsStateWithLifecycle()
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text("AFFICHAGE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        // Thème (skin)
        val skinState by com.exemple.lecteuraudio.ui.SkinSettings.state.collectAsStateWithLifecycle()
        Text("Thème", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            com.exemple.lecteuraudio.ui.SkinSettings.Skin.entries.forEach { sk ->
                FilterChip(
                    selected = skinState.skin == sk,
                    onClick = { com.exemple.lecteuraudio.ui.SkinSettings.update { it.copy(skin = sk) } },
                    label = { Text(sk.label) },
                )
            }
        }
        if (skinState.skin == com.exemple.lecteuraudio.ui.SkinSettings.Skin.BLUE_SILVER || skinState.skin == com.exemple.lecteuraudio.ui.SkinSettings.Skin.FLAT || skinState.skin == com.exemple.lecteuraudio.ui.SkinSettings.Skin.VINYL) {
            Text("Jour, nuit ou automatique (nuit de 19 h à 7 h).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                com.exemple.lecteuraudio.ui.SkinSettings.Mode.entries.forEach { m ->
                    FilterChip(
                        selected = skinState.mode == m,
                        onClick = { com.exemple.lecteuraudio.ui.SkinSettings.update { it.copy(mode = m) } },
                        label = { Text(m.label) },
                    )
                }
            }
        }
        SwitchRow(
            "Effet verre (style iOS 27)",
            "Panneaux translucides posés sur la pochette floutée du titre en cours.",
            glass.enabled,
        ) { v -> com.exemple.lecteuraudio.ui.GlassSettings.update { it.copy(enabled = v) } }
        Text("Transparence", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 4.dp))
        androidx.compose.material3.Slider(
            value = glass.tint,
            onValueChange = { v -> com.exemple.lecteuraudio.ui.GlassSettings.update { it.copy(tint = v) } },
            enabled = glass.enabled,
        )
        Row(Modifier.fillMaxWidth()) {
            Text("Ultra clair", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("Teinté", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // Bibliothèque
        val lib by LibrarySettings.state.collectAsStateWithLifecycle()
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text("BIBLIOTHÈQUE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        val dup = remember(tracks) { Duplicates.count(tracks) }
        SwitchRow(
            "Masquer les doublons",
            "Un même morceau présent dans plusieurs dossiers n'apparaît qu'une fois (même titre, même durée)." +
                if (dup > 0) " $dup doublon${if (dup > 1) "s" else ""} détecté${if (dup > 1) "s" else ""}." else "",
            lib.hideDuplicates,
        ) { v -> LibrarySettings.update { it.copy(hideDuplicates = v) } }
        SwitchRow(
            "Rescannage au démarrage",
            "À chaque ouverture, la bibliothèque est analysée en arrière-plan pour détecter les nouveaux fichiers.",
            lib.scanOnStart,
        ) { v -> LibrarySettings.update { it.copy(scanOnStart = v) } }
        SwitchRow(
            "Rescannage à la connexion d'un support",
            "Quand une clé USB ou une carte SD est branchée, la bibliothèque est mise à jour automatiquement.",
            lib.scanOnMount,
        ) { v -> LibrarySettings.update { it.copy(scanOnMount = v) } }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text("LECTURE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        SwitchRow(
            "Reprendre après un appel téléphonique",
            "Si un appel interrompt la lecture (audio ou vidéo), elle repart automatiquement à la fin de l'appel. Une pause faite par toi n'est jamais relancée.",
            lib.resumeAfterCall,
        ) { v -> LibrarySettings.update { it.copy(resumeAfterCall = v) } }

        // Marche arrière
        val revLog by com.exemple.lecteuraudio.audio.ReverseGear.log.collectAsStateWithLifecycle()
        val reversing by com.exemple.lecteuraudio.audio.ReverseGear.active.collectAsStateWithLifecycle()
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text("MARCHE ARRIÈRE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        SwitchRow(
            "Baisser le volume en marche arrière",
            "Le volume baisse de 12 dB dès que la marche arrière est détectée, puis remonte progressivement. S'applique à l'audio et à la vidéo.",
            lib.reduceInReverse,
        ) { v -> LibrarySettings.update { it.copy(reduceInReverse = v) } }
        OutlinedButton(onClick = { com.exemple.lecteuraudio.audio.ReverseGear.setManual(!com.exemple.lecteuraudio.audio.ReverseGear.isManual()) }) {
            Text(if (reversing) "ARRÊTER LA SIMULATION" else "SIMULER LA MARCHE ARRIÈRE")
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Android ne signale pas la marche arrière. Journal de diagnostic : enclenche la marche arrière, " +
                "puis reviens ici et montre-moi les lignes qui apparaissent à ce moment.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        if (revLog.isEmpty()) Text("Aucun événement enregistré.", style = MaterialTheme.typography.bodySmall)
        else {
            revLog.take(25).forEach { line -> Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
            OutlinedButton(onClick = { com.exemple.lecteuraudio.audio.ReverseGear.clearLog() }, modifier = Modifier.padding(top = 6.dp)) { Text("EFFACER") }
        }

        // Diagnostic des commandes du volant
        val keyLog by MediaKeys.log.collectAsStateWithLifecycle()
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text("COMMANDES DU VOLANT", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(6.dp))
        Text(
            "Suivant, précédent et lecture/pause sont reconnus sous toutes leurs formes (touches média, " +
                "touches de saut, avance rapide, commandes d'autoradio). Pour vérifier : lance un titre, " +
                "appuie sur les touches du volant, puis reviens ici : chaque commande reçue s'affiche ci-dessous.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        if (keyLog.isEmpty()) {
            Text("Aucune commande reçue pour l'instant.", style = MaterialTheme.typography.bodySmall)
        } else {
            keyLog.take(15).forEach { line ->
                Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
            OutlinedButton(onClick = { MediaKeys.clearLog() }, modifier = Modifier.padding(top = 6.dp)) { Text("EFFACER") }
        }

        status?.let {
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("TITRE EN COURS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            Text(describeNormalization(it))
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmClear) {
        ConfirmDialog("Effacer toutes les mesures ? Les titres seront ré-analysés à la prochaine écoute.",
            onDismiss = { confirmClear = false }) { LoudnessStore.clear() }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

fun formatLufs(v: Double): String = "${if (v < 0) "−" else ""}${kotlin.math.abs(v).roundToInt()} LUFS"

private fun fr(v: Double, decimals: Int = 1): String =
    "%.${decimals}f".format(v).replace('.', ',').replace("-", "−")

/** Texte décrivant le gain appliqué au titre en cours. */
fun describeNormalization(st: NormStatus): String {
    val d = st.decision
    return when (d.source) {
        GainSource.DISABLED -> "Normalisation désactivée"
        GainSource.PENDING -> "Analyse en cours… (volume d'origine en attendant)"
        else -> {
            val src = when (d.source) {
                GainSource.TAG_TRACK -> "tags du titre"
                GainSource.TAG_ALBUM -> "tags de l'album"
                GainSource.ANALYSIS_TRACK -> "analyse du titre"
                else -> "analyse de l'album"
            }
            val lufs = d.lufs?.takeIf { it.isFinite() }?.let { "${fr(it)} LUFS" } ?: "silence"
            val sign = if (d.gainDb > 0.05) "+" else ""
            val extra = when {
                d.cappedByPeak -> " · limité par la crête"
                d.cappedByMax -> " · gain maximal atteint"
                else -> ""
            }
            "$lufs → gain $sign${fr(d.gainDb)} dB ($src)$extra"
        }
    }
}
