package com.exemple.lecteuraudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.exemple.lecteuraudio.audio.SpectrumTap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Analyseur de spectre : FFT de 2048 points sur le signal après égaliseur,
 * regroupé en bandes logarithmiques de 40 Hz à 16 kHz.
 */
class SpectrumAnalyzer(private val n: Int = 2048) {
    private val buf = FloatArray(n)
    private val re = DoubleArray(n)
    private val im = DoubleArray(n)
    private val window = DoubleArray(n) { 0.5 * (1 - cos(2 * PI * it / (n - 1))) }

    /** Remplit [out] avec des niveaux entre 0 et 1. */
    fun compute(out: FloatArray) {
        val sr = SpectrumTap.sampleRate
        // ~150 ms de décalage : ce que le traitement a d'avance sur le haut-parleur
        SpectrumTap.read(buf, (sr * 0.15).toInt())
        for (i in 0 until n) { re[i] = buf[i] * window[i]; im[i] = 0.0 }
        fft()

        val bars = out.size
        val fMin = 40.0
        val fMax = min(16_000.0, sr / 2.0)
        val half = n / 2
        for (b in 0 until bars) {
            val f0 = fMin * (fMax / fMin).pow(b / bars.toDouble())
            val f1 = fMin * (fMax / fMin).pow((b + 1) / bars.toDouble())
            val k0 = max(1, (f0 * n / sr).toInt()).coerceAtMost(half - 1)
            val k1 = max(k0 + 1, (f1 * n / sr).toInt()).coerceAtMost(half)
            var mag = 0.0
            for (k in k0 until k1) mag = max(mag, sqrt(re[k] * re[k] + im[k] * im[k]))
            // Une sinusoïde à pleine échelle avec fenêtre de Hann ≈ n/4
            val db = 20 * log10(mag / (n / 4.0) + 1e-9)
            out[b] = ((db + 60) / 60).toFloat().coerceIn(0f, 1f)
        }
    }

    private fun fft() {
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val wr = cos(ang); val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0; var ci = 0.0
                for (k in 0 until len / 2) {
                    val a = i + k; val b = a + len / 2
                    val tr = re[b] * cr - im[b] * ci
                    val ti = re[b] * ci + im[b] * cr
                    re[b] = re[a] - tr; im[b] = im[a] - ti
                    re[a] += tr; im[a] += ti
                    val ncr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }
}

@Composable
fun SpectrumVisualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    bars: Int = 36,
    colors: List<Color> = listOf(Color(0xFF8CC4FF), Color(0xFF2F8CFF), Color(0xFF0B3A73)),
    peakColor: Color = Color(0xFFC9CED6),
) {
    DisposableEffect(Unit) {
        SpectrumTap.enabled = true
        onDispose { SpectrumTap.enabled = false }
    }
    val analyzer = remember { SpectrumAnalyzer() }
    val target = remember(bars) { FloatArray(bars) }
    val levels = remember(bars) { FloatArray(bars) }
    val peaks = remember(bars) { FloatArray(bars) }
    var frame by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying, bars) {
        while (true) {
            withFrameNanos { }
            if (isPlaying) analyzer.compute(target) else target.fill(0f)
            for (i in 0 until bars) {
                // Montée rapide, descente douce, crête qui retombe lentement
                levels[i] = if (target[i] > levels[i]) levels[i] + (target[i] - levels[i]) * 0.6f
                            else levels[i] * 0.88f
                peaks[i] = if (levels[i] > peaks[i]) levels[i] else max(0f, peaks[i] - 0.008f)
            }
            frame++
        }
    }

    Canvas(modifier) {
        if (frame < 0) return@Canvas // lecture de « frame » : redessine à chaque image
        val gap = size.width / bars * 0.28f
        val w = size.width / bars - gap
        val brush = Brush.verticalGradient(
            colors,
            startY = 0f, endY = size.height,
        )
        for (i in 0 until bars) {
            val x = i * (w + gap) + gap / 2
            val h = max(2f, levels[i] * size.height)
            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 3, w / 3),
            )
            val py = size.height - peaks[i] * size.height
            drawRect(peakColor, Offset(x, py - 3f), Size(w, 3f))
        }
    }
}
