// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentsTest {
    private val screen = Rect(0f, 30f, 410f, 900f)
    private val corner = Offset(360f, 850f)
    private val recent = listOf("a", "b", "c", "d", "e", "f", "g")

    @Test
    fun `what the star holds`() {
        assertEquals(Starred(listOf("x", "b"), 0), starred(StarApps.PINNED, recent, listOf("x", "b")))
        assertEquals(Starred(recent.take(6), 6), starred(StarApps.RECENT, recent, listOf("x", "b")))
        assertEquals("an app that is both shows once", Starred(listOf("a", "b", "c", "d", "x"), 4), starred(StarApps.BOTH, recent, listOf("x", "b")))
        assertEquals("without recent apps, the pinned ones", Starred(listOf("x"), 0), starred(StarApps.BOTH, emptyList(), listOf("x")))
    }

    @Test
    fun `the last app is in the middle`() {
        for (n in 1..6) {
            val ring = middleFirst(recent.take(n))
            assertEquals(recent.take(n).toSet(), ring.toSet())
            assertTrue("$n", ring.indexOf("a") in (n - 1) / 2..n / 2)
        }
    }

    @Test
    fun `recent apps have the near ring to themselves, and none touch`() {
        for (named in listOf(false, true)) for (near in 1..4) for (far in 1..7) {
            val plan = planSlide(SlideShape.AUTO, near + far, corner, screen, 1f, named, corner = true, split = near)
            assertEquals(SlideShape.FAN, plan.shape)
            assertEquals(near, plan.inner)
            val all = plan.centers
            for (i in all.indices) for (j in 0 until i) assertTrue("$near $far: $i $j", (all[i] - all[j]).getDistance() >= 50f)
            for (i in all.indices) assertEquals("$near $far: $i", i, plan.pick(all[i], 1f))
        }
        assertEquals("too many pinned", SlideShape.GRID, planSlide(SlideShape.AUTO, 12, corner, screen, 1f, corner = true, split = 4).shape)
        assertEquals(SlideShape.GRID, planSlide(SlideShape.AUTO, 10, corner, screen, 1f, corner = true, split = 2).shape)
    }
}
