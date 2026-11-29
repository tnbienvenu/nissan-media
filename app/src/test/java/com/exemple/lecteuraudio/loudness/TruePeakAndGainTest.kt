package com.exemple.lecteuraudio.loudness

import com.exemple.lecteuraudio.loudness.TestSignals.meter
import com.exemple.lecteuraudio.loudness.TestSignals.report
import com.exemple.lecteuraudio.loudness.TestSignals.sine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class TruePeakAndGainTest {

    // ----- True Peak -----

    @Test
    fun crêteInterEchantillon_quartDeFs() {
        // fs/4 déphasé de 45° : les échantillons valent ±0,707 mais la crête réelle vaut 1,0 (0 dBTP)
        val r = meter(sine(12000.0, 0.0, 2.0, 48000, 2, phase = PI / 4), 48000, 2)
        report("True Peak fs/4 à 45° (attendu 0,0 dBTP ; crête échantillon −3,0 dBFS)",
            "%.2f dBTP / %.2f dBFS".format(r.truePeakDbtp, r.samplePeakDbfs))
        assertEquals(-3.01, r.samplePeakDbfs, 0.05)
        assertEquals(0.0, r.truePeakDbtp, 0.2)
    }

    @Test
    fun truePeak_frequencesDiverses() {
        val fs = 48000
        for (f in doubleArrayOf(997.0, 5000.0, 10000.0, 15000.0, 19000.0)) {
            val r = meter(sine(f, -6.0, 1.0, fs, 1, phase = 0.3, fadeMs = 10.0), fs, 1)
            report("True Peak sinus $f Hz à −6 dBFS", "%.2f dBTP".format(r.truePeakDbtp))
            // EBU Tech 3341 : tolérance +0,2 / −0,4 dB
            assertTrue("$f Hz : ${r.truePeakDbtp}", r.truePeakDbtp in -6.4..-5.8)
        }
    }

    // ----- Tags ReplayGain / R128 -----

    @Test
    fun replayGain_formatsCourants() {
        val t = ReplayGainParser.parse(listOf(
            "replaygain_track_gain" to "-6.48 dB",
            "REPLAYGAIN_TRACK_PEAK" to "0.988525",
            "REPLAYGAIN_ALBUM_GAIN" to "−7,20 dB", // signe moins typographique et virgule
            "REPLAYGAIN_ALBUM_PEAK" to "1.0",
        ))
        assertNotNull(t)
        assertEquals(-6.48, t!!.trackGainDb!!, 1e-9)
        assertEquals(-11.52, t.trackLufs!!, 1e-9) // −18 − (−6,48)
        assertEquals(-10.80, t.albumLufs!!, 1e-9)
        assertEquals(-0.1, t.trackPeakDb!!, 0.01)
        assertEquals(+3.2, ReplayGainParser.parseNumber("+3.20 dB")!!, 1e-9)
    }

    @Test
    fun r128_opus() {
        val t = ReplayGainParser.parse(listOf("R128_TRACK_GAIN" to "-1280"))!! // −5 dB
        assertEquals(-18.0, t.trackLufs!!, 1e-9) // −23 − (−5)
    }

    @Test
    fun tagsAbsentsOuInvalides() {
        assertNull(ReplayGainParser.parse(listOf("TITLE" to "Chanson")))
        assertNull(ReplayGainParser.parse(listOf("REPLAYGAIN_TRACK_GAIN" to "n/a")))
    }

    // ----- Calcul du gain -----

    private val s = NormSettings()

    @Test
    fun gain_versLaCible() {
        val d = GainResolver.resolve(s, false, null, Measure(-9.0, -0.3), null)
        assertEquals(-5.0, d.gainDb, 1e-9)
        assertEquals(GainSource.ANALYSIS_TRACK, d.source)
    }

    @Test
    fun gain_limiteParLaCrete_dynamiquePreservee() {
        // Piste douce (−20 LUFS) mais crête à −3 dBTP : +6 dB amèneraient la crête à +3 dBTP
        val d = GainResolver.resolve(s, false, null, Measure(-20.0, -3.0), null)
        assertEquals("crête ramenée à −1,3 dBTP (−1 dBTP moins la marge du limiteur)", 1.7, d.gainDb, 1e-9)
        assertTrue(d.cappedByPeak)
        val libre = GainResolver.resolve(s.copy(preserveDynamics = false), false, null, Measure(-20.0, -3.0), null)
        assertEquals("sans préservation, le limiteur prend le relais", 6.0, libre.gainDb, 1e-9)
        // Baisse de gain : appliquée en entier, même si la crête reste au-dessus du plafond
        val fort = GainResolver.resolve(s, false, null, Measure(-7.0, +3.0), null)
        assertEquals(-7.0, fort.gainDb, 1e-9)
        // Piste douce mais crête déjà au plafond : aucune remontée (jamais de baisse imposée)
        val crete = GainResolver.resolve(s, false, null, Measure(-18.0, -0.5), null)
        assertEquals(0.0, crete.gainDb, 1e-9)
    }

    @Test
    fun gain_plafondEtCibleReglable() {
        val d = GainResolver.resolve(s.copy(preserveDynamics = false, maxBoostDb = 6.0), false, null, Measure(-30.0, -20.0), null)
        assertEquals(6.0, d.gainDb, 1e-9)
        assertTrue(d.cappedByMax)
        val cible18 = GainResolver.resolve(s.copy(targetLufs = -18.0), false, null, Measure(-9.0, -0.3), null)
        assertEquals(-9.0, cible18.gainDb, 1e-9)
    }

    @Test
    fun priorites_tagsAnalyseAlbum() {
        val tags = TagGains(-4.0, 0.8, -6.0, 0.8, -18.0) // piste −14, album −12 LUFS, crêtes −1,9 dBFS
        val piste = GainResolver.resolve(s, false, tags, Measure(-10.0, -1.0), null)
        assertEquals(GainSource.TAG_TRACK, piste.source)
        assertEquals(0.0, piste.gainDb, 1e-9)
        val album = GainResolver.resolve(s.copy(mode = NormMode.ALBUM), false, tags, null, null)
        assertEquals(GainSource.TAG_ALBUM, album.source)
        assertEquals(-2.0, album.gainDb, 1e-9)
        val sansTags = GainResolver.resolve(s.copy(useTags = false), false, tags, Measure(-10.0, -1.0), null)
        assertEquals(GainSource.ANALYSIS_TRACK, sansTags.source)
        val albumAnalyse = GainResolver.resolve(s.copy(mode = NormMode.ALBUM), false, null, Measure(-10.0, -1.0), Measure(-12.0, -0.5))
        assertEquals(GainSource.ANALYSIS_ALBUM, albumAnalyse.source)
        val albumIncomplet = GainResolver.resolve(s.copy(mode = NormMode.ALBUM), false, null, Measure(-10.0, -1.0), null)
        assertEquals("album pas encore analysé : gain de la piste", GainSource.ANALYSIS_TRACK, albumIncomplet.source)
    }

    @Test
    fun desactivation_videos_enAttente() {
        assertEquals(GainSource.DISABLED, GainResolver.resolve(s.copy(enabled = false), false, null, Measure(-9.0, 0.0), null).source)
        assertEquals(GainSource.DISABLED, GainResolver.resolve(s.copy(applyToVideos = false), true, null, Measure(-9.0, 0.0), null).source)
        val attente = GainResolver.resolve(s, false, null, null, null)
        assertEquals(GainSource.PENDING, attente.source)
        assertEquals(0.0, attente.gainDb, 0.0)
    }
}
