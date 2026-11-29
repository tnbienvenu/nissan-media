package com.exemple.lecteuraudio.audio

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer

/**
 * Sortie audio haute résolution avec égaliseur.
 *
 * Par défaut, Media3 réduit tout le son en 16 bits avant les traitements. Ici, l'égaliseur
 * reçoit le son tel que le décodeur le produit (16/24/32 bits ou flottant), puis la sortie
 * est envoyée en flottant 32 bits. Comme la sortie annonce le flottant, les décodeurs
 * (MP3, AAC, FLAC, FFmpeg…) décodent eux aussi en flottant quand l'appareil le permet :
 * la chaîne reste en pleine précision du fichier jusqu'au haut-parleur.
 */
@UnstableApi
class EqAudioSink(context: Context) : ForwardingAudioSink(
    DefaultAudioSink.Builder(context).setEnableFloatOutput(true).build()
) {
    private val eq = EqualizerAudioProcessor()
    private var active = false
    private var pending: ByteBuffer? = null
    private var pendingPts = 0L

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        pending = null
        active = false
        if (MimeTypes.AUDIO_RAW == inputFormat.sampleMimeType &&
            EqualizerAudioProcessor.supports(inputFormat.pcmEncoding)
        ) {
            try {
                eq.configure(AudioProcessor.AudioFormat(inputFormat))
                eq.flush()
                eq.setTrim(inputFormat.encoderDelay, inputFormat.encoderPadding)
                active = true
            } catch (e: AudioProcessor.UnhandledAudioFormatException) {
                active = false
            }
        }
        if (!active) {
            // Format non pris en charge (ou flux compressé en passthrough) : transmis tel quel
            super.configure(inputFormat, specifiedBufferSize, outputChannels)
            return
        }
        val floatFormat = inputFormat.buildUpon()
            .setPcmEncoding(C.ENCODING_PCM_FLOAT)
            .setEncoderDelay(0)
            .setEncoderPadding(0)
            .build()
        super.configure(floatFormat, 0, outputChannels)
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int,
    ): Boolean {
        if (!active) return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        var out = pending
        if (out == null) {
            eq.queueInput(buffer)
            out = eq.output
            if (!out.hasRemaining()) return true
            pending = out
            pendingPts = presentationTimeUs
        }
        // Tant que la sortie n'a pas tout accepté, on renvoie le même tampon (contrat AudioSink)
        val done = super.handleBuffer(out, pendingPts, encodedAccessUnitCount)
        if (done) pending = null
        return done
    }

    override fun flush() {
        pending = null
        if (active) eq.flush()
        super.flush()
    }

    override fun reset() {
        pending = null
        active = false
        eq.reset()
        super.reset()
    }
}
