// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastPlayedTest {
    @Test fun comesBackAsItWasSaved() {
        val last = LastPlayed("a.b", "Carl \"&\" Donut\nCh. 14", "", 280_000, null)
        assertEquals(last, LastPlayed.decode(last.encode(), null))
    }

    @Test fun aBrokenFileIsNothing() {
        assertNull(LastPlayed.decode("{\"app\":", null))
        assertNull(LastPlayed.decode("{}", null))
    }

    @Test fun packagesComeFromTheKeys() {
        assertEquals(setOf("a.b", "c.d"), packagesOf(listOf("a.b/.Main", "c.d/x.Y", "a.b/.Other")))
    }
}
