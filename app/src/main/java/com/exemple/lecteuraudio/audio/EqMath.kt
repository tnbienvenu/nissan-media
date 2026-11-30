package com.exemple.lecteuraudio.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Calcul des filtres biquad (formules RBJ « Audio EQ Cookbook »).
 * Chaque filtre = [b0, b1, b2, a1, a2], déjà normalisé par a0.
 */
object EqMath {

    private const val BAND_Q = 1.41
    private const val BASS_FREQ = 100.0
    // Plateau des aigus à 5 kHz (au lieu de 10 kHz) : effet net sur la voix, les cymbales, la clarté
    private const val TREBLE_FREQ = 5_000.0

    private val IDENTITY = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 0.0)

    /** Toujours 12 filtres : 10 bandes + basses + aigus (identité si inutilisable). */
    fun buildFilters(s: EqualizerSettings.State, sampleRate: Int): List<DoubleArray> {
        val nyquistLimit = sampleRate * 0.45
        val list = ArrayList<DoubleArray>(12)
        EqualizerSettings.FREQUENCIES.forEachIndexed { i, f ->
            val g = s.bands.getOrElse(i) { 0f }.toDouble()
            list += if (f < nyquistLimit && g != 0.0) peaking(f.toDouble(), g, BAND_Q, sampleRate) else IDENTITY
        }
        list += if (s.bassDb != 0f) lowShelf(BASS_FREQ, s.bassDb.toDouble(), sampleRate) else IDENTITY
        list += if (s.trebleDb != 0f && TREBLE_FREQ < nyquistLimit)
            highShelf(TREBLE_FREQ, s.trebleDb.toDouble(), sampleRate) else IDENTITY
        return list
    }

    fun peaking(f: Double, gainDb: Double, q: Double, fs: Int): DoubleArray {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2 * PI * f / fs
        val alpha = sin(w0) / (2 * q)
        val c = cos(w0)
        return normalize(1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a)
    }

    fun lowShelf(f: Double, gainDb: Double, fs: Int): DoubleArray {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2 * PI * f / fs
        val c = cos(w0)
        val beta = 2 * sqrt(a) * sin(w0) / 2 * sqrt(2.0)
        return normalize(
            a * ((a + 1) - (a - 1) * c + beta),
            2 * a * ((a - 1) - (a + 1) * c),
            a * ((a + 1) - (a - 1) * c - beta),
            (a + 1) + (a - 1) * c + beta,
            -2 * ((a - 1) + (a + 1) * c),
            (a + 1) + (a - 1) * c - beta,
        )
    }

    fun highShelf(f: Double, gainDb: Double, fs: Int): DoubleArray {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2 * PI * f / fs
        val c = cos(w0)
        val beta = 2 * sqrt(a) * sin(w0) / 2 * sqrt(2.0)
        return normalize(
            a * ((a + 1) + (a - 1) * c + beta),
            -2 * a * ((a - 1) + (a + 1) * c),
            a * ((a + 1) + (a - 1) * c - beta),
            (a + 1) - (a - 1) * c + beta,
            2 * ((a - 1) - (a + 1) * c),
            (a + 1) - (a - 1) * c - beta,
        )
    }

    private fun normalize(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) =
        doubleArrayOf(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)

    /**
     * Gain maximal (dB) de l'ensemble des filtres, pondéré par le spectre moyen de la musique :
     * l'énergie musicale baisse d'environ 3 dB par octave au-dessus de 1 kHz, donc relever
     * fortement les aigus fait bien moins saturer que relever les basses.
     */
    fun peakGainDb(filters: List<DoubleArray>, fs: Int): Double {
        val fMax = kotlin.math.min(20_000.0, fs * 0.49)
        var peak = -1e9
        val n = 160
        for (i in 0..n) {
            val f = 20.0 * (fMax / 20.0).pow(i / n.toDouble())
            var db = 0.0
            for (c in filters) db += magnitudeDb(c, f, fs)
            db += musicWeightDb(f)
            if (db > peak) peak = db
        }
        return peak
    }

    /** Pondération spectrale moyenne de la musique (0 dB jusqu'à 1 kHz, puis −3 dB/octave). */
    private fun musicWeightDb(f: Double): Double =
        if (f <= 1000.0) 0.0 else -3.0 * kotlin.math.ln(f / 1000.0) / kotlin.math.ln(2.0)

    /**
     * Baisse de gain appliquée par l'anti-saturation automatique (0 si inutile ou désactivée).
     * Les rares crêtes restantes sont traitées par le limiteur True Peak.
     */
    fun headroomDb(s: EqualizerSettings.State, fs: Int): Double {
        if (!s.enabled || !s.autoHeadroom) return 0.0
        return kotlin.math.max(0.0, s.preampDb + peakGainDb(buildFilters(s, fs), fs))
    }

    /** Réponse en dB d'un filtre à la fréquence f (pour la courbe affichée). */
    fun magnitudeDb(c: DoubleArray, f: Double, fs: Int): Double {
        val w = 2 * PI * f / fs
        val c1 = cos(w); val s1 = sin(w); val c2 = cos(2 * w); val s2 = sin(2 * w)
        val nr = c[0] + c[1] * c1 + c[2] * c2
        val ni = -(c[1] * s1 + c[2] * s2)
        val dr = 1 + c[3] * c1 + c[4] * c2
        val di = -(c[3] * s1 + c[4] * s2)
        return 10 * log10((nr * nr + ni * ni) / (dr * dr + di * di))
    }
}
