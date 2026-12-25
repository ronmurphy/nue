// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.recents

import kotlin.math.max

/** How many recent apps go side by side and one under the other. */
data class RecentsRoom(val columns: Int, val rows: Int) { val count: Int get() = columns * rows }

/** More than this and it is an app list, not the last few. */
private const val MOST = 12
private const val MOST_COLUMNS = 6
/** With a name under it an app needs this much width, or as much as its icon. */
private const val NAMED_WIDTH = 62f

/** The most apps there is room for in [width] by [height] dp, a cell of the grid being [cellHeight] high. */
fun recentsRoom(width: Float, height: Float, iconDp: Int, cellHeight: Float, names: Boolean): RecentsRoom {
    val each = max(iconDp + 14f, if (names) NAMED_WIDTH else 0f)
    val columns = (width / each).toInt().coerceIn(1, MOST_COLUMNS)
    return RecentsRoom(columns, (height / cellHeight).toInt().coerceIn(1, max(1, MOST / columns)))
}

/**
 * Which app is in each of [count] places: the pinned ones in theirs, the [recent] ones around them in
 * turn. A place is null where there are not enough apps. [pins] has each pinned app's place; one that
 * is past the end, the grid having got smaller, is in the last that is free.
 */
fun <T> placeRecents(recent: List<T>, pins: Map<T, Int>, count: Int): List<T?> {
    val places = MutableList<T?>(count) { null }
    val (within, past) = pins.entries.sortedBy { it.value }.partition { it.value in 0 until count }
    val moved = ArrayList<T>()
    within.forEach { (app, at) -> if (places[at] == null) places[at] = app else moved += app }
    (past.map { it.key }.reversed() + moved).forEach { app ->
        val free = places.indexOfLast { it == null }
        if (free >= 0) places[free] = app
    }
    val others = recent.filter { it !in pins }.iterator()
    for (i in places.indices) if (places[i] == null && others.hasNext()) places[i] = others.next()
    return places.dropLastWhile { it == null }
}

/** The pinned apps' places as they are saved, a line each. */
fun encodePlaces(pins: Map<String, Int>): String = pins.entries.joinToString("\n") { "${it.value} ${it.key}" }

fun decodePlaces(text: String?): Map<String, Int> = text.orEmpty().lines().mapNotNull { line ->
    val at = line.substringBefore(' ').toIntOrNull() ?: return@mapNotNull null
    line.substringAfter(' ', "").takeIf { it.isNotEmpty() }?.let { it to at }
}.toMap()
