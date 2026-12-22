// SPDX-License-Identifier: GPL-3.0-or-later
package dev.victorialauncher.ui.applist

import dev.victorialauncher.ui.theme.LIGHT_WALLPAPER
import dev.victorialauncher.ui.theme.wallpaperLuminance
import org.junit.Assert.assertEquals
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

    @Test
    fun `pale clouds under a mid-blue sky count as light`() {
        assertTrue(wallpaperLuminance(0.49f, 0.85f, 0.2f) > LIGHT_WALLPAPER)
    }

    @Test
    fun `a dark picture with one pale color stays dark`() {
        assertTrue(wallpaperLuminance(0.05f, 0.7f, 0.1f) < LIGHT_WALLPAPER)
        assertTrue(wallpaperLuminance(0.2f, null, null) < LIGHT_WALLPAPER)
    }
}
