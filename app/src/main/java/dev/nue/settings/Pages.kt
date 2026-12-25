// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.settings

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Rect
import dev.nue.cells.Cells
import dev.nue.cells.sectionOf
import dev.nue.glass.HomeSection
import dev.victorialauncher.R

/** The settings' pages: first one for each thing that can be touched on the home screen, then the rest. */
enum class SettingsPage(@StringRes val label: Int, @StringRes val about: Int) {
    CLOCK(R.string.nue_clock, R.string.nue_page_clock_about),
    WIDGETS(R.string.nue_widgets, R.string.nue_page_widgets_about),
    APPS(R.string.nue_page_apps, R.string.nue_page_apps_about),
    LETTERS(R.string.nue_page_letters, R.string.nue_page_letters_about),
    PINS(R.string.nue_star, R.string.nue_page_pins_about),
    ICONS(R.string.nue_page_icons, R.string.nue_page_icons_about),
    TEXT(R.string.nue_page_text, R.string.nue_page_text_about),
    BACKGROUNDS(R.string.nue_backgrounds, R.string.nue_page_backgrounds_about),
    APP_LIST(R.string.settings_section_app_list, R.string.nue_page_list_about),
    TOUCH(R.string.nue_page_touch, R.string.nue_page_touch_about),
    NOTIFICATIONS(R.string.settings_section_notifications, R.string.nue_page_notifications_about),
    PHONE(R.string.nue_page_phone, R.string.nue_page_phone_about),
}

/** Something on the home screen, where it is in the window, and the page about it. */
data class HomePart(val page: SettingsPage, val box: Rect)

fun pageOf(section: HomeSection): SettingsPage = when (section) {
    HomeSection.CLOCK -> SettingsPage.CLOCK
    HomeSection.WIDGETS, HomeSection.NOW_PLAYING, HomeSection.RECENTS -> SettingsPage.WIDGETS
    HomeSection.APPS -> SettingsPage.APPS
}

/** What is in the cells: the apps of a cell together, everything else by itself, no larger than its cell. */
fun partsOf(cells: Cells, boxes: Map<String, Rect>, rectOf: (dev.nue.cells.Cell) -> Rect): List<HomePart> = cells.list.flatMap { cell ->
    val room = rectOf(cell)
    val (apps, blocks) = cell.items.mapNotNull { token -> boxes[token]?.let { token to it } }.partition { sectionOf(it.first) == HomeSection.APPS }
    val together = apps.map { it.second }.reduceOrNull { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }
    (blocks.map { (token, box) -> HomePart(pageOf(sectionOf(token)), box) } + listOfNotNull(together?.let { HomePart(SettingsPage.APPS, it) }))
        .map { it.copy(box = it.box.intersect(room)) }.filter { it.box.width > 0 && it.box.height > 0 }
}

/** Settings few people change. They wait folded at the end of their page; the search finds them like any other. */
val LESS_USED = setOf(
    R.string.settings_scrub_reach, R.string.settings_ripple_speed, R.string.settings_ripple_damping,
    R.string.settings_ripple_stiffness, R.string.settings_ripple_reset, R.string.settings_strip_follows,
    R.string.settings_release_to_launch, R.string.settings_hold_scroll, R.string.settings_hold_scroll_speed,
    R.string.settings_edge_band_only, R.string.settings_edge_inset_auto, R.string.settings_edge_inset,
    R.string.settings_edge_zone_width, R.string.settings_last_letter, R.string.settings_section_top,
    R.string.settings_sort_by_color, R.string.settings_mark_work_apps, R.string.settings_stay_private_unlock,
    R.string.settings_private_space_section, R.string.settings_external_switches, R.string.settings_status_bar_timeout,
    R.string.settings_haptics_ignore_system, R.string.settings_compact_tap,
)
