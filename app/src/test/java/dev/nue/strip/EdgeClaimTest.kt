// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.strip

import dev.victorialauncher.ui.applist.ScrubBand
import org.junit.Assert.assertEquals
import org.junit.Test

class EdgeClaimTest {
    @Test
    fun `the home app claims the edge beside every letter`() {
        assertEquals(970 to 2230, claimed(ScrubBand(1000f, 1200f), 2712, 30f, null))
    }

    @Test
    fun `any other app spends what it may on the middle letters`() {
        assertEquals(1361 to 1838, claimed(ScrubBand(1000f, 1200f), 2712, 30f, 477))
        assertEquals(970 to 1330, claimed(ScrubBand(1000f, 300f), 2712, 30f, 477))
    }

    @Test
    fun `the claim stays on the screen`() {
        assertEquals(0 to 2712, claimed(ScrubBand(10f, 2700f), 2712, 30f, null))
    }
}
