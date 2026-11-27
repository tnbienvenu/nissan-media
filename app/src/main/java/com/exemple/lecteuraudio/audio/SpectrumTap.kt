package com.exemple.lecteuraudio.audio

/**
 * Prise de signal pour le visualiseur de spectre.
 * Le thread audio écrit les échantillons (mono, après égaliseur) dans un tampon circulaire ;
 * l'interface lit les plus récents. Aucune permission micro n'est nécessaire.
 */
object SpectrumTap {
    private const val SIZE = 16384          // puissance de 2
    private const val MASK = SIZE - 1
    private val ring = FloatArray(SIZE)
    private var writeIndex = 0              // utilisé uniquement par le thread audio

    @Volatile private var published = 0
    @Volatile var sampleRate = 44100
        internal set

    /** Activé seulement quand le visualiseur est à l'écran (économie de batterie). */
    @Volatile var enabled = false

    internal fun put(sample: Float) {
        ring[writeIndex] = sample
        writeIndex = (writeIndex + 1) and MASK
    }

    internal fun publish() {
        published = writeIndex
    }

    /**
     * Copie les derniers échantillons dans [dest], décalés de [delaySamples]
     * pour compenser l'avance du traitement sur ce qu'on entend réellement.
     */
    fun read(dest: FloatArray, delaySamples: Int) {
        val end = published - delaySamples
        val start = end - dest.size
        for (i in dest.indices) dest[i] = ring[(start + i) and MASK]
    }
}
