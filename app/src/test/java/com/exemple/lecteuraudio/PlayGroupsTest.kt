package com.exemple.lecteuraudio

import com.exemple.lecteuraudio.data.PlayGroup
import com.exemple.lecteuraudio.data.PlayGroups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayGroupsTest {
    private val groups = listOf(
        PlayGroup("A", listOf(1, 2), folder = "A"),
        PlayGroup("B", listOf(3, 4), folder = "B"),
        PlayGroup("Liste", listOf(2, 3)),
    )

    @Test fun `la file egale a un ensemble le designe`() {
        assertEquals(2, PlayGroups.current(groups, listOf(3, 2), "A"))
    }

    @Test fun `sinon on retombe sur le dossier du titre en cours`() {
        assertEquals(1, PlayGroups.current(groups, listOf(3, 4, 9), "B"))
        assertEquals(-1, PlayGroups.current(groups, listOf(7), "Z"))
    }

    @Test fun `voisin circulaire`() {
        assertEquals("B", PlayGroups.neighbour(groups, 0, +1)?.name)
        assertEquals("A", PlayGroups.neighbour(groups, 2, +1)?.name)
        assertEquals("Liste", PlayGroups.neighbour(groups, 0, -1)?.name)
    }

    @Test fun `sans ensemble courant`() {
        assertEquals("A", PlayGroups.neighbour(groups, -1, +1)?.name)
        assertEquals("Liste", PlayGroups.neighbour(groups, -1, -1)?.name)
        assertNull(PlayGroups.neighbour(emptyList(), 0, +1))
    }
}
