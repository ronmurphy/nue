// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.setup

import dev.victorialauncher.data.Folder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddSetupTest {
    private val installed = listOf("Firefox", "Messages", "Claude", "Amazon", "Meet").map {
        Installed("pkg.${it.lowercase()}/.Main", "pkg.${it.lowercase()}", it)
    }
    private fun key(name: String) = "pkg.$name/.Main"
    private var ids = 0
    private fun Setup.add(list: AddSetup) = adding(list, installed) { "new${ids++}" }

    private val here = Setup(
        folders = listOf(Folder("on", "Online", listOf(key("firefox"), key("claude")))),
        favorites = listOf("folder:on", key("claude")),
        hidden = setOf("other/.Main"),
    )
    private val list = AddSetup(
        groups = listOf(
            AddSetup.Group("online", listOf("pkg.messages", "Firefox")),
            AddSetup.Group("Shopping", listOf("amazon", "Nowhere")),
        ),
        home = listOf("Firefox", "Claude"),
        hidden = listOf("Meet"),
    )

    @Test
    fun `adds without losing or moving what was there`() {
        val added = here.add(list)
        assertEquals(listOf(key("firefox"), key("claude"), key("messages")), added.setup.folders[0].apps)
        assertEquals("Online", added.setup.folders[0].name)
        assertEquals(listOf(key("amazon")), added.setup.folders[1].apps)
        assertEquals(listOf("folder:on", "folder:new0", key("claude"), key("firefox")), added.setup.favorites)
        assertEquals(setOf("other/.Main", key("meet")), added.setup.hidden)
        assertEquals(listOf("Nowhere"), added.missing)
        assertEquals(1, added.groups)
        assertEquals(4, added.apps)
    }

    @Test
    fun `adding the same list twice changes nothing the second time`() {
        val once = here.add(list).setup
        val twice = once.add(list)
        assertEquals(once, twice.setup)
        assertEquals(0, twice.groups + twice.apps)
    }

    @Test
    fun `a group with nothing installed is not made`() {
        val added = here.add(AddSetup(listOf(AddSetup.Group("Empty", listOf("Nowhere"))), emptyList(), emptyList()))
        assertEquals(here, added.setup)
    }

    @Test
    fun `reads a list and leaves a settings backup alone`() {
        assertEquals(
            AddSetup(listOf(AddSetup.Group("A", listOf("x"))), listOf("y"), emptyList()),
            AddSetup.parse("""{"nueAdd":1,"groups":[{"name":" A ","apps":["x",""]}],"home":["y"]}"""),
        )
        assertNull(AddSetup.parse("""{"format":1,"values":{}}"""))
        assertNull(AddSetup.parse("not json"))
    }
}
