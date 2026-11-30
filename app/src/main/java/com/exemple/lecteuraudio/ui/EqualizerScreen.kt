package com.exemple.lecteuraudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.exemple.lecteuraudio.audio.EqMath
import com.exemple.lecteuraudio.audio.EqualizerSettings
import com.exemple.lecteuraudio.audio.SoundSettings
import com.exemple.lecteuraudio.loudness.NormMode
import com.exemple.lecteuraudio.normalization.LoudnessSettings
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private val GREEN = Color(0xFF2EE88A)
private val TEAL = Color(0xFF2EE8D0)
private val AMBER = Color(0xFFFFC21A)

/** Écran Son : trois onglets (Égaliseur, Tonalité, Réverbération). */
@Composable
fun EqualizerScreen(onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // Couleur de texte claire imposée : aucun libellé ne doit sortir noir sur fond noir
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour", tint = MaterialTheme.colorScheme.onBackground)
            }
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp),
            ) {
                TabIcon(Icons.Rounded.Tune, "Égaliseur", tab == 0, Modifier.weight(1f)) { tab = 0 }
                TabIcon(Icons.Rounded.Speed, "Tonalité", tab == 1, Modifier.weight(1f)) { tab = 1 }
                TabIcon(Icons.Rounded.SurroundSound, "Réverb", tab == 2, Modifier.weight(1f)) { tab = 2 }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> EqualizerTab()
                1 -> ToneTab()
                else -> ReverbTab()
            }
        }
    }
    }
}

