package com.exemple.lecteuraudio.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.exemple.lecteuraudio.loudness.GainDecision
import com.exemple.lecteuraudio.loudness.GainResolver
import com.exemple.lecteuraudio.loudness.GainSource
import com.exemple.lecteuraudio.loudness.NormMode
import com.exemple.lecteuraudio.loudness.NormSettings
import com.exemple.lecteuraudio.loudness.TagGains
import com.exemple.lecteuraudio.loudness.TruePeakLimiter
import com.exemple.lecteuraudio.dsp.Reverb
import com.exemple.lecteuraudio.normalization.LoudnessAnalyzer
import com.exemple.lecteuraudio.normalization.LoudnessSettings
import com.exemple.lecteuraudio.normalization.LoudnessStore
import com.exemple.lecteuraudio.normalization.NormStatus
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow

/**
 * Moteur de traitement audio (musique et vidéo), dans cet ordre :
 *  1. Suppression des silences d'encodage (lecture sans blanc entre les pistes).
 *  2. Gain de normalisation de sonie (ITU-R BS.1770 / ReplayGain) + préampli de l'égaliseur.
 *  3. Égaliseur 10 bandes + basses + aigus (biquads en double précision).
 *  4. Stéréo : mono, largeur, balance ; réverbération.
 *  5. Limiteur True Peak à anticipation (−1 dBTP quand la normalisation agit).
 * Entrée en pleine résolution (16/24/32 bits ou flottant), sortie en flottant 32 bits.
 */
@UnstableApi
class EqualizerAudioProcessor(private val isVideo: Boolean = false) : BaseAudioProcessor() {

    companion object {
        private val NORM_CEILING = 10.0.pow(GainResolver.CEILING_DBTP / 20.0) // −1 dBTP
        private const val EQ_ONLY_CEILING = 1.0                                   // 0 dBTP
        private const val BYPASS_CEILING = 1e9                                    // limiteur neutre

        fun supports(encoding: Int) = encoding == C.ENCODING_PCM_16BIT ||
            encoding == C.ENCODING_PCM_24BIT ||
            encoding == C.ENCODING_PCM_32BIT ||
            encoding == C.ENCODING_PCM_FLOAT
    }

    // --- Égaliseur ---
    private var appliedEq: EqualizerSettings.State? = null
    private var appliedNorm: NormSettings? = null
    private var appliedVersion = -1
    private var appliedRate = 0
    private var appliedChannels = 0
    private var trackChanged = true
    private var coefs = DoubleArray(0)
    private var z = DoubleArray(0)
    private var nFilters = 0
    private var eqActive = false

    // --- Normalisation ---
    private var trackKey: String? = null
    private var trackTags: TagGains? = null
    private var decision = GainDecision(0.0, GainSource.DISABLED)
    private var analysisRequested = false
    private var albumRequested = false
    private var targetGain = 1.0
    private var curGain = 1.0
    private var snapGain = true
    private var smoothCoef = 0.0

    // --- Limiteur ---
    private var limiter: TruePeakLimiter? = null

    // --- Stéréo, réverbération, volume du lecteur ---
    private var appliedSound: SoundSettings.State? = null
    private var reverb: Reverb? = null
    private var stereoActive = false
    private var widthK = 1.0
    private var balL = 1.0
    private var balR = 1.0
    private var reverbActive = false

    // --- Lecture sans blanc (côté entrée) ---
    private var skipFrames = 0
    private var trimEndFrames = 0
    private var held = DoubleArray(0)
    private var heldCount = 0

    private var raw = DoubleArray(0)
    private var work = FloatArray(0)
    private var frame = DoubleArray(0)

    /** Silences d'encodage à retirer en début et en fin de piste (en trames). */
    fun setTrim(startFrames: Int, endFrames: Int) {
        skipFrames = max(0, startFrames)
        trimEndFrames = max(0, endFrames)
        heldCount = 0 // le reliquat de la piste précédente était son silence de fin
    }

