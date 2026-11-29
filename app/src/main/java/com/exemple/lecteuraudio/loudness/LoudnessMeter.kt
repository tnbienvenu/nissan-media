package com.exemple.lecteuraudio.loudness

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

/** Résultat d'une analyse de sonie (ITU-R BS.1770-4 / EBU R128). */
class LoudnessResult(
    /** Sonie intégrée en LUFS (−∞ si silence ou durée < 400 ms). */
    val integratedLufs: Double,
    /** Crête vraie en dBTP. */
    val truePeakDbtp: Double,
    /** Crête échantillon en dBFS. */
    val samplePeakDbfs: Double,
    val durationSec: Double,
    /** Histogramme des blocs de 400 ms, pour le calcul de la sonie d'album. */
    val histogram: IntArray,
)

/** Filtre de pondération K (BS.1770) pour toute fréquence d'échantillonnage. */
object KWeighting {
    /** [b0, b1, b2, a1, a2] du pré-filtre puis du filtre RLB (passe-haut). */
    fun coefficients(fs: Int): DoubleArray {
        // Étage 1 : plateau haut (effet acoustique de la tête)
        var f0 = 1681.974450955533
        val g = 3.999843853973347
        var q = 0.7071752369554196
        var k = tan(PI * f0 / fs)
        val vh = 10.0.pow(g / 20.0)
        val vb = vh.pow(0.4996667741545416)
        var a0 = 1.0 + k / q + k * k
        val pb0 = (vh + vb * k / q + k * k) / a0
        val pb1 = 2.0 * (k * k - vh) / a0
        val pb2 = (vh - vb * k / q + k * k) / a0
        val pa1 = 2.0 * (k * k - 1.0) / a0
        val pa2 = (1.0 - k / q + k * k) / a0
        // Étage 2 : passe-haut RLB
        f0 = 38.13547087602444
        q = 0.5003270373238773
        k = tan(PI * f0 / fs)
        a0 = 1.0 + k / q + k * k
        val ra1 = 2.0 * (k * k - 1.0) / a0
        val ra2 = (1.0 - k / q + k * k) / a0
        return doubleArrayOf(pb0, pb1, pb2, pa1, pa2, 1.0, -2.0, 1.0, ra1, ra2)
    }
}

/** Pondération des canaux (BS.1770) ; mono compté en double mono, comme à l'écoute sur deux enceintes. */
fun channelWeights(channels: Int): DoubleArray = when (channels) {
    1 -> doubleArrayOf(2.0)
    2 -> doubleArrayOf(1.0, 1.0)
    3 -> doubleArrayOf(1.0, 1.0, 1.0)
    4 -> doubleArrayOf(1.0, 1.0, 1.41, 1.41)
    5 -> doubleArrayOf(1.0, 1.0, 1.0, 1.41, 1.41)
    6 -> doubleArrayOf(1.0, 1.0, 1.0, 0.0, 1.41, 1.41)              // 5.1 : L R C LFE Ls Rs
    8 -> doubleArrayOf(1.0, 1.0, 1.0, 0.0, 1.41, 1.41, 1.41, 1.41)  // 7.1
    else -> DoubleArray(channels) { if (channels >= 6 && it == 3) 0.0 else 1.0 }
}

/** Seuils de déclenchement (gating) de la BS.1770-4. */
object Gating {
    const val ABSOLUTE_LUFS = -70.0
    const val RELATIVE_LU = -10.0

    fun loudness(energy: Double): Double =
        if (energy <= 0.0) Double.NEGATIVE_INFINITY else -0.691 + 10.0 * log10(energy)

    fun energy(lufs: Double): Double = 10.0.pow((lufs + 0.691) / 10.0)

    /** Sonie intégrée à partir des énergies pondérées des blocs de 400 ms. */
    fun integrated(energies: DoubleArray, count: Int): Double {
        val absE = energy(ABSOLUTE_LUFS)
        var sum = 0.0
        var n = 0
        for (i in 0 until count) if (energies[i] > absE) { sum += energies[i]; n++ }
        if (n == 0) return Double.NEGATIVE_INFINITY
        val relE = energy(loudness(sum / n) + RELATIVE_LU)
        sum = 0.0
        n = 0
        for (i in 0 until count) {
            val e = energies[i]
            if (e > absE && e > relE) { sum += e; n++ }
        }
        return if (n == 0) Double.NEGATIVE_INFINITY else loudness(sum / n)
    }
}

/**
 * Histogramme des sonies de blocs (pas de 0,1 LU, de −70 à +10 LUFS).
 * Il permet de calculer la sonie d'un album entier (gating sur l'ensemble des blocs)
 * sans conserver tous les blocs de chaque piste. Erreur < 0,05 LU.
 */
object LoudnessHistogram {
    const val MIN = -70.0
    const val STEP = 0.1
    const val BINS = 800

    fun index(lufs: Double): Int = ((lufs - MIN) / STEP).toInt().coerceIn(0, BINS - 1)
    fun center(i: Int): Double = MIN + (i + 0.5) * STEP

    private val centerEnergy = DoubleArray(BINS) { Gating.energy(center(it)) }

    fun fromEnergies(energies: DoubleArray, count: Int): IntArray {
        val h = IntArray(BINS)
        val absE = Gating.energy(MIN)
        for (i in 0 until count) {
            val e = energies[i]
            if (e > absE) h[index(Gating.loudness(e))]++
        }
        return h
    }

