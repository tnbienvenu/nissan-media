package com.exemple.lecteuraudio.loudness

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Générateurs de signaux et mesure de référence indépendante, pour les tests. */
object TestSignals {

    fun db(lin: Double) = 20 * log10(lin)
    fun lin(db: Double) = 10.0.pow(db / 20.0)

    /** Sinus entrelacé sur [channels] canaux. */
    fun sine(freq: Double, dbfs: Double, seconds: Double, fs: Int, channels: Int, phase: Double = 0.0, fadeMs: Double = 0.0): FloatArray {
        val n = (seconds * fs).toInt()
        val a = lin(dbfs)
        val fade = (fadeMs * fs / 1000).toInt()
        val out = FloatArray(n * channels)
        for (i in 0 until n) {
            val env = if (fade > 0) minOf(1.0, i.toDouble() / fade, (n - 1 - i).toDouble() / fade) else 1.0
            val v = (a * env * sin(2 * PI * freq * i / fs + phase)).toFloat()
            for (c in 0 until channels) out[i * channels + c] = v
        }
        return out
    }

    fun concat(vararg parts: FloatArray): FloatArray {
        val out = FloatArray(parts.sumOf { it.size })
        var p = 0
        for (x in parts) { x.copyInto(out, p); p += x.size }
        return out
    }

    /** Passe-bas FIR (sinus cardinal fenêtré, 63 coefficients) : bande limitée comme un enregistrement réel. */
    fun lowpass(x: DoubleArray, cutoffHz: Double, fs: Int): DoubleArray {
        val taps = 63
        val fc = cutoffHz / fs
        val h = DoubleArray(taps) { i ->
            val m = i - (taps - 1) / 2.0
            val sinc = if (m == 0.0) 2 * fc else sin(2 * PI * fc * m) / (PI * m)
            sinc * (0.42 - 0.5 * kotlin.math.cos(2 * PI * i / (taps - 1)) + 0.08 * kotlin.math.cos(4 * PI * i / (taps - 1)))
        }
        val out = DoubleArray(x.size)
        for (i in x.indices) { var acc = 0.0; for (k in 0 until taps) { val j = i - k; if (j >= 0) acc += h[k] * x[j] }; out[i] = acc }
        return out
    }

    /**
     * Signal « musical » stéréo : notes harmoniques, percussions et bruit rose,
     * avec dynamique (passages calmes et forts). Normalisé à une crête échantillon de [peakDbfs].
     * Le tout est limité en bande à [bandLimitHz] (≈ 20 kHz pour un fichier sans perte,
     * 16 kHz pour un MP3/AAC), comme tout enregistrement réel ; 0 = pas de limitation (cas synthétique).
     */
    fun music(seconds: Double, fs: Int, seed: Int = 1, peakDbfs: Double = -1.0, bandLimitHz: Double = 20000.0): FloatArray {
        val n = (seconds * fs).toInt()
        val r = Random(seed)
        val l = DoubleArray(n)
        val rr = DoubleArray(n)
        // Notes
        var t = 0
        while (t < n) {
            val len = (fs * (0.15 + r.nextDouble() * 0.6)).toInt()
            val f0 = 80.0 * 2.0.pow(r.nextInt(36) / 12.0)
            val amp = 0.1 + r.nextDouble() * 0.5
            val pan = r.nextDouble()
            for (i in 0 until len) {
                if (t + i >= n) break
                val env = (1 - i.toDouble() / len).pow(2)
                var v = 0.0
                for (h in 1..6) v += sin(2 * PI * f0 * h * (t + i) / fs) / h
                v *= amp * env
                l[t + i] += v * (1 - pan); rr[t + i] += v * pan
            }
            t += (len * (0.3 + r.nextDouble() * 0.7)).toInt()
        }
        // Percussions (transitoires brefs)
        var k = 0
        while (k < n) {
            val len = fs / 20
            for (i in 0 until len) {
                if (k + i >= n) break
                val v = (r.nextDouble() * 2 - 1) * (1 - i.toDouble() / len).pow(6) * 0.9
                l[k + i] += v; rr[k + i] += v
            }
            k += fs / 2
        }
        // Bruit rose léger (filtre de Paul Kellet simplifié)
        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
        for (i in 0 until n) {
            val w = r.nextDouble() * 2 - 1
            b0 = 0.99765 * b0 + w * 0.0990460
            b1 = 0.96300 * b1 + w * 0.2965164
            b2 = 0.57000 * b2 + w * 1.0526913
            val p = (b0 + b1 + b2 + w * 0.1848) * 0.02
            l[i] += p; rr[i] += p * 0.9
        }
        // Dynamique : section calme au milieu (transitions de 20 ms)
        val ramp = fs / 50
        val a0 = (0.4 * n).toInt(); val a1 = (0.6 * n).toInt()
        for (i in 0 until n) {
            val g = when {
                i < a0 - ramp || i > a1 + ramp -> 1.0
                i in a0..a1 -> 0.25
                i < a0 -> 1.0 - 0.75 * (i - (a0 - ramp)).toDouble() / ramp
                else -> 0.25 + 0.75 * (i - a1).toDouble() / ramp
            }
            l[i] *= g; rr[i] *= g
        }
        if (bandLimitHz > 0) {
            val fl = lowpass(l, bandLimitHz, fs); fl.copyInto(l)
            val fr = lowpass(rr, bandLimitHz, fs); fr.copyInto(rr)
        }
        var peak = 1e-12
        for (i in 0 until n) peak = maxOf(peak, abs(l[i]), abs(rr[i]))
        val s = lin(peakDbfs) / peak
        val out = FloatArray(n * 2)
        for (i in 0 until n) { out[2 * i] = (l[i] * s).toFloat(); out[2 * i + 1] = (rr[i] * s).toFloat() }
        return out
    }

