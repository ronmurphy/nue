// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.cells

import dev.nue.glass.PanelStyle
import dev.nue.glass.SectionBackground
import dev.nue.clock.ClockStyle
import dev.victorialauncher.data.NueSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CellsTest {
    private val one = Cells(listOf(Cell(1, 0, 0, 10_000, 10_000, listOf("clock", "a", "b"))))
    private fun Cells.valid() = Cells.decode(encode()) == this

    @Test fun `a slash divides one cell and each side keeps what was on it`() {
        val two = one.split(1, false, 5000) { mapOf("clock" to 1000, "a" to 6000, "b" to 7000)[it] }!!
        assertEquals(listOf(listOf("clock"), listOf("a", "b")), two.list.map { it.items })
        val three = two.split(2, true, 5000) { mapOf("a" to 2000, "b" to 8000)[it] }!!
        assertEquals(3, three.list.size)
        assertEquals(two.list[0], three.list[0])
        assertTrue(three.valid())
    }

    @Test fun `what is not on show goes with the thing before it, and a full side keeps its id`() {
        val two = one.split(1, false, 5000) { if (it == "a") 8000 else null }!!
        assertEquals(listOf("clock", "a", "b"), two[1]!!.items)
        assertEquals(5000, two[1]!!.top)
    }

    @Test fun `cells join only when they make a rectangle`() {
        val cells = one.split(1, false, 5000) { 1000 }!!.split(2, true, 5000) { null }!!
        assertNull(cells.join(1, 2))
        assertEquals(2, cells.join(2, 3)!!.list.size)
        // Quarters join either way, whichever way they were cut.
        val quarters = cells.split(1, true, 5000) { 1000 }!!
        val upper = quarters.at(1000, 1000)!!.id
        val lower = quarters.at(1000, 9000)!!.id
        assertTrue(quarters.join(upper, lower)!!.valid())
    }

    @Test fun `apps side by side are joined line by line`() {
        val cells = Cells(listOf(Cell(1, 0, 0, 5000, 10_000, listOf("a", "c")), Cell(2, 5000, 0, 10_000, 10_000, listOf("b", "d", "e"))))
        assertEquals(listOf("a", "b", "c", "d", "e"), cells.join(2, 1)!!.list.single().items)
    }

    @Test fun `each wall of four quarters moves alone`() {
        val quarters = one.split(1, false, 5000) { 1 }!!.split(1, true, 5000) { 1 }!!.let { it.split(it.at(1, 9999)!!.id, true, 5000) { null }!! }
        assertEquals(4, quarters.walls().size)
        val wall = quarters.walls().first { it.upright && it.from == 0 }
        val moved = quarters.move(wall, 3000)
        assertTrue(moved.valid())
        assertEquals(5000, moved.at(1, 9999)!!.right)
        assertEquals(3, moved.walls().size)
    }

    @Test fun `a wall stops at the smallest a cell may be, and is not pushed by one already smaller`() {
        val cells = one.split(1, false, 5000) { 1 }!!
        val wall = cells.walls().single()
        assertEquals(2000..9000, cells.range(wall) { if (it.id == 1) 2000 else 1000 })
        assertEquals(5000..9000, cells.range(wall) { if (it.id == 1) 7000 else 1000 })
    }

    @Test fun `any run of slashes, joins and moves still covers the screen`() {
        val random = Random(7)
        repeat(60) {
            var cells = one
            repeat(40) {
                val cell = cells.list.random(random)
                when (random.nextInt(3)) {
                    0 -> cells = cells.split(cell.id, random.nextBoolean(), cells.snap(random.nextInt(10_000), true, 200)) { null } ?: cells
                    1 -> cells = cells.join(cell.id, cells.list.random(random).id) ?: cells
                    else -> cells.walls().randomOrNull(random)?.let { wall ->
                        val range = cells.range(wall) { 400 }
                        cells = cells.move(wall, range.random(random))
                    }
                }
                assertTrue(cells.encode(), cells.valid())
                assertEquals(listOf("a", "b", "clock"), cells.list.flatMap { it.items }.sorted())
            }
        }
    }

    @Test fun `new things find a cell and missing ones keep theirs`() {
        val cells = one.split(1, false, 5000) { 1 }!!
        assertEquals(listOf("widget:5"), cells.with(listOf("clock", "widget:5"), null)[2]!!.items)
        assertEquals(listOf("clock", "a", "b", "new"), cells.with(listOf("clock", "new"), null)[1]!!.items)
        assertEquals(listOf("new"), cells.with(listOf("new"), 2)[2]!!.items)
        val stacked = Cells(listOf(Cell(1, 0, 0, 10_000, 10_000, listOf("stack:1,2"))))
        assertEquals(stacked, stacked.with(listOf("widget:1", "widget:2"), null))
    }

    @Test fun `a block taken off leaves its cell free, and comes back as it was`() {
        val cells = one.split(1, false, 5000) { 1 }!!.put("clock", 2, 0)
        val left = cells.without("clock")
        assertEquals(emptyList<String>(), left[2]!!.items)
        assertEquals(cells[1], left[1])
        assertEquals(listOf("clock"), left.with(listOf("clock"), null)[2]!!.items)
        val tall = NueSettings(clock = ClockStyle.TALL, recents = true)
        assertEquals(ClockStyle.OFF, tall.showing("clock", false).clock)
        assertEquals(ClockStyle.TALL, tall.showing("clock", false).showing("clock", true).clock)
        assertEquals(false, tall.showing("recents", false).recents)
        val state = CellState()
        state.remember(cells); state.remember(cells); state.remember(cells, "clock")
        assertEquals(cells to "clock", state.undo())
        assertEquals(cells to null, state.undo())
        assertEquals(null, state.undo())
    }

    @Test fun `moving a thing within its cell and to another`() {
        assertEquals(listOf("a", "clock", "b"), one.put("clock", 1, 2).list.single().items)
        assertEquals(listOf("b", "clock", "a"), one.put("b", 1, 0).list.single().items)
        assertEquals(listOf("a"), one.split(1, true, 5000) { 1 }!!.put("a", 2, 9)[2]!!.items)
    }

    @Test fun `everything is read back, and nonsense is not`() {
        val style = CellStyle(CellAlign.RIGHT, 700, 12, 48, 4, 3, true, SectionBackground(PanelStyle.LIQUID))
        val cells = Cells(listOf(Cell(4, 0, 0, 10_000, 10_000, listOf("a|b,c/d#0", "stack:1,2"), style)))
        assertEquals(cells, Cells.decode(cells.encode()))
        assertNull(Cells.decode(null))
        assertNull(Cells.decode("1,0,0,5000,10000|LEFT,0,,,,,0,|"))
        assertNull(Cells.decode("nonsense"))
    }

    @Test fun `snapping takes a line that is near, or else the grid`() {
        val cells = one.split(1, false, 5130) { 1 }!!
        assertEquals(5130, cells.snap(5000, false, 150))
        assertEquals(3000, cells.snap(3040, false, 150))
    }

    @Test fun `the old home screen becomes cells one under another`() {
        val cells = cellsFrom(listOf(
            OldBlock(listOf("a", "b"), 6000f, 9000f, CellStyle(), false),
            OldBlock(listOf("clock"), 500f, 2000f, CellStyle(), false),
            OldBlock(listOf("widget:1"), 2500f, 4000f, CellStyle(), true),
        ))
        assertEquals(listOf(0, 2500, 4000), cells.list.map { it.top })
        assertEquals(listOf("clock"), cells.list.first().items)
        assertTrue(cells.valid())
        val low = cellsFrom(listOf(OldBlock(listOf("widget:1"), 2500f, 4000f, CellStyle(), true)))
        assertNotNull(Cells.decode(low.encode()))
        assertEquals(listOf(emptyList(), listOf("widget:1"), emptyList()), low.list.sortedBy { it.top }.map { it.items })
        assertTrue(cellsFrom(emptyList()).valid())
    }
}
