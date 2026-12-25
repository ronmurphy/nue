// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.recents

import dev.nue.cells.Cell
import dev.nue.cells.Cells
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentsGridTest {
    @Test
    fun `a pinned app keeps its place while the others go by`() {
        val pins = mapOf("b" to 1)
        assertEquals(listOf("a", "b", "c", "d"), placeRecents(listOf("a", "b", "c", "d"), pins, 4))
        assertEquals(listOf("x", "b", "a", "c"), placeRecents(listOf("x", "a", "b", "c", "d"), pins, 4))
        assertEquals("not used for weeks", listOf("x", "b", "a"), placeRecents(listOf("x", "a"), pins, 4))
        assertEquals("let go, it takes its turn", listOf("x", "a", "b", "c"), placeRecents(listOf("x", "a", "b", "c"), emptyMap(), 4))
    }

    @Test
    fun `pinned apps are never lost while there is room`() {
        assertEquals("too few apps leave a gap", listOf("a", null, "p"), placeRecents(listOf("a"), mapOf("p" to 2), 6))
        assertEquals("a smaller grid", listOf("a", "b", "p", "q"), placeRecents(listOf("a", "b", "c"), mapOf("p" to 6, "q" to 7), 4))
        assertEquals("two for one place", setOf("a", "p", "q"), placeRecents(listOf("a"), mapOf("p" to 0, "q" to 0), 3).toSet())
        for (n in 1..12) assertTrue(placeRecents((1..20).toList(), mapOf(3 to 9, 5 to 0, 7 to 4), n).let { it.size == n && it.toSet().size == n && null !in it })
    }

    @Test
    fun `as many as there is room for`() {
        assertEquals(RecentsRoom(4, 2), recentsRoom(290f, 170f, 48, 81f, names = true))
        assertEquals("never none", RecentsRoom(1, 1), recentsRoom(20f, 10f, 48, 81f, names = true))
        assertTrue(recentsRoom(800f, 900f, 24, 38f, names = false).count <= 12)
    }

    @Test
    fun `places are saved and read`() {
        val pins = mapOf("a.b/c.D" to 3, "x y#1" to 0)
        assertEquals(pins, decodePlaces(encodePlaces(pins)))
        assertEquals(emptyMap<String, Int>(), decodePlaces(null))
        assertEquals(emptyMap<String, Int>(), decodePlaces("junk\n\n4"))
    }

    @Test
    fun `without a free cell it gets half of the largest`() {
        val cells = Cells(listOf(Cell(1, 0, 0, Cells.FULL, 3000, listOf(Cells.CLOCK)), Cell(2, 0, 3000, Cells.FULL, Cells.FULL, listOf("a", "b"))))
        val with = cells.with(listOf(Cells.CLOCK, "a", "b", Cells.RECENTS), null)
        assertEquals(3, with.list.size)
        assertEquals(listOf(Cells.RECENTS), with.holding(Cells.RECENTS)!!.items)
        assertEquals(listOf("a", "b"), with.holding("a")!!.items)
        assertTrue("over the apps", with.holding(Cells.RECENTS)!!.top < with.holding("a")!!.top)
        assertEquals("only once", with, with.with(listOf(Cells.CLOCK, "a", "b", Cells.RECENTS), null))
    }
}
