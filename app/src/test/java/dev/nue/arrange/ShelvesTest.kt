// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.arrange

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import dev.victorialauncher.ui.home.HomeLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShelvesTest {
    private val old = listOf("clock" to 0, "group:g" to 0)
    private fun rows(layout: List<Pair<String, Int>>) = HomeLayout.interleave(listOf("a", "b"), layout) { it }
    private fun token(row: String) = row.takeIf { it.length > 1 }

    @Test
    fun `a layout from before shelves keeps its look`() {
        assertEquals(listOf("clock", "group:g", Shelves.MIDDLE, Shelves.BOTTOM, "a", "b"), rows(Shelves.placed(old, low = true, centered = true)))
        assertEquals(listOf("clock", "group:g", Shelves.MIDDLE, "a", "b", Shelves.BOTTOM), rows(Shelves.placed(old, low = false, centered = true)))
        assertEquals(listOf("clock", "group:g", "a", "b", Shelves.MIDDLE, Shelves.BOTTOM), rows(Shelves.placed(old, low = false, centered = false)))
        val stored = old + listOf(Shelves.MIDDLE to 1, Shelves.BOTTOM to 1)
        assertEquals(stored, Shelves.placed(stored, low = true, centered = true))
    }

    @Test
    fun `apps next to each other are one unit, and those carried another`() {
        val rows = listOf("clock", "a", Shelves.MIDDLE, "b", "c", "group:g", "d")
        val places = Shelves.places(rows, ::token)
        assertEquals(listOf("clock", "apps:TOP", Shelves.MIDDLE, "apps:MIDDLE", "apps:MIDDLE", "group:g", "apps:MIDDLE:1"), places.map { it.unit })
        assertEquals(listOf(0, 1), places.slice(3..4).map { it.inUnit })
        assertEquals(Shelf.MIDDLE, places.last().shelf)
        val apart = Shelves.places(rows, ::token) { it == "c" }
        assertEquals(listOf("apps:MIDDLE", "apps:MIDDLE:1"), apart.slice(3..4).map { it.unit })
    }

    @Test
    fun `a block of apps goes over a shelf's edge together`() {
        val cells = mapOf(
            "clock" to DragCell(Rect(0f, 0f, 400f, 100f), true), Shelves.MIDDLE to DragCell(Rect(0f, 110f, 400f, 140f), true),
            Shelves.BOTTOM to DragCell(Rect(0f, 200f, 400f, 230f), true),
            "a" to DragCell(Rect(0f, 240f, 200f, 300f), false), "b" to DragCell(Rect(200f, 240f, 400f, 300f), false),
        )
        val order = listOf("clock", Shelves.MIDDLE, Shelves.BOTTOM, "a", "b")
        val block = Rect(0f, 240f, 400f, 300f)
        assertNull(carriedTo(order, setOf("a", "b"), { it }, cells, block.translate(Offset(0f, -10f))))
        assertEquals(
            listOf("clock", Shelves.MIDDLE, "a", "b", Shelves.BOTTOM),
            carriedTo(order, setOf("a", "b"), { it }, cells, block.translate(Offset(0f, -40f))),
        )
        assertEquals(
            listOf("clock", Shelves.MIDDLE, "a", Shelves.BOTTOM, "b"),
            carriedTo(order, setOf("a"), { it }, cells, cells.getValue("a").rect.translate(Offset(0f, -40f))),
        )
    }

    @Test
    fun `lifts are kept and give room`() {
        val lifts = mapOf("apps:BOTTOM" to 80, "clock" to -20, "widget:7" to 0)
        assertEquals(lifts, Shelves.decode(Shelves.encode(lifts)))
        assertEquals(emptyMap<String, Int>(), Shelves.decode("x;=3;"))
        assertEquals(20 to 0, Shelves.room(Shelf.TOP, -20))
        assertEquals(2f, Shelves.share(Shelf.MIDDLE, 40) + Shelves.share(Shelf.BOTTOM, 40), 0.001f)
        assertEquals(1.4f, Shelves.share(Shelf.BOTTOM, 40), 0.001f)
        assertEquals(0..110, Shelves.liftRange(Shelf.BOTTOM, 80, 30))
        assertEquals(-50..0, Shelves.liftRange(Shelf.TOP, -20, 30))
        assertEquals(0 to 80, Shelves.room(Shelf.BOTTOM, 80))
    }
}
