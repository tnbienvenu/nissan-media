package com.exemple.lecteuraudio.loudness

import java.util.Locale
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

// ---------------------------------------------------------------------------------------------
// Métadonnées ReplayGain / R128
// ---------------------------------------------------------------------------------------------

/** Gains lus dans les tags. La sonie se déduit de la référence : RG 2.0 = −18 LUFS, R128 = −23 LUFS. */
data class TagGains(
    val trackGainDb: Double?,
    val trackPeak: Double?,
    val albumGainDb: Double?,
    val albumPeak: Double?,
    val referenceLufs: Double,
) {
    val trackLufs: Double? get() = trackGainDb?.let { referenceLufs - it }
    val albumLufs: Double? get() = albumGainDb?.let { referenceLufs - it }
    val trackPeakDb: Double? get() = trackPeak?.takeIf { it > 0 }?.let { 20 * log10(it) }
    val albumPeakDb: Double? get() = albumPeak?.takeIf { it > 0 }?.let { 20 * log10(it) }
}

object ReplayGainParser {
    private val number = Regex("""^\s*([+-]?\d+(?:\.\d+)?)""")

    /** Paires clé/valeur issues des tags (ID3 TXXX, Vorbis comments, MP4 « ---- »…). */
    fun parse(entries: List<Pair<String, String>>): TagGains? {
        var tg: Double? = null
        var tp: Double? = null
        var ag: Double? = null
        var ap: Double? = null
        var r128t: Double? = null
        var r128a: Double? = null
        for ((rawKey, value) in entries) {
            when (rawKey.trim().uppercase(Locale.ROOT)) {
                "REPLAYGAIN_TRACK_GAIN" -> tg = parseNumber(value)?.takeIf { it in -60.0..60.0 }
                "REPLAYGAIN_TRACK_PEAK" -> tp = parseNumber(value)?.takeIf { it > 0.0 && it < 100.0 }
                "REPLAYGAIN_ALBUM_GAIN" -> ag = parseNumber(value)?.takeIf { it in -60.0..60.0 }
                "REPLAYGAIN_ALBUM_PEAK" -> ap = parseNumber(value)?.takeIf { it > 0.0 && it < 100.0 }
                // Opus : entier Q7.8 relatif à −23 LUFS
                "R128_TRACK_GAIN" -> r128t = value.trim().toIntOrNull()?.let { it / 256.0 }
                "R128_ALBUM_GAIN" -> r128a = value.trim().toIntOrNull()?.let { it / 256.0 }
            }
        }
        if (tg != null || ag != null) return TagGains(tg, tp, ag, ap, -18.0)
        if (r128t != null || r128a != null) return TagGains(r128t, null, r128a, null, -23.0)
        return null
    }

    fun parseNumber(v: String): Double? {
        val s = v.replace('−', '-').replace(',', '.')
        return number.find(s)?.groupValues?.get(1)?.toDoubleOrNull()
    }
}

// ---------------------------------------------------------------------------------------------
// Calcul du gain à appliquer
// ---------------------------------------------------------------------------------------------

enum class NormMode { TRACK, ALBUM }

data class NormSettings(
    val enabled: Boolean = true,
    val targetLufs: Double = -14.0,
    val mode: NormMode = NormMode.TRACK,
    val useTags: Boolean = true,
    /** Ne jamais remonter le gain au point de devoir limiter : la dynamique reste intacte. */
    val preserveDynamics: Boolean = true,
    val maxBoostDb: Double = 12.0,
    val applyToVideos: Boolean = true,
)

/** Sonie et crête (dBTP, ou dBFS échantillon pour les tags) d'une piste ou d'un album. */
data class Measure(val lufs: Double, val peakDb: Double?)

enum class GainSource { DISABLED, PENDING, TAG_TRACK, TAG_ALBUM, ANALYSIS_TRACK, ANALYSIS_ALBUM }

data class GainDecision(
    val gainDb: Double,
    val source: GainSource,
    val lufs: Double? = null,
    val peakDb: Double? = null,
    /** Gain réduit pour que la crête reste sous le plafond sans limitation (dynamique préservée). */
    val cappedByPeak: Boolean = false,
    /** Gain réduit par le plafond « gain maximal ». */
    val cappedByMax: Boolean = false,
)

object GainResolver {
    /** Plafond garanti en sortie. */
    const val CEILING_DBTP = -1.0
    /** Crête visée par le calcul du gain : sous le seuil du limiteur, qui reste donc inactif. */
    const val GAIN_PEAK_TARGET_DBTP = CEILING_DBTP - TruePeakLimiter.SAFETY_MARGIN_DB
    const val MIN_GAIN_DB = -30.0

    fun resolve(
        s: NormSettings,
        isVideo: Boolean,
        tags: TagGains?,
        track: Measure?,
        album: Measure?,
    ): GainDecision {
        if (!s.enabled || (isVideo && !s.applyToVideos)) return GainDecision(0.0, GainSource.DISABLED)

        val tagTrack = if (s.useTags) tags?.trackLufs?.let { Measure(it, tags.trackPeakDb) } else null
        val tagAlbum = if (s.useTags) tags?.albumLufs?.let { Measure(it, tags.albumPeakDb) } else null

        val chosen: Pair<Measure, GainSource>? = when (s.mode) {
            NormMode.ALBUM -> tagAlbum?.to(GainSource.TAG_ALBUM)
                ?: album?.to(GainSource.ANALYSIS_ALBUM)
                ?: tagTrack?.to(GainSource.TAG_TRACK)
                ?: track?.to(GainSource.ANALYSIS_TRACK)
            NormMode.TRACK -> tagTrack?.to(GainSource.TAG_TRACK)
                ?: track?.to(GainSource.ANALYSIS_TRACK)
        }
        val (m, source) = chosen ?: return GainDecision(0.0, GainSource.PENDING)
        // Silence complet : aucune correction
        if (!m.lufs.isFinite()) return GainDecision(0.0, source, m.lufs, m.peakDb)

        val raw = s.targetLufs - m.lufs
        var g = min(raw, s.maxBoostDb)
        val cappedByMax = g < raw
        g = max(g, MIN_GAIN_DB)
        var cappedByPeak = false
        val peak = m.peakDb
        // Préserver la dynamique : on ne remonte une piste douce que tant que sa crête reste sous le
        // plafond (aucune limitation). Les baisses de gain, elles, sont appliquées en entier ; le
        // limiteur ne traite alors que les rares dépassements d'un master déjà saturé.
        if (s.preserveDynamics && g > 0.0 && peak != null && peak.isFinite()) {
            val cap = max(0.0, GAIN_PEAK_TARGET_DBTP - peak)
            if (g > cap) { g = cap; cappedByPeak = true }
        }
        return GainDecision(g, source, m.lufs, peak, cappedByPeak, cappedByMax)
    }
}
