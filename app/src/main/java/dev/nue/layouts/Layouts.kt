// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.layouts

import dev.nue.cells.Cells
import dev.victorialauncher.data.foldersFromJson
import org.json.JSONArray
import org.json.JSONObject

/** One home screen that is kept. [values] are its settings by name, and null for the one in use, whose settings are the live ones. */
data class SavedLayout(val id: String, val name: String, val values: Map<String, Any>?)

/** Every home screen there is, one of them in use. */
data class Layouts(val active: String = FIRST, val all: List<SavedLayout> = listOf(SavedLayout(FIRST, "", null))) {

    /** [now] is kept as the one in use, and [id] takes its place. Null for the one in use, or one that is not there. */
    fun switched(id: String, now: Map<String, Any>): Pair<Layouts, Map<String, Any>>? {
        val target = all.firstOrNull { it.id == id }?.values ?: return null
        return Layouts(id, all.map { l ->
            when (l.id) { active -> l.copy(values = now); id -> l.copy(values = null); else -> l }
        }) to target
    }

    /** A new one, in use from now on, next to the one it was made from. */
    fun added(id: String, name: String, now: Map<String, Any>): Layouts {
        val kept = all.map { if (it.id == active) it.copy(values = now) else it }
        val at = kept.indexOfFirst { it.id == active } + 1
        return Layouts(id, kept.take(at) + SavedLayout(id, name, null) + kept.drop(at))
    }

    fun renamed(id: String, name: String) = copy(all = all.map { if (it.id == id) it.copy(name = name) else it })

    /** The one in use stays: there is always a home screen. */
    fun without(id: String) = if (id == active) this else copy(all = all.filterNot { it.id == id })

    /** The widgets the home screens that are not in use still have. */
    fun widgets(): Set<Int> = all.mapNotNull { it.values }.flatMap(::widgetsOf).toSet()

    fun encode(): String = JSONObject().put("active", active).put("all", JSONArray().apply {
        all.forEach { l ->
            put(JSONObject().put("id", l.id).put("name", l.name).apply { l.values?.let { put("values", encodeValues(it)) } })
        }
    }).toString()

    companion object {
        const val FIRST = "first"
        const val WIDGET_IDS = "widget_ids"
        const val FOLDERS = "folders_json"
        const val CELLS = "nue_cells"

        /** What a home screen is made of. Anything not named is shared by all of them, such as swipes and the app list. */
        private val NAMES = setOf(
            "favorites_order", FOLDERS, "context_rules_json", "home_icon_overrides_json", "favorites_source", "frequent_count", "favorites_ever_set",
            "icon_size_dp", "label_size_sp", "item_spacing_dp", "side_padding_dp", "font", "font_file", "text_color_custom", "text_color_mode",
            "text_shadow", "text_shadow_strength", "themed_icons", "icon_shape", "icon_pack_package", "icon_side", "alignment", "align_right",
            "show_favorite_labels", "show_favorite_icons", "dim_color", "dim_home_alpha", "hide_status_bar", "hide_nav_bar",
            "now_playing_enabled", "now_playing_height_dp", "now_playing_pad_top", "now_playing_pad_bottom",
            "widget_pad_top", "widget_pad_bottom", "favorites_pad_top", "favorites_pad_bottom",
            "widget_id", WIDGET_IDS, "widget_position", "home_layout", "lone_widget_heights", "lone_widget_sides", "widget_height_dp",
            "widgets_stacked", "widget_height_auto", "widget_side_padding_dp", "widget_offset_x_dp",
            "az_strip_visibility", "always_show_az", "az_clear_of_widgets", "az_band_top_fraction", "az_band_height_fraction",
            "corner_button_key",
        )
        private val SHARED = setOf("nue_tucked", "nue_layouts")

        /** What is on a home screen rather than how it looks: an empty one starts without these. */
        private val CONTENT = setOf(
            "favorites_order", FOLDERS, "context_rules_json", "home_icon_overrides_json", "widget_id", WIDGET_IDS, "widget_position", "home_layout",
            "lone_widget_heights", "lone_widget_sides", "corner_button_key",
            CELLS, "nue_lifts", "nue_hidden_widgets", "nue_backgrounds", "nue_pins", "nue_player_apps",
            "nue_recents", "nue_recent_pins",
        )

        /** nue's own settings are about the home screen, so a new one belongs to it without being added here. */
        fun isPart(name: String) = name in NAMES || name.startsWith("nue_") && name !in SHARED

        /** Only the clock and the star. Said outright, since a setting that is missing can mean "as it was before nue had this". */
        fun emptied(now: Map<String, Any>): Map<String, Any> = now.filterKeys { it !in CONTENT } +
            mapOf("favorites_order" to "", FOLDERS to "[]", WIDGET_IDS to "", "nue_pins" to "{}", "favorites_ever_set" to true, "favorites_source" to "MANUAL")

        fun widgetsOf(values: Map<String, Any>): Set<Int> =
            (values[WIDGET_IDS] as? String).orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }.toSet() +
                foldersFromJson(values[FOLDERS] as? String).flatMap { f -> f.widgets.map { it.id } }

        fun cellsOf(values: Map<String, Any>): Cells? = Cells.decode(values[CELLS] as? String)

        fun decode(text: String?): Layouts = runCatching {
            val root = JSONObject(text ?: return Layouts())
            val list = root.getJSONArray("all")
            val all = List(list.length()) { i ->
                val l = list.getJSONObject(i)
                SavedLayout(l.getString("id"), l.optString("name"), l.optJSONObject("values")?.let(::decodeValues))
            }
            val active = root.getString("active")
            // One in use that also has values, or another without any, could only lose something.
            Layouts(active, all.map { if (it.id == active) it.copy(values = null) else it }.filter { it.id == active || it.values != null })
                .takeIf { l -> l.all.any { it.id == active } }
        }.getOrNull() ?: Layouts()

        /** JSON cannot tell 1 from 1L from 1.0f and the store can, so the type goes with each value. */
        fun encodeValues(values: Map<String, Any>) = JSONObject().apply {
            values.forEach { (name, value) -> encodeValue(value)?.let { put(name, it) } }
        }

        fun encodeValue(value: Any): JSONObject? = JSONObject().run {
            when (value) {
                is Boolean -> put("type", "boolean").put("value", value)
                is Int -> put("type", "int").put("value", value)
                is Long -> put("type", "long").put("value", value)
                is Float -> put("type", "float").put("value", value.toDouble())
                is String -> put("type", "string").put("value", value)
                is Set<*> -> put("type", "stringSet").put("value", JSONArray().apply { value.forEach { put(it.toString()) } })
                else -> null
            }
        }

        /** A type nobody knows is left out; a value that does not fit its type throws. */
        fun decodeValues(from: JSONObject): Map<String, Any> = buildMap {
            from.keys().forEach { name ->
                val e = from.getJSONObject(name)
                val value: Any? = when (e.getString("type")) {
                    "boolean" -> e.getBoolean("value")
                    "int" -> e.getInt("value")
                    "long" -> e.getLong("value")
                    "float" -> e.getDouble("value").toFloat()
                    "string" -> e.getString("value")
                    "stringSet" -> e.getJSONArray("value").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                    else -> null
                }
                if (value != null) put(name, value)
            }
        }
    }
}
