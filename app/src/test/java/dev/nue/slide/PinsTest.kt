// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import dev.nue.popup.Tucked
import dev.victorialauncher.data.EntryKeys
import org.junit.Assert.assertEquals
import org.junit.Test

class PinsTest {
    @Test fun `the corner app is pinned first`() = assertEquals(listOf("phone/.Main"), readPins(null, "phone/.Main"))

    @Test fun `search, the assistant and nothing are not apps to pin`() {
        for (corner in listOf(null, EntryKeys.SEARCH, EntryKeys.ASSISTANT)) assertEquals(emptyList<String>(), readPins(null, corner))
    }

    @Test fun `chosen apps are kept as they are, none included`() {
        assertEquals(listOf("a", "b"), readPins(Tucked.encode(mapOf(PINS to listOf("a", "b"))), "phone"))
        assertEquals(emptyList<String>(), readPins(Tucked.encode(mapOf(PINS to emptyList())), "phone"))
    }
}
