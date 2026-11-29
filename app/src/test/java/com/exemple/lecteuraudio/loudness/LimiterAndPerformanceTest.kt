package com.exemple.lecteuraudio.loudness

import com.exemple.lecteuraudio.loudness.TestSignals.db
import com.exemple.lecteuraudio.loudness.TestSignals.lin
import com.exemple.lecteuraudio.loudness.TestSignals.meter
import com.exemple.lecteuraudio.loudness.TestSignals.referenceTruePeak
import com.exemple.lecteuraudio.loudness.TestSignals.report
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests de saturation (limiteur True Peak) et de consommation de ressources. */
class LimiterAndPerformanceTest {

    private fun runLimiter(input: FloatArray, channels: Int, fs: Int, gainDb: Double, ceilingDb: Double): Pair<DoubleArray, TruePeakLimiter> {
        val lim = TruePeakLimiter(channels, fs)
        lim.ceiling = lin(ceilingDb)
        val g = lin(gainDb)
        val frames = input.size / channels
        val total = frames + lim.latencyFrames
        val out = DoubleArray(total * channels)
        val f = DoubleArray(channels)
        for (i in 0 until total) {
            for (c in 0 until channels) f[c] = if (i < frames) input[i * channels + c] * g else 0.0
            lim.process(f)
            for (c in 0 until channels) out[i * channels + c] = f[c]
        }
        return out to lim
    }

    private fun bs1770Peak(x: DoubleArray, channels: Int): Double {
        val det = TruePeakDetector(channels)
        val f = DoubleArray(channels)
        var p = 0.0
        for (i in 0 until x.size / channels) {
            for (c in 0 until channels) f[c] = x[i * channels + c]
            p = maxOf(p, det.push(f))
        }
        repeat(TruePeakFilter.TAPS) { f.fill(0.0); p = maxOf(p, det.push(f)) }
        return db(p)
    }

    /**
     * Gain excessif volontaire (jusqu'à +12 dB) : la sortie doit rester
     * - ≤ −1 dBTP selon la mesure de la norme BS.1770 (suréchantillonnage ×4), pour tous les signaux ;
     * - ≤ −1 dBTP aussi selon une reconstruction quasi idéale pour la musique réelle (bande limitée) ;
     * - sous 0 dBTP (aucun écrêtage au convertisseur) même pour un master déjà écrêté.
     */
    @Test
    fun saturation_gainExcessif_restesousMoins1dBTP() {
        val fs = 44100
        for ((name, sig, gain, realistic) in listOf(
            Cas("musique sans perte (20 kHz) +12 dB", TestSignals.music(20.0, fs, seed = 5, peakDbfs = -1.0), 12.0, true),
            Cas("musique MP3/AAC (16 kHz) +12 dB", TestSignals.music(20.0, fs, seed = 6, peakDbfs = -1.0, bandLimitHz = 16000.0), 12.0, true),
            Cas("fs/4 à 45° +3 dB", TestSignals.sine(11025.0, 0.0, 5.0, fs, 2, phase = Math.PI / 4, fadeMs = 10.0), 3.0, true),
            Cas("master déjà écrêté +6 dB", TestSignals.loudMaster(20.0, fs), 6.0, false),
        )) {
            val inPeak = db(referenceTruePeak(DoubleArray(sig.size) { sig[it].toDouble() * lin(gain) }, 2))
            val (out, lim) = runLimiter(sig, 2, fs, gain, -1.0)
            val norme = bs1770Peak(out, 2)
            val ideal = db(referenceTruePeak(out, 2))
            report("Saturation – $name", "entrée %.2f dBTP → sortie %.2f dBTP (BS.1770) / %.2f dBTP (idéale), réduction max %.1f dB"
                .format(inPeak, norme, ideal, lim.maxGainReductionDb))
            assertTrue("$name : BS.1770 $norme dBTP", norme <= -1.0 + 0.01)
            if (realistic) assertTrue("$name : idéale $ideal dBTP", ideal <= -1.0 + 0.05)
            else assertTrue("$name : pas d'écrêtage ($ideal dBTP)", ideal < 0.0)
            assertTrue("pas de NaN", out.none { it.isNaN() || it.isInfinite() })
        }
    }

    private data class Cas(val name: String, val sig: FloatArray, val gain: Double, val realistic: Boolean)

    /**
     * Pire cas synthétique, hors du champ de la norme : bruit blanc couvrant tout le spectre
     * jusqu'à Nyquist, avec attaques instantanées. Un tel signal n'existe pas dans un enregistrement
     * réel (filtré par le convertisseur ou l'encodeur) ; sa crête « idéale » dépend de la longueur du
     * filtre de reconstruction (phénomène de Gibbs). Mesure rapportée, avec une borne large.
     */
    @Test
    fun saturation_pireCasSynthetique_rapporte() {
        val fs = 44100
        val sig = TestSignals.music(20.0, fs, seed = 5, peakDbfs = -1.0, bandLimitHz = 0.0)
        val (out, _) = runLimiter(sig, 2, fs, 12.0, -1.0)
        val outPeak = db(referenceTruePeak(out, 2))
        val det = TruePeakDetector(2); val f = DoubleArray(2); var p = 0.0
        for (i in 0 until out.size / 2) { f[0] = out[2 * i]; f[1] = out[2 * i + 1]; p = maxOf(p, det.push(f)) }
        report("Pire cas synthétique (bruit plein spectre +12 dB)",
            "%.2f dBTP selon BS.1770 ×4 ; %.2f dBTP selon une reconstruction quasi idéale".format(db(p), outPeak))
        assertTrue("selon la mesure BS.1770", db(p) <= -1.0 + 0.01)
        assertTrue("pas d'écrêtage au convertisseur", outPeak < 0.0)
    }

