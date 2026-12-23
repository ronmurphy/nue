// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlideLayoutTest {
    private val screen = Rect(0f, 30f, 410f, 900f)
    private val corner = Offset(360f, 850f)

    private fun apart(plan: SlidePlan) = plan.centers.zipWithNext { a, b -> (a - b).getDistance() }.min()

    @Test
    fun `a fan while it fits, a grid for more`() {
        assertEquals(SlideShape.FAN, planSlide(SlideShape.AUTO, 6, corner, screen, 1f).shape)
        assertEquals(0, planSlide(SlideShape.AUTO, 6, corner, screen, 1f).inner)
        assertEquals(4, planSlide(SlideShape.FAN, 7, corner, screen, 1f).inner)
        assertEquals(SlideShape.GRID, planSlide(SlideShape.AUTO, 12, corner, screen, 1f).shape)
        assertEquals("no room for two rings", SlideShape.GRID, planSlide(SlideShape.FAN, 9, Offset(205f, 800f), Rect(0f, 0f, 380f, 900f), 1f).shape)
        assertEquals(SlideShape.DOCK, planSlide(SlideShape.DOCK, 8, corner, screen, 1f).shape)
        assertEquals(SlideShape.GRID, planSlide(SlideShape.DOCK, 14, corner, screen, 1f).shape)
        assertEquals(SlideShape.ROW, planSlide(SlideShape.ROW, 5, corner, screen, 1f).shape)
        assertEquals(SlideShape.COLUMN, planSlide(SlideShape.ROW, 9, corner, screen, 1f).shape)
    }

    @Test
    fun `every app is on the screen, whatever the shape and wherever the thumb`() {
        val spots = listOf(corner, Offset(50f, 850f), Offset(40f, 60f), Offset(215f, 700f), Offset(195f, 400f), Offset(390f, 100f))
        for (shape in SlideShape.entries - SlideShape.OFF) for (at in spots) for (n in 1..30) {
            val plan = planSlide(shape, n, at, screen, 1f)
            assertEquals(n, plan.centers.size)
            assertTrue("$shape $at $n", plan.centers.all { it.x in 0f..410f && it.y in 30f..900f })
        }
    }

    @Test
    fun `it opens into the screen from either side`() {
        assertFalse(planSlide(SlideShape.FAN, 4, corner, screen, 1f).toRight)
        assertTrue(planSlide(SlideShape.FAN, 4, Offset(50f, 850f), screen, 1f).toRight)
        assertTrue(planSlide(SlideShape.FAN, 4, corner, screen, 1f).centers.all { it.x < corner.x + 1f && it.y < corner.y + 1f })
        assertFalse(planSlide(SlideShape.COLUMN, 4, Offset(50f, 100f), screen, 1f).up)
    }

    @Test
    fun `apps in the corner's fan do not touch`() {
        for (n in 2..RING_MOST) assertTrue("$n", apart(planSlide(SlideShape.FAN, n, corner, screen, 1f)) >= 54f)
        for (n in RING_MOST + 1..FAN_MOST) {
            val all = planSlide(SlideShape.FAN, n, corner, screen, 1f).centers
            for (i in all.indices) for (j in 0 until i) assertTrue("$n: $i $j", (all[i] - all[j]).getDistance() >= 50f)
        }
    }

    @Test
    fun `left out with their names, they are further apart`() {
        for (n in 2..RING_MOST) assertTrue("$n", apart(planSlide(SlideShape.FAN, n, corner, screen, 1f, named = true)) >= 74f)
    }

    @Test
    fun `the thumb on an app picks that app`() {
        for (shape in SlideShape.entries - SlideShape.OFF) for (n in 1..12) {
            val plan = planSlide(shape, n, corner, screen, 1f)
            plan.centers.forEachIndexed { i, at -> assertEquals("$shape $n", i, plan.pick(at, 1f)) }
        }
    }

    @Test
    fun `going back to where it came down picks nothing`() {
        for (shape in SlideShape.entries - SlideShape.OFF) {
            assertEquals(-1, planSlide(shape, 5, corner, screen, 1f).pick(corner + Offset(-10f, -10f), 1f))
        }
        // Down and to the right of the corner there is no app.
        assertEquals(-1, planSlide(SlideShape.FAN, 5, corner, screen, 1f).pick(corner + Offset(40f, 40f), 1f))
    }

    @Test
    fun `everything lies on its panel, and the panel of a grid is on the screen`() {
        for (shape in listOf(SlideShape.FAN, SlideShape.GRID, SlideShape.DOCK, SlideShape.ROW)) for (n in 1..30) for (at in listOf(corner, Offset(60f, 700f), Offset(300f, 120f))) {
            val plan = planSlide(shape, n, at, screen, 1f)
            val panel = plan.panel ?: continue
            if (plan.round) plan.centers.forEach { assertTrue("$shape $n", (it - panel.center).getDistance() + 40f <= panel.width / 2f) }
            else plan.centers.forEach { assertTrue("$shape $n", panel.contains(it)) }
            if (plan.shape == SlideShape.GRID) assertTrue("$n", panel.left >= 0f && panel.right <= 410f && panel.top >= 30f && panel.bottom <= 900f)
        }
    }

    @Test
    fun `the corner's circle is around the thumb, a group's around its apps`() {
        assertEquals(corner, planSlide(SlideShape.FAN, 5, corner, screen, 1f, corner = true).panel!!.center)
        assertTrue(planSlide(SlideShape.FAN, 5, Offset(60f, 700f), screen, 1f).panel!!.center.x > 100f)
    }

    @Test
    fun `in two rings, how far decides which`() {
        val plan = planSlide(SlideShape.FAN, 11, corner, screen, 1f)
        val straightUp = Offset(0f, -1f)
        assertEquals(0, plan.pick(corner + straightUp * 60f, 1f))
        assertEquals(4, plan.pick(corner + straightUp * 300f, 1f))
    }

    @Test
    fun `the dock swells at the thumb, keeps its order and stays on the screen`() {
        for (n in 1..10) {
            val plan = planSlide(SlideShape.DOCK, n, corner, screen, 1f)
            for (x in listOf(0f, plan.centers.first().x, 200f, plan.centers.last().x, 410f)) {
                val all = plan.swell(x, 1f, plan.step - 8f, 6f, 404f)
                assertEquals(n, all.size)
                assertTrue("$n $x", all.zipWithNext().all { (a, b) -> a.x < b.x })
                assertTrue("$n $x", all.first().x - (plan.step - 8f) * all.first().scale / 2f >= 5.9f)
                assertTrue("$n $x", all.last().x + (plan.step - 8f) * all.last().scale / 2f <= 404.1f)
                val near = plan.pick(Offset(x, plan.centers.first().y), 1f)
                if (near >= 0) assertEquals("$n $x", all.maxOf { it.scale }, all[near].scale, 0.001f)
            }
            plan.swell(200f, 0f, 40f, 6f, 404f).forEachIndexed { i, it -> assertEquals(plan.centers[i].x, it.x, 0.01f) }
        }
    }

    @Test
    fun `a fan goes by direction, near or far`() {
        val plan = planSlide(SlideShape.FAN, 5, corner, screen, 1f)
        val way = plan.centers[2] - corner
        assertEquals(2, plan.pick(corner + way * 0.4f, 1f))
        assertEquals(2, plan.pick(corner + way * 1.8f, 1f))
    }

    @Test
    fun `an open group is where a press on it shows its apps`() {
        for (n in 1..24) for (at in listOf(corner, Offset(60f, 700f), Offset(300f, 120f))) {
            val held = planSlide(SlideShape.GRID, n, at, screen, 1f)
            val columns = gridColumns(n, screen.width, 1f)
            val rows = (n + columns - 1) / columns
            assertEquals("$n", held.panel!!.width, gridWidth(columns, screen.width, 1f), 0.01f)
            val open = gridSpot(at, held.panel!!.width, rows * CELL_HEIGHT + GRID_TITLE + GRID_PAD, screen, 1f)
            assertEquals("$n", held.panel!!.left, open.x, 0.01f)
            assertEquals("$n", held.panel!!.top, open.y, 0.01f)
        }
    }

    @Test
    fun `a group too large for the screen starts at its edge`() {
        val at = gridSpot(corner, 900f, 2000f, screen, 1f)
        assertTrue(at.x >= screen.left && at.x < 30f)
        assertTrue(at.y >= screen.top && at.y < screen.top + 30f)
    }
}
