// SPDX-License-Identifier: GPL-3.0-or-later
package dev.victorialauncher.ui.applist

import dev.victorialauncher.ui.theme.LIGHT_WALLPAPER
import dev.victorialauncher.ui.theme.coverageLuminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LettersReadableTest {
    @Test
    fun `the strip ends above a corner button that is under the letters`() {
        assertEquals(1780f, ScrubberGeometry.floorAboveCorner(2000f, 1800f, true, 20f), 0f)
    }

    @Test
    fun `a corner button on the other side, or none, changes nothing`() {
        assertEquals(2000f, ScrubberGeometry.floorAboveCorner(2000f, 1800f, false, 20f), 0f)
        assertEquals(2000f, ScrubberGeometry.floorAboveCorner(2000f, null, true, 20f), 0f)
    }

    // Stands in for real colors: the "color" is its own luminance in percent.
    private fun light(vararg ints: Int) = coverageLuminance(ints) { it / 100f }

    @Test
    fun `a mostly pale picture is light, whatever color it is named after`() {
        assertTrue(light(1, 5, 2, 5, 10, 85, 90, 0)!! > LIGHT_WALLPAPER)
    }

    @Test
    fun `a mostly dark picture with a little pale stays dark`() {
        assertTrue(light(1, 85, 2, 5, 90, 85, 10, 0)!! < LIGHT_WALLPAPER)
    }

    @Test
    fun `a parcel of another shape is not guessed at`() {
        assertNull(light())
        assertNull(light(1, 5, 2, 5, 10, 85, 90))
        assertNull(light(1, 5, 0, 0))
        assertNull(light(900, 5))
    }
}