    @Test
    fun transparence_sousLePlafond_identiqueBitABit() {
        val fs = 48000
        val sig = TestSignals.music(10.0, fs, seed = 9, peakDbfs = -6.0) // crête vraie bien sous −1 dBTP
        val (out, lim) = runLimiter(sig, 2, fs, 0.0, -1.0)
        val d = lim.latencyFrames
        var maxErr = 0.0
        for (i in 0 until sig.size / 2) for (c in 0..1) {
            maxErr = maxOf(maxErr, kotlin.math.abs(out[(i + d) * 2 + c] - sig[i * 2 + c]))
        }
        report("Transparence sous le plafond", "écart max %.1e, trames limitées %d, latence %.2f ms"
            .format(maxErr, lim.framesLimited, d * 1000.0 / fs))
        assertEquals(0.0, maxErr, 0.0)
        assertEquals(0L, lim.framesLimited)
    }

    @Test
    fun dynamique_preservee_parLeCalculDuGain() {
        // Piste douce normalisée : avec « préserver la dynamique », le gain choisi ne déclenche pas le limiteur
        val fs = 44100
        val sig = TestSignals.music(30.0, fs, seed = 11, peakDbfs = -4.0)
        val r = meter(sig, fs, 2)
        val d = GainResolver.resolve(NormSettings(), false, null, Measure(r.integratedLufs, r.truePeakDbtp), null)
        val (out, lim) = runLimiter(sig, 2, fs, d.gainDb, -1.0)
        val after = meter(out.map { it.toFloat() }.toFloatArray(), fs, 2)
        report("Dynamique préservée (piste %.1f LUFS, %.1f dBTP)".format(r.integratedLufs, r.truePeakDbtp),
            "gain %+.2f dB → %.2f LUFS, %.2f dBTP, trames limitées %d".format(d.gainDb, after.integratedLufs, after.truePeakDbtp, lim.framesLimited))
        assertTrue("le limiteur n'agit (presque) pas", lim.framesLimited < fs / 100)
        assertEquals("sonie = mesure + gain", r.integratedLufs + d.gainDb, after.integratedLufs, 0.1)
    }

    @Test
    fun normalisation_bouclecomplete_atteintLaCible() {
        // Piste forte (−8 LUFS) ramenée à −14 LUFS
        val fs = 44100
        val sig = TestSignals.loudMaster(30.0, fs)
        val r = meter(sig, fs, 2)
        val d = GainResolver.resolve(NormSettings(), false, null, Measure(r.integratedLufs, r.truePeakDbtp), null)
        val (out, _) = runLimiter(sig, 2, fs, d.gainDb, -1.0)
        val after = meter(out.map { it.toFloat() }.toFloatArray(), fs, 2)
        report("Boucle complète master fort", "%.2f LUFS, %.2f dBTP → gain %+.2f dB%s → %.2f LUFS, %.2f dBTP"
            .format(r.integratedLufs, r.truePeakDbtp, d.gainDb, if (d.cappedByPeak) " (réduit pour la crête)" else "",
                after.integratedLufs, after.truePeakDbtp))
        // Sonie obtenue = mesure + gain ; la cible est atteinte sauf réduction volontaire pour la crête
        assertEquals(r.integratedLufs + d.gainDb, after.integratedLufs, 0.1)
        assertEquals(-14.0, after.integratedLufs, if (d.cappedByPeak) 0.5 else 0.1)
        assertTrue(after.truePeakDbtp <= -1.0 + 0.05)
    }

    // ----- Ressources -----

    @Test
    fun performance_analyse_et_lecture() {
        val fs = 44100
        val sig = TestSignals.music(60.0, fs, seed = 3)
        // Préchauffage JIT
        meter(sig, fs, 2)
        runLimiter(sig, 2, fs, 0.0, -1.0)

        var t0 = System.nanoTime()
        meter(sig, fs, 2)
        val analyseSec = (System.nanoTime() - t0) / 1e9
        t0 = System.nanoTime()
        runLimiter(sig, 2, fs, 6.0, -1.0)
        val limiterSec = (System.nanoTime() - t0) / 1e9

        val xAnalyse = 60.0 / analyseSec
        val xLimiter = 60.0 / limiterSec
        report("Vitesse analyse BS.1770 (JVM)", "%.0f× temps réel (1 min stéréo en %.0f ms)".format(xAnalyse, analyseSec * 1000))
        report("Vitesse limiteur True Peak (JVM)", "%.0f× temps réel ; charge CPU en lecture ≈ %.2f %% d'un cœur".format(xLimiter, 100.0 / xLimiter))
        assertTrue("analyse > 20× temps réel", xAnalyse > 20)
        assertTrue("limiteur > 20× temps réel", xLimiter > 20)
    }

    @Test
    fun memoire_cacheEtLimiteur() {
        val fs = 44100
        val r = meter(TestSignals.music(240.0, fs, seed = 4), fs, 2) // piste de 4 min
        val bytes = LoudnessHistogram.encode(r.histogram).size
        report("Taille en cache d'une piste de 4 min", "$bytes octets d'histogramme (+ ~60 octets de données)")
        report("Cache estimé pour 5 000 titres", "%.1f Mo".format(5000.0 * (bytes + 120) / 1e6))
        assertTrue("cache compact", bytes < 6000)
    }
}
