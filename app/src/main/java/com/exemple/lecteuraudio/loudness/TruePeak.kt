package com.exemple.lecteuraudio.loudness

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Filtre d'interpolation ×4 (polyphase, 4 × 32 coefficients) pour l'estimation du True Peak,
 * selon le principe de l'ITU-R BS.1770-4, annexe 2 (suréchantillonnage ×4 puis valeur absolue).
 * Plus long que l'exemple de la norme (4 × 12) : précision nettement meilleure
 * dans l'extrême aigu (contenu proche de la fréquence de Nyquist, fichiers sans perte).
 *
 * Phase p : y = Σ coefs[p][k] · x[n − k], soit l'instant n − (HALF − 0,125) + p/4
 * (4 points répartis entre les échantillons n − HALF et n − HALF + 1).
 */
object TruePeakFilter {
    const val PHASES = 4
    const val TAPS = 32
    const val HALF = TAPS / 2

    val coefs: Array<DoubleArray> = design(beta = 9.0)

    /** Sinus cardinal fenêtré (Kaiser), chaque phase normalisée à un gain continu de 1. */
    fun design(beta: Double): Array<DoubleArray> {
        val n = PHASES * TAPS
        val center = (n - 1) / 2.0
        val i0Beta = besselI0(beta)
        val h = DoubleArray(n) { i ->
            val t = (i - center) / PHASES
            val sinc = if (t == 0.0) 1.0 else sin(PI * t) / (PI * t)
            val r = 2.0 * i / (n - 1) - 1.0
            sinc * besselI0(beta * sqrt(1.0 - r * r)) / i0Beta
        }
        return Array(PHASES) { p ->
            val c = DoubleArray(TAPS) { k -> h[p + PHASES * k] }
            val s = c.sum()
            for (k in c.indices) c[k] /= s
            c
        }
    }

    private fun besselI0(x: Double): Double {
        var sum = 1.0
        var term = 1.0
        val q = x * x / 4.0
        var k = 1
        while (true) {
            term *= q / (k.toDouble() * k)
            sum += term
            if (term < 1e-14 * sum) break
            k++
        }
        return sum
    }
}

/**
 * Détecteur de crête vraie (True Peak) multicanal.
 * À chaque trame poussée, renvoie le maximum absolu sur l'intervalle [n − HALF, n − HALF + 1] :
 * les deux échantillons et les 4 points interpolés entre eux, tous canaux confondus.
 */
class TruePeakDetector(private val channels: Int) {
    private val c = TruePeakFilter.coefs
    private val taps = TruePeakFilter.TAPS
    private val half = TruePeakFilter.HALF
    private val hist = DoubleArray(channels * taps * 2)
    private var pos = 0

    fun push(frame: DoubleArray): Double {
        pos = if (pos == 0) taps - 1 else pos - 1
        var peak = 0.0
        val c0 = c[0]; val c1 = c[1]; val c2 = c[2]; val c3 = c[3]
        for (ch in 0 until channels) {
            val base = ch * taps * 2
            val x = frame[ch]
            hist[base + pos] = x
            hist[base + pos + taps] = x
            val o = base + pos // hist[o + k] = x[n − k]
            val s5 = abs(hist[o + half - 1])
            val s6 = abs(hist[o + half])
            var m = if (s5 > s6) s5 else s6
            var a0 = 0.0; var a1 = 0.0; var a2 = 0.0; var a3 = 0.0
            for (k in 0 until taps) {
                val v = hist[o + k]
                a0 += c0[k] * v; a1 += c1[k] * v; a2 += c2[k] * v; a3 += c3[k] * v
            }
            var a = abs(a0); if (a > m) m = a
            a = abs(a1); if (a > m) m = a
            a = abs(a2); if (a > m) m = a
            a = abs(a3); if (a > m) m = a
            if (m > peak) peak = m
        }
        return peak
    }

    fun reset() {
        hist.fill(0.0)
        pos = 0
    }
}