    /** Nouvelle piste : appelé à la frontière exacte entre deux pistes. */
    fun setTrack(key: String?, tags: TagGains?) {
        trackKey = key
        trackTags = tags
        trackChanged = true
        snapGain = true
        analysisRequested = false
        albumRequested = false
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
        val eq = EqualizerSettings.current
        val ns = LoudnessSettings.current
        val version = LoudnessStore.currentVersion
        val sound = SoundSettings.current
        if (eq === appliedEq && ns === appliedNorm && version == appliedVersion && !trackChanged &&
            sound === appliedSound && sampleRate == appliedRate && channels == appliedChannels
        ) return

        // Stéréo et réverbération
        if (reverb == null || sampleRate != appliedRate) reverb = Reverb(sampleRate)
        reverb?.set(sound.reverbSize, sound.reverbDamping, sound.reverbMix, sound.reverbWidth, sound.reverbPreDelayMs)
        reverbActive = sound.reverbEnabled && channels <= 2
        widthK = if (sound.mono) 0.0 else sound.width.toDouble()
        balL = if (sound.balance > 0f) 1.0 - sound.balance else 1.0
        balR = if (sound.balance < 0f) 1.0 + sound.balance else 1.0
        stereoActive = channels == 2 && (widthK != 1.0 || balL != 1.0 || balR != 1.0)

        // Égaliseur
        if (eq !== appliedEq || sampleRate != appliedRate || channels != appliedChannels) {
            val filters = EqMath.buildFilters(eq, sampleRate)
            val newCoefs = DoubleArray(filters.size * 5)
            filters.forEachIndexed { i, c -> c.copyInto(newCoefs, i * 5) }
            if (filters.size != nFilters || channels != appliedChannels) {
                z = DoubleArray(filters.size * channels * 2)
            }
            coefs = newCoefs
            nFilters = filters.size
            eqActive = eq.enabled
        }
        if (limiter == null || sampleRate != appliedRate || channels != appliedChannels) {
            limiter = TruePeakLimiter(channels, sampleRate)
            smoothCoef = 1.0 - exp(-1.0 / (0.1 * sampleRate)) // constante de temps 100 ms
        }

        // Normalisation de sonie
        val key = trackKey
        val track = key?.let { LoudnessStore.trackMeasure(it) }
        val album = if (ns.mode == NormMode.ALBUM && key != null) LoudnessStore.albumMeasure(key) else null
        decision = GainResolver.resolve(ns, isVideo, trackTags, track, album)
        if (key != null && ns.enabled && !(isVideo && !ns.applyToVideos)) {
            if (decision.source == GainSource.PENDING && !analysisRequested) {
                analysisRequested = true
                LoudnessAnalyzer.request(key, urgentRequest = true)
            }
            if (ns.mode == NormMode.ALBUM && album == null && track != null && !albumRequested) {
                albumRequested = true
                LoudnessAnalyzer.requestAlbumOf(key)
            }
        }
        LoudnessStore.publishStatus(NormStatus(key, decision, isVideo))

        // Gain total = normalisation + préampli de l'égaliseur (moins sa compensation automatique)
        val eqGainDb = if (eq.enabled) eq.preampDb - EqMath.headroomDb(eq, sampleRate) else 0.0
        // Volume du lecteur : courbe quadratique, proche de la perception (80 % ≈ −4 dB)
        val vol = sound.volume.coerceIn(0f, 1f).toDouble()
        targetGain = 10.0.pow((decision.gainDb + eqGainDb) / 20.0) * vol * vol
        if (snapGain) { curGain = targetGain; snapGain = false }

        val normActive = decision.source != GainSource.DISABLED && decision.source != GainSource.PENDING
        limiter?.ceiling = when {
            normActive -> NORM_CEILING
            eq.enabled || reverbActive || stereoActive -> EQ_ONLY_CEILING
            else -> BYPASS_CEILING
        }

        appliedEq = eq
        appliedSound = sound
        appliedNorm = ns
        appliedVersion = version
        appliedRate = sampleRate
        appliedChannels = channels
        trackChanged = false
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

        // 1. Lecture et retenue des dernières trames (silence de fin de piste)
        val n = frames * ch
        if (raw.size < n) raw = DoubleArray(n)
        for (i in 0 until n) raw[i] = readSample(b, encoding)
        val keep = trimEndFrames * ch
        if (held.size < keep) held = held.copyOf(keep)
        val total = heldCount + n
        val emit = max(0, total - keep)

        if (work.size < emit) work = FloatArray(emit)
        if (frame.size < ch) frame = DoubleArray(ch)
        val c = coefs
        val st = z
        val nf = nFilters
        val lim = limiter!!
        val tap = SpectrumTap.enabled
        if (tap) SpectrumTap.sampleRate = fmt.sampleRate

        var w = 0
        var idx = 0
        while (idx < emit) {
            if (skipFrames > 0) { // 2. silence de début de piste
                skipFrames--
                idx += ch
                continue
            }
            curGain += (targetGain - curGain) * smoothCoef
            val g = curGain
            for (channel in 0 until ch) {
                val src = idx + channel
                var x = (if (src < heldCount) held[src] else raw[src - heldCount]) * g
                if (eqActive) {
                    for (i in 0 until nf) {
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
            }
            if (stereoActive) {
                val m = (frame[0] + frame[1]) * 0.5
                val sd = (frame[0] - frame[1]) * 0.5 * widthK
                frame[0] = (m + sd) * balL
                frame[1] = (m - sd) * balR
            }
            if (reverbActive) {
                val rv = reverb!!
                if (ch == 2) {
                    rv.process(frame[0], frame[1])
                    frame[0] += rv.outL
                    frame[1] += rv.outR
                } else {
                    rv.process(frame[0], frame[0])
                    frame[0] += (rv.outL + rv.outR) * 0.5
                }
            }
            lim.process(frame) // 5. limiteur True Peak
            var mono = 0.0
            for (channel in 0 until ch) {
                val y = frame[channel].coerceIn(-1.0, 1.0)
                mono += y
                work[w++] = y.toFloat()
            }
            if (tap) SpectrumTap.put((mono / ch).toFloat())
            idx += ch
        }
        if (tap) SpectrumTap.publish()

        // Nouvelle retenue : les « keep » derniers échantillons
        val remaining = total - emit
        if (remaining > 0) {
            val fromHeld = max(0, heldCount - emit)
            if (fromHeld > 0) System.arraycopy(held, heldCount - fromHeld, held, 0, fromHeld)
            val fromRaw = remaining - fromHeld
            System.arraycopy(raw, n - fromRaw, held, fromHeld, fromRaw)
        }
        heldCount = remaining

        val out = replaceOutputBuffer(w * 4)
        out.asFloatBuffer().put(work, 0, w)
        out.position(w * 4)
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
        limiter?.reset()
        reverb?.clear()
        heldCount = 0
        snapGain = true
        trackChanged = true
    }

    override fun onReset() {
        appliedEq = null
        appliedNorm = null
        appliedVersion = -1
        appliedRate = 0
        appliedChannels = 0
        coefs = DoubleArray(0)
        z = DoubleArray(0)
        nFilters = 0
        limiter = null
        reverb = null
        appliedSound = null
        skipFrames = 0
        trimEndFrames = 0
        heldCount = 0
        snapGain = true
        trackChanged = true
    }
}
