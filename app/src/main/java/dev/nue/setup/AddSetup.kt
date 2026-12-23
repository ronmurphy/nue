// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.setup

import dev.victorialauncher.data.Folder
import dev.victorialauncher.data.folderIdFromToken
import dev.victorialauncher.data.folderToken
import org.json.JSONArray
import org.json.JSONObject

/**
 * A list of groups, favorites and hidden apps to add to a set-up, such as one written down from
 * another launcher. Unlike a settings backup, which replaces everything, adding one never
 * removes, renames or reorders what is already there.
 *
 * ```
 * { "nueAdd": 1,
 *   "groups": [ { "name": "Online", "apps": ["org.mozilla.firefox", "Messages"] } ],
 *   "home": ["Firefox"],
 *   "hidden": ["Meet"] }
 * ```
 *
 * An app is given by its package or by the name it shows here.
 */
data class AddSetup(
    val groups: List<Group>,
    val home: List<String>,
    val hidden: List<String>,
) {
    data class Group(val name: String, val apps: List<String>)

    companion object {
        const val VERSION = 1

        /** Null when [text] is something else, a settings backup for one. */
        fun parse(text: String): AddSetup? = runCatching {
            val root = JSONObject(text)
            if (root.optInt("nueAdd") != VERSION) return null
            val groups = root.optJSONArray("groups") ?: JSONArray()
            AddSetup(
                groups = (0 until groups.length()).mapNotNull { i ->
                    val group = groups.getJSONObject(i)
                    val name = group.optString("name").trim().ifEmpty { return@mapNotNull null }
                    Group(name, group.optJSONArray("apps").strings())
                },
                home = root.optJSONArray("home").strings(),
                hidden = root.optJSONArray("hidden").strings(),
            )
        }.getOrNull()

        private fun JSONArray?.strings(): List<String> =
            if (this == null) emptyList()
            else (0 until length()).map { optString(it).trim() }.filter { it.isNotEmpty() }
    }
}

/** An installed app, as far as finding one from a list needs. */
data class Installed(val key: String, val packageName: String, val label: String)

/** The parts of a set-up that adding a list touches. */
data class Setup(val folders: List<Folder>, val favorites: List<String>, val hidden: Set<String>)

/** What adding came to. [missing] is what the list names and this phone does not have. */
data class Added(val setup: Setup, val groups: Int, val apps: Int, val missing: List<String>)

/** [newId] is asked once for each group that is not here yet. */
fun Setup.adding(list: AddSetup, installed: List<Installed>, newId: () -> String): Added {
    val missing = linkedSetOf<String>()
    fun find(wanted: List<String>): List<String> = wanted.mapNotNull { name ->
        val app = installed.firstOrNull { it.packageName == name }
            ?: installed.firstOrNull { it.label.equals(name, ignoreCase = true) }
        if (app == null) missing += name
        app?.key
    }.distinct()

    var apps = 0
    val nextFolders = folders.toMutableList()
    val newTokens = mutableListOf<String>()
    list.groups.forEach { group ->
        val found = find(group.apps)
        val at = nextFolders.indexOfFirst { it.name.trim().equals(group.name, ignoreCase = true) }
        if (at >= 0) {
            val extra = found - nextFolders[at].apps.toSet()
            apps += extra.size
            nextFolders[at] = nextFolders[at].let { it.copy(apps = it.apps + extra) }
        } else if (found.isNotEmpty()) {
            val folder = Folder(id = newId(), name = group.name, apps = found)
            apps += found.size
            nextFolders += folder
            newTokens += folderToken(folder.id)
        }
    }

    // New groups go after the last group on the home screen, or above the apps when it has none.
    val afterGroups = favorites.indexOfLast { folderIdFromToken(it) != null } + 1
    val newHome = find(list.home) - favorites.toSet()
    apps += newHome.size
    val nextFavorites = favorites.take(afterGroups) + newTokens + favorites.drop(afterGroups) + newHome

    val newHidden = find(list.hidden) - hidden
    apps += newHidden.size
    return Added(Setup(nextFolders, nextFavorites, hidden + newHidden), newTokens.size, apps, missing.toList())
}
