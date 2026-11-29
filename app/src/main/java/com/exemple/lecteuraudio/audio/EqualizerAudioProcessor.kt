package com.exemple.lecteuraudio.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Moteur d'égalisation (musique et vidéo).
 * - Entrée en pleine résolution : 16, 24, 32 bits ou flottant (aucune réduction préalable en 16 bits).
 * - 10 bandes + basses + aigus, filtres biquad calculés en double précision (64 bits).
 * - Anti-saturation automatique : le gain est abaissé du pic de la courbe, sans distorsion.
 * - Limiteur de crête transparent (pas d'écrêtage « doux » qui colore le son).
 * - Sortie en flottant 32 bits, sans requantification.
 * - Suppression des silences d'encodage (lecture sans blanc entre les pistes).
 */
@UnstableApi
class EqualizerAudioProcessor : BaseAudioProcessor() {

    companion object {
        private const val CEILING = 0.977 // ≈ -0,2 dBFS

        fun supports(encoding: Int) = encoding == C.ENCODING_PCM_16BIT ||
            encoding == C.ENCODING_PCM_24BIT ||
            encoding == C.ENCODING_PCM_32BIT ||
            encoding == C.ENCODING_PCM_FLOAT
    }

    private var appliedState: EqualizerSettings.State? = null
    private var appliedRate = 0
    private var appliedChannels = 0

    private var coefs = DoubleArray(0)   // nFilters * 5
    private var z = DoubleArray(0)       // nFilters * canaux * 2
    private var nFilters = 0
    private var gain = 1.0
    private var active = false

    // Limiteur
    private var limGain = 1.0
    private var release = 0.0

    // Lecture sans blanc
    private var skipFrames = 0
    private var trimEndFrames = 0
    private var held = FloatArray(0)
    private var heldCount = 0

    private var work = FloatArray(0)
    private var frame = DoubleArray(0)

    /** Silences d'encodage à retirer en début et en fin de piste (en trames). */
    fun setTrim(startFrames: Int, endFrames: Int) {
        skipFrames = max(0, startFrames)
        trimEndFrames = max(0, endFrames)
        heldCount = 0
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (!supports(inputAudioFormat.encoding)) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return AudioProcessor.AudioFormat(
            inputAudioFormat.sampleRate, inputAudioFormat.channelCount, C.ENCODING_PCM_FLOAT
        )
    }

    private fun prepare(sampleRate: Int, channels: Int) {
        val s = EqualizerSettings.current
        if (s === appliedState && sampleRate == appliedRate && channels == appliedChannels) return

        val filters = EqMath.buildFilters(s, sampleRate)
        val newCoefs = DoubleArray(filters.size * 5)
        filters.forEachIndexed { i, c -> c.copyInto(newCoefs, i * 5) }

        // On garde l'état des filtres si la structure ne change pas (évite les clics)
        if (filters.size != nFilters || channels != appliedChannels) {
            z = DoubleArray(filters.size * channels * 2)
        }
        coefs = newCoefs
        nFilters = filters.size
        active = s.enabled
        val compensation = EqMath.headroomDb(s, sampleRate)
        gain = if (s.enabled) 10.0.pow((s.preampDb - compensation) / 20.0) else 1.0
        release = 1.0 - exp(-1.0 / (0.25 * sampleRate)) // retour en ~250 ms
        if (!active) limGain = 1.0

        appliedState = s
        appliedRate = sampleRate
        appliedChannels = channels
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return

        val fmt = inputAudioFormat
        val ch = fmt.channelCount
        val encoding = fmt.encoding
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            else -> 4
        }
        // Le PCM Android est toujours little-endian
        val b = inputBuffer.slice().order(ByteOrder.LITTLE_ENDIAN)
        val frames = b.remaining() / (bytesPerSample * ch)
        inputBuffer.position(inputBuffer.limit())

        prepare(fmt.sampleRate, ch)
        if (work.size < frames * ch) work = FloatArray(frames * ch)
        if (frame.size < ch) frame = DoubleArray(ch)

        val c = coefs
        val st = z
        val n = nFilters
        val tap = SpectrumTap.enabled
        if (tap) SpectrumTap.sampleRate = fmt.sampleRate

        var w = 0
        for (f in 0 until frames) {
            var peak = 0.0
            for (channel in 0 until ch) {
                var x = readSample(b, encoding) * gain
                if (active) {
                    for (i in 0 until n) {
                        val k = i * 5
                        val zi = (i * ch + channel) * 2
                        // Forme directe II transposée (stable numériquement)
                        val y = c[k] * x + st[zi]
                        st[zi] = c[k + 1] * x - c[k + 3] * y + st[zi + 1]
                        st[zi + 1] = c[k + 2] * x - c[k + 4] * y
                        x = y
                    }
                }
                frame[channel] = x
                val a = abs(x)
                if (a > peak) peak = a
            }
            if (active) {
                // Attaque immédiate, relâchement progressif : aucune crête ne dépasse le plafond
                val need = if (peak > CEILING) CEILING / peak else 1.0
                limGain = min(need, limGain + (1.0 - limGain) * release)
            }
            if (skipFrames > 0) {
                skipFrames--
                continue
            }
            var mono = 0.0
            for (channel in 0 until ch) {
                val y = (frame[channel] * limGain).coerceIn(-1.0, 1.0)
                mono += y
                work[w++] = y.toFloat()
            }
            if (tap) SpectrumTap.put((mono / ch).toFloat())
        }
        if (tap) SpectrumTap.publish()
        emit(w, ch)
    }

    /** Écrit la sortie en retenant les dernières trames (silence d'encodage de fin de piste). */
    private fun emit(produced: Int, ch: Int) {
        val keep = trimEndFrames * ch
        if (keep == 0) {
            val out = replaceOutputBuffer(produced * 4)
            out.asFloatBuffer().put(work, 0, produced)
            out.position(produced * 4)
            out.flip()
            return
        }
        if (held.size < keep) held = held.copyOf(keep)
        val total = heldCount + produced
        val emitCount = max(0, total - keep)
        val out = replaceOutputBuffer(emitCount * 4)
        var e = 0
        var i = 0
        while (e < emitCount && i < heldCount) { out.putFloat(held[i++]); e++ }
        var j = 0
        while (e < emitCount) { out.putFloat(work[j++]); e++ }
        val remainHeld = heldCount - i
        System.arraycopy(held, i, held, 0, remainHeld)
        System.arraycopy(work, j, held, remainHeld, produced - j)
        heldCount = remainHeld + produced - j
        out.flip()
    }

    private fun readSample(b: ByteBuffer, encoding: Int): Double = when (encoding) {
        C.ENCODING_PCM_16BIT -> b.short / 32768.0
        C.ENCODING_PCM_24BIT -> {
            val b0 = b.get().toInt() and 0xFF
            val b1 = b.get().toInt() and 0xFF
            val b2 = b.get().toInt() // signé
            ((b2 shl 16) or (b1 shl 8) or b0) / 8388608.0
        }
        C.ENCODING_PCM_32BIT -> b.int / 2147483648.0
        else -> b.float.toDouble()
    }

    override fun onFlush() {
        z.fill(0.0)
        limGain = 1.0
        heldCount = 0
    }

    override fun onReset() {
        appliedState = null
        appliedRate = 0
        appliedChannels = 0
        coefs = DoubleArray(0)
        z = DoubleArray(0)
        nFilters = 0
        limGain = 1.0
        skipFrames = 0
        trimEndFrames = 0
        heldCount = 0
    }
}
