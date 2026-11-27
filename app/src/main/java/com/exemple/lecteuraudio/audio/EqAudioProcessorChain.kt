package com.exemple.lecteuraudio.audio

import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.util.UnstableApi

/**
 * Chaîne de traitement minimale : uniquement notre égaliseur.
 * On retire volontairement les traitements de vitesse / saut de silence de Media3,
 * qui n'acceptent que du 16 bits et dégraderaient la sortie flottante.
 */
@UnstableApi
class EqAudioProcessorChain(private val equalizer: EqualizerAudioProcessor) : AudioProcessorChain {
    override fun getAudioProcessors(): Array<AudioProcessor> = arrayOf(equalizer)
    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters =
        PlaybackParameters.DEFAULT
    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean = false
    override fun getMediaDuration(playoutDuration: Long): Long = playoutDuration
    override fun getSkippedOutputFrameCount(): Long = 0L
}
