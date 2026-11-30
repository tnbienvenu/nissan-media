package com.exemple.lecteuraudio

import com.exemple.lecteuraudio.data.Duplicates
import com.exemple.lecteuraudio.data.Lyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryAndLyricsTest {
    @Test fun duplicatesIgnoreCaseAccentsAndExtension() {
        assertEquals(Duplicates.key("Mélanine", 203_400), Duplicates.key("MELANINE.mp3", 203_100))
        assertNotEquals(Duplicates.key("Mélanine", 203_000), Duplicates.key("Mélanine", 240_000))
    }

    @Test fun parsesSyncedLrcInOrder() {
        val r = Lyrics.parse("[ar:Test]\n[00:12.50]Deux\n[00:01.00]Un\n[01:00.00][01:30.00]Refrain\n", "test")
        assertTrue(r.synced)
        assertEquals(listOf(1000L, 12500L, 60000L, 90000L), r.lines.map { it.timeMs })
        assertEquals("Un", r.lines.first().text)
    }

    @Test fun parsesPlainText() {
        val r = Lyrics.parse("Ligne 1\nLigne 2", "test")
        assertFalse(r.synced)
        assertEquals(2, r.lines.size)
    }
}