@Composable
private fun TabIcon(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(22.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.5.sp),
            maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------------------------------------
// Onglet 1 : égaliseur
// ---------------------------------------------------------------------------------------------

@Composable
private fun EqualizerTab() {
    val s by EqualizerSettings.state.collectAsStateWithLifecycle()
    val norm by LoudnessSettings.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ÉGALISEUR", style = SectionTitle, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
            Text(if (s.enabled) "ACTIF" else "INACTIF", style = MaterialTheme.typography.labelSmall,
                color = if (s.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Switch(checked = s.enabled, onCheckedChange = { v -> EqualizerSettings.update { it.copy(enabled = v) } })
        }
        // Raccourci : normalisation du volume (aussi accessible depuis le lecteur vidéo)
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("NORMALISATION DU VOLUME", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    if (norm.enabled) "Cible ${formatLufs(norm.targetLufs)} · " +
                        (if (norm.mode == NormMode.TRACK) "par chanson" else "par album") + " · limiteur −1 dBTP"
                    else "Désactivée",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = norm.enabled, onCheckedChange = { v -> LoudnessSettings.update { it.copy(enabled = v) } })
        }

        // Préampli + 10 bandes
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(
                Modifier.width(52.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                EqBar(
                    value = s.preampDb, enabled = s.enabled,
                    onValueChange = { v -> EqualizerSettings.update { it.copy(preampDb = half(v)) } },
                    valueRange = -EqualizerSettings.MAX_DB..EqualizerSettings.MAX_DB,
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                )
                Text("PRÉ", style = BandLabel, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, softWrap = false)
                Text(frShort(s.preampDb), style = BandLabel, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.width(4.dp))
            EqualizerSettings.FREQUENCIES.forEachIndexed { i, f ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    EqBar(
                        value = s.bands[i], enabled = s.enabled,
                        onValueChange = { v -> EqualizerSettings.setBand(i, v) },
                        valueRange = -EqualizerSettings.MAX_DB..EqualizerSettings.MAX_DB,
                        modifier = Modifier.fillMaxWidth().height(272.dp),
                    )
                    Text(formatFreq(f), style = BandLabel, color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                    Text(frShort(s.bands[i]), style = BandLabel,
                        color = if (s.enabled && abs(s.bands[i]) >= 0.05f) eqColor(s.bands[i] / EqualizerSettings.MAX_DB)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        ResponseCurve(
            s,
            Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(EqualizerSettings.PRESETS.keys.toList()) { name ->
                FilterChip(
                    selected = s.presetName == name,
                    onClick = { EqualizerSettings.applyPreset(name) },
                    label = { Text(name.uppercase(), style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White,
                    ),
                )
            }
        }

        // Tonalité : boutons rotatifs
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(
                "Basses", "${fr1(s.bassDb)} dB", toNorm(s.bassDb), { n -> EqualizerSettings.update { it.copy(bassDb = half(fromNorm(n))) } },
                color = GREEN, bipolar = true, enabled = s.enabled, size = 110.dp,
            )
            RotaryKnob(
                "Aigus", "${fr1(s.trebleDb)} dB", toNorm(s.trebleDb), { n -> EqualizerSettings.update { it.copy(trebleDb = half(fromNorm(n))) } },
                color = TEAL, bipolar = true, enabled = s.enabled, size = 110.dp,
            )
        }
        Text("Double appui sur un bouton : retour à zéro.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp).align(Alignment.CenterHorizontally))

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ANTI-SATURATION AUTO", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                val comp = EqMath.headroomDb(s, 48000)
                Text(
                    when {
                        !s.autoHeadroom -> "Désactivé : baisse le préampli si le son sature."
                        comp < 0.05 -> "Aucune compensation nécessaire."
                        else -> "Volume abaissé de ${fr1(-comp.toFloat())} dB pour éviter la distorsion."
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = s.autoHeadroom, enabled = s.enabled,
                onCheckedChange = { v -> EqualizerSettings.update { it.copy(autoHeadroom = v) } })
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { EqualizerSettings.reset() }) { Text("RÉINITIALISER") }
        Spacer(Modifier.height(24.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// Onglet 2 : balance, stéréo, tempo, volume
// ---------------------------------------------------------------------------------------------

@Composable
private fun ToneTab() {
    val s by SoundSettings.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("TONALITÉ ET LECTURE", style = SectionTitle, color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(
                "Balance", balanceText(s.balance), (s.balance + 1f) / 2f,
                { n -> SoundSettings.update { it.copy(balance = snap(n * 2f - 1f, 0f, 0.03f)) } },
                bipolar = true, size = 120.dp,
            )
            RotaryKnob(
                "Stéréo", if (s.mono) "Mono" else "${(s.width * 100).roundToInt()} %", s.width / 2f,
                { n -> SoundSettings.update { it.copy(width = snap(n * 2f, 1f, 0.04f)) } },
                color = GREEN, bipolar = true, size = 120.dp, enabled = !s.mono,
            )
        }
        Spacer(Modifier.height(8.dp))
        FilterChip(
            selected = s.mono, onClick = { SoundSettings.update { it.copy(mono = !it.mono) } },
            label = { Text("MONO") },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White),
        )

        Spacer(Modifier.height(20.dp))
        Text("Tempo", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { SoundSettings.update { it.copy(tempo = (it.tempo - 0.05f).coerceIn(0.5f, 2f)) } }) {
                Icon(Icons.Rounded.Remove, "Plus lent")
            }
            Spacer(Modifier.width(16.dp))
            RotaryKnob(
                "Vitesse", "${"%.2f".format(s.tempo).replace('.', ',')}×", tempoToNorm(s.tempo),
                { n -> SoundSettings.update { it.copy(tempo = snap(normToTempo(n), 1f, 0.03f)) } },
                color = MaterialTheme.colorScheme.primary, bipolar = true, size = 120.dp,
            )
            Spacer(Modifier.width(16.dp))
            FilledTonalIconButton(onClick = { SoundSettings.update { it.copy(tempo = (it.tempo + 0.05f).coerceIn(0.5f, 2f)) } }) {
                Icon(Icons.Rounded.Add, "Plus rapide")
            }
        }
        Text("La hauteur des voix est conservée. S'applique à la musique.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        Spacer(Modifier.height(20.dp))
        RotaryKnob(
            "Volume du lecteur", "${(s.volume * 100).roundToInt()} %", s.volume,
            { n -> SoundSettings.update { it.copy(volume = n) } },
            color = AMBER, size = 150.dp, defaultValue = 1f,
        )
        Text("Utile quand le volume du téléphone ou du boîtier est bloqué.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))

        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { SoundSettings.resetTone() }) { Text("RÉINITIALISER") }
        Spacer(Modifier.height(24.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// Onglet 3 : réverbération
// ---------------------------------------------------------------------------------------------

@Composable
private fun ReverbTab() {
    val s by SoundSettings.state.collectAsStateWithLifecycle()
    val on = s.reverbEnabled
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("RÉVERBÉRATION", style = SectionTitle, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = { v -> SoundSettings.update { it.copy(reverbEnabled = v) } })
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SoundSettings.REVERB_PRESETS.keys.toList()) { name ->
                FilterChip(
                    selected = on && s.reverbPreset == name,
                    onClick = { SoundSettings.applyReverbPreset(name) },
                    label = { Text(name.uppercase(), style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White),
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        fun custom(t: (SoundSettings.State) -> SoundSettings.State) = SoundSettings.update { t(it).copy(reverbPreset = "Personnalisé") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob("Mix", "${(s.reverbMix * 100).roundToInt()} %", s.reverbMix, { n -> custom { it.copy(reverbMix = n) } },
                enabled = on, defaultValue = 0.25f)
            RotaryKnob("Taille", "${(s.reverbSize * 100).roundToInt()} %", s.reverbSize, { n -> custom { it.copy(reverbSize = n) } },
                enabled = on, color = GREEN, defaultValue = 0.5f)
            RotaryKnob("Amorti", "${(s.reverbDamping * 100).roundToInt()} %", s.reverbDamping, { n -> custom { it.copy(reverbDamping = n) } },
                enabled = on, color = TEAL, defaultValue = 0.5f)
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob("Pré-retard", "${s.reverbPreDelayMs.roundToInt()} ms", s.reverbPreDelayMs / 200f,
                { n -> custom { it.copy(reverbPreDelayMs = n * 200f) } }, enabled = on, color = AMBER, defaultValue = 0.1f)
            RotaryKnob("Largeur", "${(s.reverbWidth * 100).roundToInt()} %", s.reverbWidth, { n -> custom { it.copy(reverbWidth = n) } },
                enabled = on, defaultValue = 1f)
        }
        Text(
            "Mix : quantité de réverbération · Taille : dimension de la pièce · Amorti : douceur des aigus réfléchis · " +
                "Pré-retard : délai avant les premiers échos.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
        )
        OutlinedButton(onClick = { SoundSettings.resetReverb() }) { Text("RÉINITIALISER") }
        Spacer(Modifier.height(24.dp))
    }
}

// ---------------------------------------------------------------------------------------------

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
        drawPath(fill, Brush.verticalGradient(listOf(line.copy(alpha = 0.25f), line.copy(alpha = 0f))))
        // Courbe colorée selon le gain (vert à 0 dB, jaune puis rouge en hausse, cyan puis bleu en baisse)
        var prev: Offset? = null
        for (i in 0..n) {
            val f = 20.0 * 1000.0.pow(i / n.toDouble())
            val db = pre + filters.sumOf { EqMath.magnitudeDb(it, f, fs) }.toFloat()
            val p = Offset(i / n.toFloat() * size.width, yFor(db.coerceIn(-range, range)))
            prev?.let { drawLine(eqColor(db / EqualizerSettings.MAX_DB), it, p, 3.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round) }
            prev = p
        }
    }
}

private fun half(v: Float) = (v * 2f).roundToInt() / 2f

private fun toNorm(db: Float) = (db + EqualizerSettings.MAX_DB) / (2 * EqualizerSettings.MAX_DB)
private fun fromNorm(n: Float) = n * 2 * EqualizerSettings.MAX_DB - EqualizerSettings.MAX_DB

/** Tempo 0,5× → 2× sur une échelle logarithmique (1× au milieu). */
private fun tempoToNorm(t: Float) = (ln(t / 0.5f) / ln(4f)).coerceIn(0f, 1f)
private fun normToTempo(n: Float) = (0.5f * 4f.pow(n)).coerceIn(0.5f, 2f)

/** Aimante la valeur sur [target] quand elle en est proche. */
private fun snap(v: Float, target: Float, tol: Float) = if (abs(v - target) < tol) target else v

private fun fr1(v: Float): String {
    val t = "%.1f".format(v).replace('.', ',')
    return if (v > 0.04f) "+$t" else t.replace("-", "−")
}

private fun balanceText(b: Float): String = when {
    abs(b) < 0.01f -> "Centre"
    b < 0 -> "Gauche ${(-b * 100).roundToInt()} %"
    else -> "Droite ${(b * 100).roundToInt()} %"
}

/** Petits libellés des bandes : tiennent sur une ligne même sur un écran étroit. */
private val BandLabel = TextStyle(fontSize = 10.sp, letterSpacing = 0.sp)

/** Valeur courte : « +12 », « +6,5 », « 0 », « −3 ». */
private fun frShort(v: Float): String {
    if (abs(v) < 0.05f) return "0"
    val t = if (abs(v - v.roundToInt()) < 0.05f) v.roundToInt().toString() else "%.1f".format(v).replace('.', ',')
    return if (v > 0) "+$t" else t.replace("-", "−")
}

private fun formatFreq(f: Float): String =
    if (f < 1000f) f.toInt().toString() else "${(f / 1000f).toInt()}k"
