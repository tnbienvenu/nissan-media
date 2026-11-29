package com.exemple.lecteuraudio.normalization

import android.net.Uri
import android.os.Parcel
import android.os.Parcelable
import androidx.media3.common.Format
import androidx.media3.common.Metadata
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import androidx.media3.extractor.text.SubtitleParser
import com.exemple.lecteuraudio.loudness.ReplayGainParser
import com.exemple.lecteuraudio.loudness.TagGains

/**
 * Identifiant du fichier, ajouté aux métadonnées du format audio par les extracteurs.
 * Media3 transmet ces métadonnées jusqu'à la sortie audio à chaque changement de piste,
 * au bon échantillon : c'est ainsi que la sortie sait quel gain appliquer.
 */
class LoudnessKey(val key: String) : Metadata.Entry {
    override fun describeContents() = 0
    override fun writeToParcel(dest: Parcel, flags: Int) = dest.writeString(key)
    override fun equals(other: Any?) = other is LoudnessKey && other.key == key
    override fun hashCode() = key.hashCode()
    override fun toString() = "LoudnessKey($key)"

    companion object {
        @JvmField
        val CREATOR = object : Parcelable.Creator<LoudnessKey> {
            override fun createFromParcel(p: Parcel) = LoudnessKey(p.readString() ?: "")
            override fun newArray(size: Int) = arrayOfNulls<LoudnessKey>(size)
        }
    }
}

/** Extracteurs standard de Media3, enveloppés pour marquer les pistes audio avec l'adresse du fichier. */
@UnstableApi
class TaggingExtractorsFactory(
    private val delegate: ExtractorsFactory = DefaultExtractorsFactory(),
) : ExtractorsFactory {

    override fun createExtractors(): Array<Extractor> = delegate.createExtractors()

    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> {
        val key = uri.toString()
        return delegate.createExtractors(uri, responseHeaders)
            .map { TaggingExtractor(it, key) as Extractor }
            .toTypedArray()
    }

    // Indispensable : transmis aux extracteurs pour les sous-titres (MKV, MP4…)
    @Deprecated("Media3")
    @Suppress("DEPRECATION")
    override fun experimentalSetTextTrackTranscodingEnabled(textTrackTranscodingEnabled: Boolean): ExtractorsFactory {
        delegate.experimentalSetTextTrackTranscodingEnabled(textTrackTranscodingEnabled)
        return this
    }

    override fun setSubtitleParserFactory(subtitleParserFactory: SubtitleParser.Factory): ExtractorsFactory {
        delegate.setSubtitleParserFactory(subtitleParserFactory)
        return this
    }
}

@UnstableApi
private class TaggingExtractor(private val delegate: Extractor, private val key: String) : Extractor {
    override fun sniff(input: ExtractorInput) = delegate.sniff(input)
    override fun getSniffFailureDetails() = delegate.sniffFailureDetails
    override fun init(output: ExtractorOutput) = delegate.init(TaggingOutput(output, key))
    override fun read(input: ExtractorInput, seekPosition: PositionHolder) = delegate.read(input, seekPosition)
    override fun seek(position: Long, timeUs: Long) = delegate.seek(position, timeUs)
    override fun release() = delegate.release()
    override fun getUnderlyingImplementation(): Extractor = delegate.underlyingImplementation
}

@UnstableApi
private class TaggingOutput(private val delegate: ExtractorOutput, private val key: String) : ExtractorOutput {
    override fun track(id: Int, type: Int): TrackOutput {
        val t = delegate.track(id, type)
        return if (type == C.TRACK_TYPE_AUDIO) TaggingTrackOutput(t, key) else t
    }
    override fun endTracks() = delegate.endTracks()
    override fun seekMap(seekMap: SeekMap) = delegate.seekMap(seekMap)
}

@UnstableApi
private class TaggingTrackOutput(private val delegate: TrackOutput, private val key: String) : TrackOutput {
    override fun format(format: Format) {
        val tag = LoudnessKey(key)
        val existing = format.metadata
        val metadata = existing?.copyWithAppendedEntries(tag) ?: Metadata(tag)
        delegate.format(format.buildUpon().setMetadata(metadata).build())
    }

    override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int =
        delegate.sampleData(input, length, allowEndOfInput, sampleDataPart)

    override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) =
        delegate.sampleData(data, length, sampleDataPart)

    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) =
        delegate.sampleMetadata(timeUs, flags, size, offset, cryptoData)
}

/** Lecture de l'identifiant et des tags ReplayGain / R128 dans les métadonnées d'un format. */
@UnstableApi
object TagReader {
    data class Info(val key: String?, val tags: TagGains?)

    fun read(metadata: Metadata?): Info {
        if (metadata == null) return Info(null, null)
        var key: String? = null
        val pairs = ArrayList<Pair<String, String>>()
        for (i in 0 until metadata.length()) {
            when (val e = metadata.get(i)) {
                is LoudnessKey -> key = e.key
                is TextInformationFrame -> {
                    val d = e.description
                    val v = e.values.firstOrNull()
                    if (e.id == "TXXX" && d != null && v != null) pairs += d to v
                }
                is InternalFrame -> pairs += e.description to e.text
                is VorbisComment -> pairs += e.key to e.value
            }
        }
        return Info(key, ReplayGainParser.parse(pairs))
    }
}
