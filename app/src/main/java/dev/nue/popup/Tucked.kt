// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.popup

import org.json.JSONArray
import org.json.JSONObject

/** Which apps are kept inside which app's pop-up, by their keys. */
object Tucked {
    fun encode(tucked: Map<String, List<String>>): String =
        JSONObject().apply { tucked.filterValues { it.isNotEmpty() }.forEach { (app, inside) -> put(app, JSONArray(inside)) } }.toString()

    fun decode(text: String?): Map<String, List<String>> = runCatching {
        val all = JSONObject(text ?: return emptyMap())
        all.keys().asSequence().associateWith { app ->
            val inside = all.getJSONArray(app)
            List(inside.length()) { inside.getString(it) }.distinct()
        }.filterValues { it.isNotEmpty() }
    }.getOrDefault(emptyMap())
}
