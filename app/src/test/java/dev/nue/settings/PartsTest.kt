// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.settings

import androidx.compose.ui.geometry.Rect
import dev.nue.cells.Cell
import dev.nue.cells.Cells
import org.junit.Assert.assertEquals
import org.junit.Test

class PartsTest {
    @Test fun appsOfACellAreOnePartAndNothingLeavesItsCell() {
        val cells = Cells(listOf(Cell(1, 0, 0, Cells.FULL, Cells.FULL, listOf(Cells.CLOCK, "a", "b", "gone"))))
        val boxes = mapOf(Cells.CLOCK to Rect(0f, 0f, 50f, 20f), "a" to Rect(0f, 30f, 40f, 50f), "b" to Rect(50f, 90f, 90f, 130f))
        val parts = partsOf(cells, boxes) { Rect(0f, 0f, 100f, 100f) }
        assertEquals(listOf(SettingsPage.CLOCK, SettingsPage.APPS), parts.map { it.page })
        assertEquals(Rect(0f, 30f, 90f, 100f), parts[1].box)
    }
}
