package com.exemple.lecteuraudio.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Égaliseur logiciel inséré dans la chaîne audio de Media3.
 * - Indépendant du téléphone (pas d'android.media.audiofx).
 * - Calcul interne en double précision (64 bits).
 * - Sortie en flottant 32 bits : pas de requantification après l'égalisation.
 * - Limiteur doux pour éviter la saturation quand on pousse les gains.
 */
@UnstableApi
class EqualizerAudioProcessor : BaseAudioProcessor() {

    private var appliedState: EqualizerSettings.State? = null
    private var appliedRate = 0
    private var appliedChannels = 0

    private var coefs = DoubleArray(0)   // nFilters * 5
    private var z = DoubleArray(0)       // nFilters * canaux * 2 (état des filtres)
    private var nFilters = 0
    private var gain = 1.0
    private var active = false

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> Unit
            else -> throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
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
        gain = if (s.enabled) 10.0.pow(s.preampDb / 20.0) else 1.0

        appliedState = s
        appliedRate = sampleRate
        appliedChannels = channels
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val fmt = inputAudioFormat
        val ch = fmt.channelCount
        val encoding = fmt.encoding
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            else -> 4
        }
        val frames = remaining / (bytesPerSample * ch)
        prepare(fmt.sampleRate, ch)

        val out = replaceOutputBuffer(frames * ch * 4)
        val c = coefs
        val st = z
        val n = nFilters
        val tap = SpectrumTap.enabled
        if (tap) SpectrumTap.sampleRate = fmt.sampleRate

        for (f in 0 until frames) {
            var mono = 0.0
            for (channel in 0 until ch) {
                var x = readSample(inputBuffer, encoding) * gain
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
                val sample = softClip(x)
                mono += sample
                out.putFloat(sample.toFloat())
            }
            if (tap) SpectrumTap.put((mono / ch).toFloat())
        }
        if (tap) SpectrumTap.publish()
        // Octets résiduels éventuels (ne devrait pas arriver)
        inputBuffer.position(inputBuffer.limit())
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

    /** Linéaire jusqu'à -0,9 dBFS environ, puis arrondi progressif vers 1.0. */
    private fun softClip(x: Double): Double {
        val a = abs(x)
        if (a <= 0.9) return x
        val y = 0.9 + 0.1 * tanh((a - 0.9) / 0.1)
        return if (x < 0) -y else y
    }

    override fun onFlush() {
        z.fill(0.0)
    }

    override fun onReset() {
        appliedState = null
        appliedRate = 0
        appliedChannels = 0
        coefs = DoubleArray(0)
        z = DoubleArray(0)
        nFilters = 0
    }
}
