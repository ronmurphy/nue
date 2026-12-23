// SPDX-License-Identifier: GPL-3.0-or-later
package dev.victorialauncher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLayoutTest {

    private fun rows(favorites: List<String>, layout: List<Pair<String, Int>>, shown: Set<String>) =
        HomeLayout.interleave(favorites, layout) { token -> token.takeIf { it in shown } }

    @Test
    fun `nothing stored looks as it always did`() {
        val withWidget = HomeLayout.parse(null, widgetPosition = 1, hasWidget = true)
        assertEquals(
            listOf("a", "widgets", "nowplaying", "b"),
            rows(listOf("a", "b"), withWidget, setOf("widgets", "nowplaying")),
        )
        val noWidget = HomeLayout.parse(null, widgetPosition = 1, hasWidget = false)
        assertEquals(listOf("nowplaying", "a", "b"), rows(listOf("a", "b"), noWidget, setOf("nowplaying")))
    }

    @Test
    fun `a stored layout round trips and gains what it lacks`() {
        val layout = listOf("widget:7" to 2, "nowplaying" to 0)
        val parsed = HomeLayout.parse(HomeLayout.encode(layout), widgetPosition = 0, hasWidget = true)
        assertEquals(layout + ("widgets" to 0), parsed)
    }

    @Test
    fun `positions past the end go last`() {
        assertEquals(
            listOf("a", "nowplaying"),
            rows(listOf("a"), listOf("nowplaying" to 9), setOf("nowplaying")),
        )
    }

    @Test
    fun `reading back a reorder counts the favorites before each`() {
        val order = listOf("widgets", "a", "b", "nowplaying", "widget:7")
        val layout = HomeLayout.fromOrder(
            order,
            tokenOf = { it.takeIf { t -> t == "widgets" || t == "nowplaying" || t.startsWith("widget:") } },
            previous = listOf("widgets" to 0, "nowplaying" to 0, "widget:9" to 1),
        )
        assertEquals(listOf("widgets" to 0, "nowplaying" to 2, "widget:7" to 2, "widget:9" to 1), layout)
    }

    @Test
    fun `detach puts a widget just after the slot, and attach takes it back`() {
        val layout = listOf("widgets" to 1, "nowplaying" to 1)
        val detached = HomeLayout.detach(layout, 7)
        assertEquals(listOf("widgets" to 1, "widget:7" to 1, "nowplaying" to 1), detached)
        assertEquals(listOf(7), HomeLayout.loneIds(detached))
        assertEquals(layout, HomeLayout.attach(detached, 7))
    }

    @Test
    fun widgetMovedToTheBottomStaysUnderAppsAddedLater() {
        val layout = HomeLayout.toBottom(HomeLayout.default(0, true), 7)
        for (apps in listOf(listOf("a"), listOf("a", "b", "c"))) {
            val rows = HomeLayout.interleave(apps, layout) { it }
            assertEquals(HomeLayout.lone(7), rows.last())
            assertEquals(HomeLayout.WIDGETS, rows.first())
        }
    }

    @Test
    fun rowsDroppedAfterTheLastAppArePinnedThere() {
        val pinned = HomeLayout.pinBottom(listOf("widgets" to 0, "widget:7" to 2), favorites = 2)
        assertEquals(listOf("widgets" to 0, "widget:7" to HomeLayout.BOTTOM), pinned)
        assertEquals(listOf("widgets" to 0), HomeLayout.pinBottom(listOf("widgets" to 0), favorites = 0))
    }

    @Test
    fun aGroupPlacedApartKeepsItsPlaceWhileTheAppsChange() {
        val layout = HomeLayout.parse("clock\t0\ngroup:g1\t0\nwidgets\t1", 0, true)
        assertEquals(listOf("g1"), HomeLayout.groupIds(layout))
        val rows = HomeLayout.interleave(listOf("a", "b"), layout) { token -> token.takeIf { it != "nowplaying" } }
        assertEquals(listOf("clock", "group:g1", "a", "widgets", "b"), rows)
        val back = HomeLayout.fromOrder(rows, { row -> row.takeIf { it.length > 1 } }, layout)
        assertEquals(layout, back)
    }
}