    /** Master « très compressé » : signal musical poussé puis écrêté → nombreuses crêtes inter-échantillons. */
    fun loudMaster(seconds: Double, fs: Int): FloatArray {
        val m = music(seconds, fs, seed = 7, peakDbfs = 0.0)
        for (i in m.indices) {
            val v = m[i] * 4.0f // +12 dB
            m[i] = v.coerceIn(-0.999f, 0.999f)
        }
        return m
    }

    fun meter(samples: FloatArray, fs: Int, channels: Int): LoudnessResult {
        val m = LoudnessMeter(fs, channels)
        m.process(samples, 0, samples.size / channels)
        return m.result()
    }

    /**
     * Crête vraie de référence, indépendante du filtre testé :
     * suréchantillonnage ×16 par sinus cardinal fenêtré très long (16 × 96 coefficients),
     * proche d'une reconstruction idéale.
     */
    fun referenceTruePeak(x: DoubleArray, channels: Int): Double {
        val up = 16
        val taps = 96
        val len = up * taps
        val center = (len - 1) / 2.0
        val beta = 12.0
        fun i0(v: Double): Double { var s = 1.0; var t = 1.0; var k = 1; val q = v * v / 4; while (t > 1e-15 * s) { t *= q / (k.toDouble() * k); s += t; k++ }; return s }
        val h = DoubleArray(len) { i ->
            val tt = (i - center) / up
            val sinc = if (abs(tt) < 1e-12) 1.0 else sin(PI * tt) / (PI * tt)
            val r = 2.0 * i / (len - 1) - 1.0
            sinc * i0(beta * sqrt(1 - r * r)) / i0(beta)
        }
        val phases = Array(up) { p -> DoubleArray(taps) { k -> h[p + up * k] }.let { c -> val s = c.sum(); DoubleArray(taps) { c[it] / s } } }
        val frames = x.size / channels
        var peak = 0.0
        for (ch in 0 until channels) {
            for (nn in 0 until frames) {
                val a = abs(x[nn * channels + ch]); if (a > peak) peak = a
                for (p in 0 until up) {
                    var acc = 0.0
                    for (k in 0 until taps) {
                        val idx = nn - k
                        if (idx >= 0) acc += phases[p][k] * x[idx * channels + ch]
                    }
                    val v = abs(acc); if (v > peak) peak = v
                }
            }
        }
        return peak
    }

    fun report(name: String, value: String) = println("RAPPORT | $name | $value")
}
