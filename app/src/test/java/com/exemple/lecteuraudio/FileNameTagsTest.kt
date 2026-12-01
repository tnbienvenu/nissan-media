package com.exemple.lecteuraudio

import com.exemple.lecteuraudio.data.FileNameTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileNameTagsTest {
    @Test fun titleThenArtistWithAmpersand() {
        val r = FileNameTags.parse("13 Tu es puissant - Deborah Lukalu & Lord Lombo")
        assertEquals("Tu es puissant", r.title)
        assertEquals("Deborah Lukalu & Lord Lombo", r.artist)
    }

    @Test fun honorificArtistWithUnderscore() {
        val r = FileNameTags.parse("Apôtre Mohammed Sanogo_Je m'attends à toi")
        assertEquals("Je m'attends à toi", r.title)
        assertEquals("Apôtre Mohammed Sanogo", r.artist)
    }

    @Test fun defaultArtistDashTitle() {
        val r = FileNameTags.parse("03. Magic System - Premier Gaou (Official Video)")
        assertEquals("Premier Gaou", r.title)
        assertEquals("Magic System", r.artist)
    }

    @Test fun noSeparator() {
        val r = FileNameTags.parse("07 Bonne arrivée")
        assertEquals("Bonne arrivée", r.title)
        assertNull(r.artist)
    }
}
