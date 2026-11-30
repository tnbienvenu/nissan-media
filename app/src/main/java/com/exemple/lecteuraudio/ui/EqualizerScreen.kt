package com.exemple.lecteuraudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.exemple.lecteuraudio.audio.EqMath
import com.exemple.lecteuraudio.audio.EqualizerSettings
import com.exemple.lecteuraudio.loudness.NormMode
import com.exemple.lecteuraudio.normalization.LoudnessSettings
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(onBack: () -> Unit) {
    val s by EqualizerSettings.state.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
            Text("ÉGALISEUR", style = SectionTitle, color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f))
            Text(if (s.enabled) "ACTIF" else "INACTIF", style = MaterialTheme.typography.labelSmall,
                color = if (s.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Switch(checked = s.enabled, onCheckedChange = { v -> EqualizerSettings.update { it.copy(enabled = v) } })
        }
        AccentLine()
        // Raccourci : normalisation du volume (aussi accessible depuis le lecteur vidéo)
        val norm by LoudnessSettings.state.collectAsStateWithLifecycle()
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("NORMALISATION DU VOLUME", style = MaterialTheme.typography.labelMedium)
                Text(
                    if (norm.enabled) "Cible ${formatLufs(norm.targetLufs)} · " +
                        (if (norm.mode == NormMode.TRACK) "par chanson" else "par album") + " · limiteur −1 dBTP"
                    else "Désactivée",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = norm.enabled, onCheckedChange = { v -> LoudnessSettings.update { it.copy(enabled = v) } })
        }
        Spacer(Modifier.height(4.dp))

        ResponseCurve(
            s,
            Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
        )
        Spacer(Modifier.height(12.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(EqualizerSettings.PRESETS.keys.toList()) { name ->
                FilterChip(
                    selected = s.presetName == name,
                    onClick = { EqualizerSettings.applyPreset(name) },
                    label = { Text(name.uppercase(), style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }
        if (s.presetName == "Personnalisé") {
            Text("PERSONNALISÉ", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(12.dp))

        // 10 bandes
        Row(Modifier.fillMaxWidth()) {
            EqualizerSettings.FREQUENCIES.forEachIndexed { i, f ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(formatDb(s.bands[i]), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    VerticalSlider(
                        value = s.bands[i],
                        onValueChange = { v -> EqualizerSettings.setBand(i, v) },
                        valueRange = -EqualizerSettings.MAX_DB..EqualizerSettings.MAX_DB,
                        enabled = s.enabled,
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                    )
                    Text(formatFreq(f), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        Knob("PRÉAMPLI", s.preampDb, s.enabled) { v -> EqualizerSettings.update { it.copy(preampDb = half(v)) } }
        Knob("BASSES", s.bassDb, s.enabled) { v -> EqualizerSettings.update { it.copy(bassDb = half(v)) } }
        Knob("AIGUS 5k", s.trebleDb, s.enabled) { v -> EqualizerSettings.update { it.copy(trebleDb = half(v)) } }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ANTI-SATURATION AUTO", style = MaterialTheme.typography.labelMedium)
                val comp = EqMath.headroomDb(s, 48000)
                Text(
                    when {
                        !s.autoHeadroom -> "Désactivé : baisse le préampli si le son sature."
                        comp < 0.05 -> "Aucune compensation nécessaire."
                        else -> "Volume abaissé de ${formatDb(-comp.toFloat())} dB pour éviter la distorsion."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = s.autoHeadroom,
                enabled = s.enabled,
                onCheckedChange = { v -> EqualizerSettings.update { it.copy(autoHeadroom = v) } },
            )
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { EqualizerSettings.reset() }) { Text("RÉINITIALISER") }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Knob(label: String, value: Float, enabled: Boolean, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(96.dp))
        Slider(
            value = value, onValueChange = onChange, enabled = enabled,
            valueRange = -EqualizerSettings.MAX_DB..EqualizerSettings.MAX_DB,
            modifier = Modifier.weight(1f),
        )
        Text("${formatDb(value)} dB", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(64.dp).padding(start = 8.dp))
    }
}

/** Courbe de réponse en fréquence, calculée avec les mêmes filtres que le moteur audio. */
@Composable
private fun ResponseCurve(s: EqualizerSettings.State, modifier: Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outline
    Canvas(modifier.padding(vertical = 8.dp)) {
        val range = 18f
        fun yFor(db: Float) = size.height / 2 - db / (2 * range) * size.height

        listOf(-12f, -6f, 0f, 6f, 12f).forEach { db ->
            drawLine(grid.copy(alpha = if (db == 0f) 0.9f else 0.4f), Offset(0f, yFor(db)), Offset(size.width, yFor(db)), 1f)
        }
        listOf(100.0, 1000.0, 10000.0).forEach { f ->
            val x = (kotlin.math.log10(f / 20.0) / 3.0).toFloat() * size.width
            drawLine(grid.copy(alpha = 0.4f), Offset(x, 0f), Offset(x, size.height), 1f)
        }

        val fs = 48000
        val filters = if (s.enabled) EqMath.buildFilters(s, fs) else emptyList()
        val pre = if (s.enabled) s.preampDb else 0f
        val path = Path()
        val fill = Path()
        val n = 120
        for (i in 0..n) {
            val f = 20.0 * 1000.0.pow(i / n.toDouble())
            val db = pre + filters.sumOf { EqMath.magnitudeDb(it, f, fs) }.toFloat()
            val x = i / n.toFloat() * size.width
            val y = yFor(db.coerceIn(-range, range))
            if (i == 0) { path.moveTo(x, y); fill.moveTo(x, size.height / 2); fill.lineTo(x, y) }
            else { path.lineTo(x, y); fill.lineTo(x, y) }
        }
        fill.lineTo(size.width, size.height / 2)
        fill.close()
        drawPath(fill, Brush.verticalGradient(listOf(line.copy(alpha = 0.35f), line.copy(alpha = 0f))))
        drawPath(path, line, style = Stroke(width = 3.dp.toPx()))
    }
}

private fun half(v: Float) = (v * 2f).roundToInt() / 2f

private fun formatDb(v: Float): String {
    val r = half(v)
    val txt = if (r % 1f == 0f) r.toInt().toString() else r.toString().replace('.', ',')
    return if (r > 0) "+$txt" else txt
}

private fun formatFreq(f: Float): String =
    if (f < 1000f) f.toInt().toString() else "${(f / 1000f).toInt()}k"
