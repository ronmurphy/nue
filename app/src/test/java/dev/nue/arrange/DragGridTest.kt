// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.arrange

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DragGridTest {
    // The clock, then two rows of two apps, then a fifth app on its own.
    private val clock = DragCell(Rect(0f, 0f, 400f, 200f), wide = true)
    private fun app(column: Int, row: Int) = DragCell(Rect(column * 200f, 210f + row * 60, column * 200f + 200, 260f + row * 60), wide = false)
    private val home = listOf(clock, app(0, 0), app(1, 0), app(0, 1), app(1, 1), app(0, 2))
    private fun carried(cell: DragCell, x: Float, y: Float) = cell.rect.translate(Offset(x, y))

    @Test
    fun `an app takes the place it is over, across and down`() {
        assertNull(dragTarget(home, 1, carried(home[1], 40f, 10f)))
        assertEquals(2, dragTarget(home, 1, carried(home[1], 190f, 0f)))
        assertEquals(4, dragTarget(home, 1, carried(home[1], 190f, 60f)))
        assertEquals(1, dragTarget(home, 4, carried(home[4], -190f, -60f)))
        assertEquals(5, dragTarget(home, 2, carried(home[2], -200f, 120f)))
    }

    @Test
    fun `an app passes the clock only past its middle`() {
        assertNull(dragTarget(home, 1, carried(home[1], 0f, -100f)))
        assertEquals(0, dragTarget(home, 1, carried(home[1], 0f, -120f)))
    }

    @Test
    fun `the clock never lands between two apps side by side`() {
        assertEquals(2, dragTarget(home, 0, carried(clock, 0f, 40f)))
        assertEquals(4, dragTarget(home, 0, carried(clock, 0f, 100f)))
        assertEquals(5, dragTarget(home, 0, carried(clock, 0f, 400f)))
        val under = listOf(app(0, 0), app(1, 0), DragCell(Rect(0f, 270f, 400f, 470f), true))
        assertEquals(0, dragTarget(under, 2, carried(under[2], 0f, -50f)))
    }

    @Test
    fun `one wide column goes past neighbors one middle at a time and stays there`() {
        val rows = List(4) { DragCell(Rect(0f, it * 50f, 400f, it * 50f + 50), wide = true) }
        assertNull(dragTarget(rows, 1, carried(rows[1], 0f, 20f)))
        assertEquals(2, dragTarget(rows, 1, carried(rows[1], 0f, 30f)))
        // Once there, the same finger does not send it back.
        assertNull(dragTarget(rows, 2, carried(rows[1], 0f, 30f)))
    }

    @Test
    fun `rows not measured yet are passed over`() {
        assertNull(dragTarget(listOf(null, null), 0, Rect.Zero))
        assertEquals(2, dragTarget(listOf(home[1], null, home[3]), 0, home[3].rect))
    }
}
