package com.exemple.lecteuraudio.loudness

import com.exemple.lecteuraudio.loudness.TestSignals.concat
import com.exemple.lecteuraudio.loudness.TestSignals.meter
import com.exemple.lecteuraudio.loudness.TestSignals.report
import com.exemple.lecteuraudio.loudness.TestSignals.sine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Conformité ITU-R BS.1770-4, d'après les signaux de l'EBU Tech 3341 (tolérance ±0,1 LU). */
class LoudnessMeterTest {

    @Test
    fun coefficientsK_48kHz_conformesALaNorme() {
        val k = KWeighting.coefficients(48000)
        val expected = doubleArrayOf(
            1.53512485958697, -2.69169618940638, 1.19839281085285, -1.69065929318241, 0.73248077421585,
            1.0, -2.0, 1.0, -1.99004745483398, 0.99007225036621,
        )
        for (i in expected.indices) assertEquals("coefficient $i", expected[i], k[i], 1e-6)
    }

    @Test
    fun ebu3341_test1_sinus1kHz_moins23dBFS() {
        val r = meter(sine(1000.0, -23.0, 20.0, 48000, 2), 48000, 2)
        report("EBU 3341 test 1 (attendu −23,0 LUFS)", "%.2f LUFS".format(r.integratedLufs))
        assertEquals(-23.0, r.integratedLufs, 0.1)
    }

    @Test
    fun ebu3341_test2_sinus1kHz_moins33dBFS() {
        val r = meter(sine(1000.0, -33.0, 20.0, 48000, 2), 48000, 2)
        report("EBU 3341 test 2 (attendu −33,0 LUFS)", "%.2f LUFS".format(r.integratedLufs))
        assertEquals(-33.0, r.integratedLufs, 0.1)
    }

    @Test
    fun ebu3341_test3_seuilRelatif() {
        val fs = 48000
        val s = concat(sine(1000.0, -36.0, 10.0, fs, 2), sine(1000.0, -23.0, 60.0, fs, 2), sine(1000.0, -36.0, 10.0, fs, 2))
        val r = meter(s, fs, 2)
        report("EBU 3341 test 3 (attendu −23,0 LUFS)", "%.2f LUFS".format(r.integratedLufs))
        assertEquals(-23.0, r.integratedLufs, 0.1)
    }

    @Test
    fun ebu3341_test4_seuilsAbsoluEtRelatif() {
        val fs = 48000
        val s = concat(
            sine(1000.0, -72.0, 10.0, fs, 2), sine(1000.0, -36.0, 10.0, fs, 2), sine(1000.0, -23.0, 60.0, fs, 2),
            sine(1000.0, -36.0, 10.0, fs, 2), sine(1000.0, -72.0, 10.0, fs, 2),
        )
        val r = meter(s, fs, 2)
        report("EBU 3341 test 4 (attendu −23,0 LUFS)", "%.2f LUFS".format(r.integratedLufs))
        assertEquals(-23.0, r.integratedLufs, 0.1)
    }

    @Test
    fun ebu3341_test5_niveauxMelanges() {
        val fs = 48000
        val s = concat(sine(1000.0, -26.0, 20.0, fs, 2), sine(1000.0, -20.0, 20.1, fs, 2), sine(1000.0, -26.0, 20.0, fs, 2))
        val r = meter(s, fs, 2)
        report("EBU 3341 test 5 (attendu −23,0 LUFS)", "%.2f LUFS".format(r.integratedLufs))
        assertEquals(-23.0, r.integratedLufs, 0.1)
    }

    @Test
    fun frequencesDechantillonnage_44k1_96k() {
        for (fs in intArrayOf(44100, 96000)) {
            val r = meter(sine(1000.0, -23.0, 10.0, fs, 2), fs, 2)
            report("Sinus 1 kHz −23 dBFS à $fs Hz", "%.2f LUFS".format(r.integratedLufs))
            assertEquals("fs=$fs", -23.0, r.integratedLufs, 0.1)
        }
    }

    @Test
    fun mono_compteCommeDoubleMono() {
        val r = meter(sine(1000.0, -23.0, 10.0, 48000, 1), 48000, 1)
        assertEquals(-23.0, r.integratedLufs, 0.1)
    }

    @Test
    fun cinqPointUn_LFEIgnore() {
        val fs = 48000
        val frames = fs * 10
        val s = FloatArray(frames * 6)
        val a = TestSignals.lin(-23.0)
        for (i in 0 until frames) {
            val v = (a * kotlin.math.sin(2 * Math.PI * 1000 * i / fs)).toFloat()
            s[i * 6] = v; s[i * 6 + 1] = v                 // L, R
            s[i * 6 + 3] = 0.9f * kotlin.math.sin(2 * Math.PI * 60 * i / fs).toFloat() // LFE fort
        }
        val r = meter(s, fs, 6)
        assertEquals("le LFE ne doit pas compter", -23.0, r.integratedLufs, 0.1)
    }

    @Test
    fun silence_etTropCourt_sansValeur() {
        val silence = FloatArray(48000 * 5 * 2)
        assertTrue(meter(silence, 48000, 2).integratedLufs.isInfinite())
        val court = sine(1000.0, -10.0, 0.3, 48000, 2)
        assertTrue("< 400 ms : aucune mesure", meter(court, 48000, 2).integratedLufs.isInfinite())
    }

    @Test
    fun histogramme_fideleALaMesureExacte() {
        val fs = 44100
        for (seed in 1..4) {
            val m = TestSignals.music(30.0, fs, seed)
            val r = meter(m, fs, 2)
            val viaHist = LoudnessHistogram.integrated(r.histogram)
            assertEquals("graine $seed", r.integratedLufs, viaHist, 0.05)
            val decoded = LoudnessHistogram.decode(LoudnessHistogram.encode(r.histogram))
            assertTrue("encodage sans perte", decoded.contentEquals(r.histogram))
        }
    }

    @Test
    fun album_egalAMesureDeLaConcatenation() {
        val fs = 44100
        val a = TestSignals.music(40.0, fs, seed = 2, peakDbfs = -1.0)
        val b = TestSignals.music(40.0, fs, seed = 3, peakDbfs = -9.0) // piste plus douce
        val ra = meter(a, fs, 2)
        val rb = meter(b, fs, 2)
        val album = LoudnessHistogram.integrated(LoudnessHistogram.sum(listOf(ra.histogram, rb.histogram)))
        val direct = meter(concat(a, b), fs, 2).integratedLufs
        report("Album (2 pistes) via histogrammes vs concaténation", "%.2f vs %.2f LUFS".format(album, direct))
        assertEquals(direct, album, 0.1)
        assertTrue("l'album se situe entre ses pistes", album < ra.integratedLufs && album > rb.integratedLufs)
    }
}
