// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.intro

import androidx.compose.ui.geometry.Rect
import dev.nue.cells.Cells
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroTest {
    private val apps = List(8) { "com.app$it/A" }

    @Test
    fun `every start covers the screen and reads back as it was written`() = Start.entries.forEach { start ->
        val cells = start.cells(apps.take(start.apps))
        assertEquals(cells, Cells.decode(cells.encode()))
        assertEquals(apps.take(start.apps), cells.list.flatMap { it.items } - Cells.CLOCK)
        assertEquals(start.clock, cells.holding(Cells.CLOCK) != null)
    }

    @Test
    fun `a first widget goes in the room left for it`() {
        val with = Start.WIDGETS.cells(apps).with(listOf(Cells.CLOCK, "widget:4") + apps, null)
        assertEquals(listOf("widget:4"), with[2]!!.items)
    }

    @Test
    fun `an empty home screen has nothing to move`() {
        assertEquals(IntroStep.MOVE, Intro.after(IntroStep.MENU, Start.LIST))
        assertEquals(IntroStep.MOVE, Intro.after(IntroStep.MENU, null))
        assertEquals(IntroStep.DONE, Intro.after(IntroStep.MENU, Start.EMPTY))
        assertNull(Intro.after(IntroStep.DONE, Start.LIST))
        assertNull(Intro.after(null, Start.LIST))
    }

    @Test
    fun `the empty spot is away from everything, and there is none on a full screen`() {
        val clock = Rect(0f, 0f, 1000f, 500f)
        val spot = emptySpot(listOf(clock, Rect(0f, 1400f, 1000f, 2000f)), 1000f, 200f, 1500f, 100f)!!
        assertTrue(spot.y in 600f..1300f)
        assertNull(emptySpot(listOf(Rect(0f, 0f, 1000f, 2000f)), 1000f, 200f, 1500f, 100f))
        assertEquals(850f, emptySpot(emptyList(), 1000f, 200f, 1500f, 100f)!!.y, 60f)
    }
}
