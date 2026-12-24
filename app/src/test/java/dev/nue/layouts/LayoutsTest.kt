// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.layouts

import dev.victorialauncher.data.stripPrivateSpaceFromExport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutsTest {
    private val full = mapOf<String, Any>(
        "favorites_order" to "com.a/A\ncom.b/B|u11", "widget_ids" to "4,7", "icon_size_dp" to 44, "dim_home_alpha" to 0.3f,
        "nue_use_cells" to true, "nue_hidden_widgets" to setOf("7"),
        "folders_json" to """[{"id":"g","name":"Widgets","apps":[],"widgets":[{"id":9,"h":100}]}]""",
    )
    private val small = mapOf<String, Any>("favorites_order" to "", "icon_size_dp" to 30)

    @Test
    fun `a new layout keeps the old one as it was, and going back brings all of it`() {
        val two = Layouts().added("m", "Minimal", full)
        assertEquals("m", two.active)
        val (back, values) = two.switched(Layouts.FIRST, small)!!
        assertEquals(full, values)
        assertEquals(small, back.switched("m", full)!!.second)
    }

    @Test
    fun `it reads back as it was written, types too`() {
        val two = Layouts().added("m", "Minimal", full)
        assertEquals(two, Layouts.decode(two.encode()))
    }

    @Test
    fun `nothing saved, or nonsense, is one home screen`() {
        listOf(null, "", "{", """{"active":"x","all":[]}""").forEach { assertEquals(Layouts(), Layouts.decode(it)) }
    }

    @Test
    fun `the one in use cannot be switched to or removed`() {
        val two = Layouts().added("m", "Minimal", full)
        assertNull(two.switched("m", small))
        assertNull(two.switched("gone", small))
        assertEquals(two, two.without("m"))
        assertEquals(listOf("m"), two.without(Layouts.FIRST).all.map { it.id })
    }

    @Test
    fun `widgets on the home screen and in groups are kept for a layout that is not in use`() {
        assertEquals(setOf(4, 7, 9), Layouts().added("m", "Minimal", full).widgets())
        assertEquals(emptySet<Int>(), Layouts().widgets())
    }

    @Test
    fun `an empty one has the looks and nothing on it`() {
        val empty = Layouts.emptied(full)
        assertEquals(44, empty["icon_size_dp"])
        assertEquals("", empty["favorites_order"])
        assertEquals(emptySet<Int>(), Layouts.widgetsOf(empty))
    }

    @Test
    fun `swipes, pop-ups and the layouts themselves are shared`() {
        listOf("nue_layouts", "nue_tucked", "swipe_up_action", "edge_side", "hidden_apps", "name_overrides_json").forEach { assertFalse(it, Layouts.isPart(it)) }
        listOf("nue_cells", "nue_something_new", "widget_ids", "font").forEach { assertTrue(it, Layouts.isPart(it)) }
    }

    @Test
    fun `an export leaves private apps out of the layouts too`() {
        val text = Layouts().added("m", "Minimal", full).encode()
        val kept = Layouts.decode(stripPrivateSpaceFromExport("nue_layouts", text, true) as String)
        assertEquals("com.a/A", kept.all.first().values!!["favorites_order"])
        assertEquals(full - "favorites_order", kept.all.first().values!! - "favorites_order")
    }
}
