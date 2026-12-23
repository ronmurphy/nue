// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.arrange

import androidx.compose.ui.geometry.Rect

/** One thing on the home screen while it is being arranged: where it is, and if it is as wide as the screen. */
class DragCell(val rect: Rect, val wide: Boolean)

/**
 * Where in the list what is held should go, having been carried to [held], or null to stay put.
 *
 * Between cells of the grid it is the one the middle of the held cell is over. Anything as wide
 * as the screen is passed only once its middle is, or two of different heights would trade
 * places back and forth under a still finger. And it never comes between two apps side by side.
 */
fun dragTarget(cells: List<DragCell?>, from: Int, held: Rect): Int? {
    val own = cells.getOrNull(from) ?: return null
    fun sideBySide(a: Int, b: Int): Boolean {
        val x = cells.getOrNull(a)?.takeIf { !it.wide }?.rect ?: return false
        val y = cells.getOrNull(b)?.takeIf { !it.wide }?.rect ?: return false
        return x.top < y.center.y && y.top < x.center.y
    }
    if (!own.wide) {
        cells.forEachIndexed { i, cell -> if (i != from && cell != null && !cell.wide && cell.rect.contains(held.center)) return i }
    }
    var to = from
    for (i in from + 1..cells.lastIndex) {
        val cell = cells[i] ?: continue
        if (!own.wide && !cell.wide) continue
        if (held.bottom > cell.rect.center.y && !sideBySide(i, i + 1)) to = i
    }
    if (to != from) return to
    for (i in from - 1 downTo 0) {
        val cell = cells[i] ?: continue
        if (!own.wide && !cell.wide) continue
        if (held.top < cell.rect.center.y && !sideBySide(i - 1, i)) to = i
    }
    return to.takeIf { it != from }
}