    fun integrated(h: IntArray): Double {
        var sum = 0.0
        var n = 0L
        for (i in 0 until BINS) if (h[i] > 0) { sum += centerEnergy[i] * h[i]; n += h[i] }
        if (n == 0L) return Double.NEGATIVE_INFINITY
        val rel = Gating.loudness(sum / n) + Gating.RELATIVE_LU
        sum = 0.0
        n = 0
        for (i in 0 until BINS) if (h[i] > 0 && center(i) > rel) { sum += centerEnergy[i] * h[i]; n += h[i] }
        return if (n == 0L) Double.NEGATIVE_INFINITY else Gating.loudness(sum / n)
    }

    fun sum(hs: List<IntArray>): IntArray {
        val out = IntArray(BINS)
        for (h in hs) for (i in 0 until BINS) out[i] += h[i]
        return out
    }

    /** Encodage compact (cases non vides uniquement) pour le cache. */
    fun encode(h: IntArray): ByteArray {
        val nonZero = h.count { it > 0 }
        val b = ByteBuffer.allocate(4 + nonZero * 6).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(nonZero)
        for (i in h.indices) if (h[i] > 0) { b.putShort(i.toShort()); b.putInt(h[i]) }
        return b.array()
    }

    fun decode(bytes: ByteArray?): IntArray {
        val h = IntArray(BINS)
        if (bytes == null || bytes.size < 4) return h
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val n = b.int
        repeat(n) {
            if (b.remaining() < 6) return h
            val i = b.short.toInt()
            val c = b.int
            if (i in 0 until BINS) h[i] = c
        }
        return h
    }
}

/**
 * Mesure de sonie selon l'ITU-R BS.1770-4 :
 * pondération K, blocs de 400 ms avec recouvrement de 75 %, seuil absolu −70 LUFS,
 * seuil relatif −10 LU, crête vraie par suréchantillonnage ×4.
 */
class LoudnessMeter(val sampleRate: Int, val channels: Int) {

    private val w = channelWeights(channels)
    private val k = KWeighting.coefficients(sampleRate)
    private val z = DoubleArray(channels * 4)
    private val step = maxOf(1, (sampleRate / 10.0).roundToInt()) // 100 ms
    private val subSum = DoubleArray(channels)
    private var subFrames = 0
    private val subs = Array(4) { DoubleArray(channels) }
    private var subIndex = 0
    private var subsDone = 0
    private var energies = DoubleArray(2048)
    private var blocks = 0
    private val tp = TruePeakDetector(channels)
    private var truePeak = 0.0
    private var samplePeak = 0.0
    private val frame = DoubleArray(channels)

    var frames = 0L
        private set

    fun processFrame(f: DoubleArray) {
        val b0 = k[0]; val b1 = k[1]; val b2 = k[2]; val a1 = k[3]; val a2 = k[4]
        val r0 = k[5]; val r1 = k[6]; val r2 = k[7]; val ra1 = k[8]; val ra2 = k[9]
        for (ch in 0 until channels) {
            val x = f[ch]
            val a = abs(x)
            if (a > samplePeak) samplePeak = a
            val zi = ch * 4
            val y = b0 * x + z[zi]
            z[zi] = b1 * x - a1 * y + z[zi + 1]
            z[zi + 1] = b2 * x - a2 * y
            val y2 = r0 * y + z[zi + 2]
            z[zi + 2] = r1 * y - ra1 * y2 + z[zi + 3]
            z[zi + 3] = r2 * y - ra2 * y2
            subSum[ch] += y2 * y2
        }
        val p = tp.push(f)
        if (p > truePeak) truePeak = p
        frames++
        if (++subFrames == step) closeSubBlock()
    }

    private fun closeSubBlock() {
        val target = subs[subIndex]
        for (ch in 0 until channels) { target[ch] = subSum[ch]; subSum[ch] = 0.0 }
        subIndex = (subIndex + 1) and 3
        subFrames = 0
        if (++subsDone >= 4) {
            var e = 0.0
            for (ch in 0 until channels) {
                val s = subs[0][ch] + subs[1][ch] + subs[2][ch] + subs[3][ch]
                e += w[ch] * s / (4.0 * step)
            }
            if (blocks == energies.size) energies = energies.copyOf(blocks * 2)
            energies[blocks++] = e
        }
    }

    /** Échantillons entrelacés en flottant (−1..1). */
    fun process(samples: FloatArray, offset: Int, frameCount: Int) {
        var i = offset
        repeat(frameCount) {
            for (ch in 0 until channels) frame[ch] = samples[i++].toDouble()
            processFrame(frame)
        }
    }

    /** Échantillons entrelacés 16 bits. */
    fun process(samples: ShortArray, offset: Int, frameCount: Int) {
        var i = offset
        repeat(frameCount) {
            for (ch in 0 until channels) frame[ch] = samples[i++] / 32768.0
            processFrame(frame)
        }
    }

    fun result(): LoudnessResult = LoudnessResult(
        integratedLufs = Gating.integrated(energies, blocks),
        truePeakDbtp = toDb(truePeak),
        samplePeakDbfs = toDb(samplePeak),
        durationSec = frames.toDouble() / sampleRate,
        histogram = LoudnessHistogram.fromEnergies(energies, blocks),
    )

    companion object {
        fun toDb(linear: Double): Double =
            if (linear <= 0.0) Double.NEGATIVE_INFINITY else 20.0 * log10(linear)
    }
}
