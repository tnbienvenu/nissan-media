package com.exemple.lecteuraudio.matinale

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MatinaleTest {

    private val now = RfiFeed.parseDate("Thu, 17 Dec 2026 07:30:00 GMT")!!

    @Test fun datesRfc1123_etRfc822() {
        assertEquals(now, RfiFeed.parseDate("Thu, 17 Dec 2026 07:30:00 +0000"))
        assertEquals(now, RfiFeed.parseDate("17 Dec 2026 07:30:00 GMT"))
        assertEquals(now - 3_600_000L, RfiFeed.parseDate("Thu, 17 Dec 2026 07:30:00 +0100"))
        assertNull(RfiFeed.parseDate("demain matin"))
        assertNull(RfiFeed.parseDate(""))
    }

    @Test fun nettoyage_entitesEtBalises() {
        assertEquals("Côte d'Ivoire : l'élection « très » attendue", RfiFeed.clean("C&ocirc;te d&#39;Ivoire&nbsp;: l&rsquo;&eacute;lection &laquo; tr&egrave;s &raquo; attendue".replace("&rsquo;", "'")))
        assertEquals("Paix & sécurité", RfiFeed.clean("<b>Paix &amp; s&#233;curit&#xE9;</b>"))
        assertEquals("a b", RfiFeed.clean("  a \n\t b  "))
    }

    @Test fun cleDeDedoublonnage_ignoreAccentsEtPonctuation() {
        assertEquals(RfiFeed.normalizeTitle("Côte d'Ivoire : le président !"), RfiFeed.normalizeTitle("cote d ivoire le president"))
    }

    @Test fun selection_24h_tri_doublons_plafond() {
        val h = 3_600_000L
        val items = listOf(
            RfiItem("Trop ancien", now - 25 * h),
            RfiItem("Récent A", now - 1 * h),
            RfiItem("Récent B", now - 5 * h),
            RfiItem("RÉCENT B", now - 6 * h),          // doublon de titre
            RfiItem("Dans 4 minutes", now + 4 * 60_000L),
            RfiItem("Trop dans le futur", now + 10 * 60_000L),
            RfiItem("Limite 24 h", now - 24 * h),
        )
        val picked = RfiFeed.select(items, now, 10).map { it.title }
        assertEquals(listOf("Dans 4 minutes", "Récent A", "Récent B", "Limite 24 h"), picked)
        assertEquals(2, RfiFeed.select(items, now, 2).size)
        assertTrue(RfiFeed.select(items, now, 0).isEmpty())
    }

    @Test fun selection_partageLesTitresDejaVusEntreFlux() {
        val seen = HashSet<String>()
        val a = RfiFeed.select(listOf(RfiItem("Même titre", now - 1000)), now, 5, seen)
        val b = RfiFeed.select(listOf(RfiItem("même titre", now - 2000), RfiItem("Autre", now - 3000)), now, 5, seen)
        assertEquals(1, a.size)
        assertEquals(listOf("Autre"), b.map { it.title })
    }

    @Test fun plageHoraire_simpleEtPasseMinuit() {
        assertTrue(MatinaleRules.inWindow(7 * 60, 6 * 60, 10 * 60))
        assertTrue(MatinaleRules.inWindow(6 * 60, 6 * 60, 10 * 60))
        assertTrue(MatinaleRules.inWindow(10 * 60, 6 * 60, 10 * 60))
        assertFalse(MatinaleRules.inWindow(10 * 60 + 1, 6 * 60, 10 * 60))
        assertFalse(MatinaleRules.inWindow(5 * 60 + 59, 6 * 60, 10 * 60))
        assertTrue(MatinaleRules.inWindow(23 * 60, 22 * 60, 2 * 60))
        assertTrue(MatinaleRules.inWindow(60, 22 * 60, 2 * 60))
        assertFalse(MatinaleRules.inWindow(12 * 60, 22 * 60, 2 * 60))
    }

    @Test fun antiRepetition() {
        val min = 60_000L
        assertFalse(MatinaleRules.tooSoon(0L, 1_000_000L, 120))
        assertTrue(MatinaleRules.tooSoon(1_000_000L, 1_000_000L + 119 * min, 120))
        assertFalse(MatinaleRules.tooSoon(1_000_000L, 1_000_000L + 120 * min, 120))
        assertFalse(MatinaleRules.tooSoon(1_000_000L, 1_000_000L + 5 * min, 0))
    }

    @Test fun autoradio_adressePrioritaire_sinonNom() {
        assertTrue(MatinaleRules.sameDevice("AA:BB:CC:DD:EE:FF", "Nissan", "aa:bb:cc:dd:ee:ff", null))
        assertFalse(MatinaleRules.sameDevice("AA:BB:CC:DD:EE:FF", "Nissan", "11:22:33:44:55:66", "Nissan"))
        assertTrue(MatinaleRules.sameDevice("", "Nissan", "11:22:33:44:55:66", "nissan"))
        assertFalse(MatinaleRules.sameDevice("", "", "11:22:33:44:55:66", "Nissan"))
    }

    @Test fun formatHeure() {
        assertEquals("06:00", MatinaleRules.formatMinutes(360))
        assertEquals("10:05", MatinaleRules.formatMinutes(605))
        assertNotNull(RfiFeed.AFRICA_URL)
    }

    @Test fun dernierJournalPrefereLesJournaux() {
        val eps = listOf(
            RfiEpisode("Tranche d'information afrique 04/11 05h43 GMT", 300L, "u1"),
            RfiEpisode("Journal afrique 04/11/2026 05h30 GMT", 200L, "u2"),
            RfiEpisode("Journal afrique 04/11/2026 04h30 GMT", 100L, "u3"),
        )
        assertEquals("u2", RfiFeed.latestJournal(eps)?.url)
    }

    @Test fun dernierJournalSansTitreJournal() {
        val eps = listOf(RfiEpisode("Tranche A", 100L, "a"), RfiEpisode("Tranche B", 200L, "b"))
        assertEquals("b", RfiFeed.latestJournal(eps)?.url)
        assertNull(RfiFeed.latestJournal(emptyList()))
    }
}
