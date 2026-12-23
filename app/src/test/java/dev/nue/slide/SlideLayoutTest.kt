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
    fun `a fan for a few, a column for many`() {
        assertEquals(SlideShape.FAN, planSlide(SlideShape.AUTO, 6, corner, screen, 1f).shape)
        assertEquals(SlideShape.COLUMN, planSlide(SlideShape.AUTO, 7, corner, screen, 1f).shape)
        assertEquals(SlideShape.COLUMN, planSlide(SlideShape.FAN, 9, corner, screen, 1f).shape)
        assertEquals(SlideShape.ROW, planSlide(SlideShape.ROW, 5, corner, screen, 1f).shape)
        assertEquals(SlideShape.COLUMN, planSlide(SlideShape.ROW, 9, corner, screen, 1f).shape)
    }

    @Test
    fun `every app is on the screen, whatever the shape and wherever the thumb`() {
        val spots = listOf(corner, Offset(50f, 850f), Offset(40f, 60f), Offset(215f, 700f), Offset(195f, 400f), Offset(390f, 100f))
        for (shape in listOf(SlideShape.AUTO, SlideShape.FAN, SlideShape.COLUMN, SlideShape.ROW)) for (at in spots) for (n in 1..30) {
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
        for (n in 2..FAN_MOST) assertTrue("$n", apart(planSlide(SlideShape.FAN, n, corner, screen, 1f)) >= 54f)
    }

    @Test
    fun `left out with their names, they are further apart`() {
        for (n in 2..FAN_MOST) assertTrue("$n", apart(planSlide(SlideShape.FAN, n, corner, screen, 1f, named = true)) >= 74f)
    }

    @Test
    fun `the thumb on an app picks that app`() {
        for (shape in listOf(SlideShape.FAN, SlideShape.COLUMN, SlideShape.ROW)) for (n in 1..12) {
            val plan = planSlide(shape, n, corner, screen, 1f)
            plan.centers.forEachIndexed { i, at -> assertEquals("$shape $n", i, plan.pick(at, 1f)) }
        }
    }

    @Test
    fun `going back to where it came down picks nothing`() {
        for (shape in listOf(SlideShape.FAN, SlideShape.COLUMN, SlideShape.ROW)) {
            assertEquals(-1, planSlide(shape, 5, corner, screen, 1f).pick(corner + Offset(-10f, -10f), 1f))
        }
        // Down and to the right of the corner there is no app.
        assertEquals(-1, planSlide(SlideShape.FAN, 5, corner, screen, 1f).pick(corner + Offset(40f, 40f), 1f))
    }

    @Test
    fun `a fan goes by direction, near or far`() {
        val plan = planSlide(SlideShape.FAN, 5, corner, screen, 1f)
        val way = plan.centers[2] - corner
        assertEquals(2, plan.pick(corner + way * 0.4f, 1f))
        assertEquals(2, plan.pick(corner + way * 1.8f, 1f))
    }
}
