package com.exemple.lecteuraudio.loudness

import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Limiteur True Peak à anticipation (look-ahead).
 *
 * - Détection : crête vraie par suréchantillonnage ×4 ([TruePeakDetector]).
 * - Anticipation de 1,5 ms : le gain commence à baisser avant la crête,
 *   sans écrêtage ni distorsion audible.
 * - Lissage de l'attaque par moyenne glissante, relâchement exponentiel (150 ms).
 * - Marge de sécurité de 0,3 dB sous le plafond : couvre l'imprécision de toute mesure ×4
 *   sur le contenu très aigu (proche de Nyquist). Crête vraie en sortie ≤ plafond.
 * - Si le signal reste sous le plafond, il ressort à l'identique (simplement retardé).
 *
 * Traitement trame par trame, en place, en double précision.
 */
class TruePeakLimiter(
    private val channels: Int,
    sampleRate: Int,
    lookaheadMs: Double = 1.5,
    releaseMs: Double = 150.0,
) {
    private val l = max(2, (sampleRate * lookaheadMs / 1000.0).roundToInt())
    private val window = l + 1

    companion object {
        /** Marge interne sous le plafond (dB). */
        const val SAFETY_MARGIN_DB = 0.3
        private val MARGIN = Math.pow(10.0, -SAFETY_MARGIN_DB / 20.0)
    }

    /** Retard introduit (en trames). */
    val latencyFrames = l + TruePeakFilter.HALF - 1

    /** Plafond linéaire (1,0 = 0 dBTP). Une valeur très grande désactive le limiteur. */
    var ceiling = 1.0

    private val detector = TruePeakDetector(channels)

    // Minimum glissant (file monotone) sur [n − window + 1, n]
    private val cap = window + 1
    private val dqVal = DoubleArray(cap)
    private val dqIdx = LongArray(cap)
    private var dqHead = 0
    private var dqSize = 0

    // Moyenne glissante sur l trames
    private val box = DoubleArray(l) { 1.0 }
    private var boxPos = 0
    private var boxSum = l.toDouble()
    private var sinceRecompute = 0

    private var gain = 1.0
    private val releaseCoef = 1.0 - exp(-1.0 / (releaseMs / 1000.0 * sampleRate))

    private val delay = DoubleArray((latencyFrames + 1) * channels)
    private var dPos = 0
    private var n = 0L

    /** Statistiques (pour les tests et l'affichage). */
    var framesLimited = 0L
        private set
    var maxGainReductionDb = 0.0
        private set
    val currentGain: Double get() = gain

    fun process(frame: DoubleArray) {
        // 1. Gain requis pour la crête qui vient d'entrer
        val tp = detector.push(frame)
        val threshold = ceiling * MARGIN
        val req = if (tp > threshold) threshold / tp else 1.0

        // 2. Minimum glissant
        while (dqSize > 0) {
            val back = (dqHead + dqSize - 1) % cap
            if (dqVal[back] >= req) dqSize-- else break
        }
        val tail = (dqHead + dqSize) % cap
        dqVal[tail] = req
        dqIdx[tail] = n
        dqSize++
        while (dqIdx[dqHead] <= n - window) {
            dqHead = (dqHead + 1) % cap
            dqSize--
        }
        val minHold = dqVal[dqHead]

        // 3. Moyenne glissante (attaque douce, toujours ≤ au gain requis au bon instant)
        boxSum += minHold - box[boxPos]
        box[boxPos] = minHold
        boxPos = if (boxPos + 1 == l) 0 else boxPos + 1
        if (++sinceRecompute >= 65536) { boxSum = box.sum(); sinceRecompute = 0 }
        val smoothed = if (boxSum >= l) 1.0 else boxSum / l

        // 4. Relâchement progressif
        val released = gain + (1.0 - gain) * releaseCoef
        gain = if (smoothed < released) smoothed else released
        if (gain < 0.99999) {
            framesLimited++
            val gr = -20.0 * log10(gain)
            if (gr > maxGainReductionDb) maxGainReductionDb = gr
        }

        // 5. Ligne à retard : on applique le gain à l'échantillon d'il y a latencyFrames trames
        val wBase = dPos * channels
        val readPos = if (dPos + 1 > latencyFrames) 0 else dPos + 1
        val rBase = readPos * channels
        val lim = ceiling
        for (ch in 0 until channels) {
            delay[wBase + ch] = frame[ch]
            var y = delay[rBase + ch] * gain
            if (y > lim) y = lim else if (y < -lim) y = -lim
            frame[ch] = y
        }
        dPos = readPos
        n++
    }

    fun reset() {
        detector.reset()
        dqHead = 0
        dqSize = 0
        box.fill(1.0)
        boxPos = 0
        boxSum = l.toDouble()
        gain = 1.0
        delay.fill(0.0)
        dPos = 0
        n = 0
    }

    fun resetStats() {
        framesLimited = 0
        maxGainReductionDb = 0.0
    }
}
