// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.glass

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassTest {
    @Test
    fun `backgrounds survive being stored`() {
        val all = mapOf(
            HomeSection.CLOCK to SectionBackground(PanelStyle.LIQUID, 20, 5, 48),
            HomeSection.APPS to SectionBackground(PanelStyle.SOLID, 70, 0, 0, 0xFF102030.toInt()),
        )
        assertEquals(all, SectionBackground.decode(SectionBackground.encode(all)))
    }

    @Test
    fun `none is not stored and nonsense is skipped`() {
        assertEquals("", SectionBackground.encode(mapOf(HomeSection.APPS to SectionBackground())))
        assertEquals(emptyMap<HomeSection, SectionBackground>(), SectionBackground.decode(null))
        val read = SectionBackground.decode("APPS:AERO:900:60:24:auto;CLOCK:FROST:1:1:1:auto;WIDGETS:SOFT:x:1:1:auto;junk")
        assertEquals(mapOf(HomeSection.APPS to SectionBackground(PanelStyle.AERO, 100, 60, 24)), read)
    }

    @Test
    fun `another style starts at its own strength and keeps the color`() {
        val was = SectionBackground(PanelStyle.SOLID, 90, 0, 10, 7)
        assertEquals(SectionBackground(PanelStyle.AERO, PanelStyle.AERO.opacity, PanelStyle.AERO.blur, 10, 7), was.restyled(PanelStyle.AERO))
    }

    @Test
    fun `text changes only where it could not be read`() {
        val navy = Color(0xFF0B4A66)
        fun on(color: Int?, opacity: Int = 60) = textOn(SectionBackground(PanelStyle.SOLID, opacity, color = color), navy)
        assertEquals(navy, on(null))
        assertEquals(navy, on(0xFFFFFFFF.toInt()))
        assertEquals(Color.White, on(0xFF000000.toInt()))
        assertEquals(navy, on(0xFF000000.toInt(), opacity = 10))
        assertEquals(navy, textOn(null, navy))
    }

    @Test
    fun `blur keeps a flat color flat and spreads an edge evenly`() {
        val grey = 0xFF646464.toInt()
        val flat = IntArray(30 * 20) { grey }
        boxBlur(flat, 30, 20, 4)
        assertTrue(flat.all { it == grey })

        val edge = IntArray(40 * 3) { if (it % 40 < 20) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        boxBlur(edge, 40, 3, 3)
        val row = (0 until 40).map { edge[40 + it] and 255 }
        assertEquals(row.sorted(), row)
        assertEquals(0, row.first())
        assertEquals(255, row.last())
        assertTrue(row[19] in 90..127 && row[20] in 127..165)
    }

    @Test
    fun `blur wider than the picture does not fail`() {
        boxBlur(IntArray(6) { 0xFF112233.toInt() }, 3, 2, 60)
    }

    @Test
    fun `the picture fills the screen from its middle`() {
        assertEquals(Triple(4f, 0f, 0f), coverScale(100f, 200f, Size(400f, 800f)))
        assertEquals(Triple(8f, 0f, -600f), coverScale(100f, 200f, Size(800f, 400f)))
    }

    @Test
    fun `the shown part of a wide wallpaper is where Android puts it`() {
        // Cut to the screen: all of it, whatever the version or direction.
        assertEquals(0, shownFrom(1220, 1220, 2712, sideways = true, rtl = false))
        // Before Android 15: the start, or the end where text runs from the right.
        assertEquals(0, shownFrom(2000, 1220, 2712, sideways = false, rtl = false))
        assertEquals(780, shownFrom(2000, 1220, 2712, sideways = false, rtl = true))
        // Android 16 cut 599..3418 by 2400 out of a 3600 picture, of which 1259 on was upright.
        assertEquals(660, shownFrom(2819, 1080, 2400, sideways = true, rtl = false))
        assertEquals(2819 - 1080 - 660, shownFrom(2819, 1080, 2400, sideways = true, rtl = true))
    }

    @Test fun `one look alone is kept too, none included`() {
        for (one in listOf(SectionBackground(), SectionBackground(PanelStyle.AERO, 40, 30, 12, 0xFF112233.toInt()))) {
            assertEquals(one, SectionBackground.decodeOne(SectionBackground.encodeOne(one)))
        }
        assertEquals(null, SectionBackground.decodeOne(null))
        assertEquals(null, SectionBackground.decodeOne("FROST:1:1:1:auto"))
    }
}
