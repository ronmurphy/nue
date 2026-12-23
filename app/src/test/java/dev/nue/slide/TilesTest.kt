// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import dev.victorialauncher.data.Folder
import dev.victorialauncher.data.FolderWidget
import dev.victorialauncher.data.foldersFromJson
import dev.victorialauncher.data.foldersToJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TilesTest {
    private fun group(vararg widgets: FolderWidget) = Folder("1", "Widgets", emptyList(), widgets = widgets.toList())
    private val three = group(FolderWidget(5, 180), FolderWidget(6, 180), FolderWidget(7, 180))

    @Test
    fun `each widget has its own line until two halves follow each other`() {
        assertEquals(listOf(listOf(5), listOf(6), listOf(7)), three.tileRows)
        assertEquals(listOf(listOf(5), listOf(6), listOf(7)), three.withHalf(5, true).tileRows)
        assertEquals(listOf(listOf(5, 6), listOf(7)), three.withHalf(5, true).withHalf(6, true).tileRows)
        assertEquals(listOf(listOf(5), listOf(6), listOf(7)), three.withHalf(5, true).withHalf(7, true).tileRows)
        assertEquals(listOf(listOf(5, 6), listOf(7)), listOf(5, 6, 7).fold(three) { g, id -> g.withHalf(id, true) }.tileRows)
    }

    @Test
    fun `a new player is on top and one from before stays last`() {
        assertEquals(listOf(PLAYER, 5, 6, 7), three.withPlayer().tiles)
        assertEquals(listOf(5, 6, 7, PLAYER), three.copy(nowPlaying = true).tiles)
        assertEquals(listOf(listOf(PLAYER, 5), listOf(6), listOf(7)), three.withPlayer().withHalf(PLAYER, true).withHalf(5, true).tileRows)
    }

    @Test
    fun `widgets and the player trade places, not past the ends`() {
        val group = three.withPlayer()
        assertEquals(listOf(5, PLAYER, 6, 7), group.moved(PLAYER, 1).tiles)
        assertEquals(listOf(PLAYER, 5, 7, 6), group.moved(7, -1).tiles)
        assertEquals(group, group.moved(PLAYER, -1))
        assertEquals(group, group.moved(99, 1))
        assertEquals(listOf(6, 5, 7, PLAYER), three.copy(nowPlaying = true).moved(5, 1).tiles)
    }

    @Test
    fun `taking one away leaves the others where they were`() {
        val group = three.withPlayer().moved(PLAYER, 1).moved(PLAYER, 1)
        assertEquals(listOf(5, 6, PLAYER, 7), group.tiles)
        assertEquals(listOf(6, PLAYER, 7), group.withoutTile(5).tiles)
        assertEquals(listOf(5, 6, 7), group.withoutTile(PLAYER).tiles)
    }

    @Test
    fun `widths and places survive being stored`() {
        val group = three.withPlayer().moved(PLAYER, 1).withHalf(PLAYER, true).withHalf(6, true)
        assertEquals(listOf(group), foldersFromJson(foldersToJson(listOf(group))))
    }

    @Test
    fun `a group is only widgets while nothing else is in it`() {
        assertTrue(three.onlyWidgets)
        assertTrue(group().withPlayer().onlyWidgets)
        assertFalse(group().onlyWidgets)
        assertFalse(three.copy(apps = listOf("a/A")).onlyWidgets)
    }
}
