// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import dev.victorialauncher.data.Folder

/** The music player's place among a group's widgets, whose own numbers start at one. */
const val PLAYER = 0

/** Whether a group is only widgets, with no app or group inside to show for it. */
val Folder.onlyWidgets: Boolean get() = apps.isEmpty() && (widgets.isNotEmpty() || nowPlaying)

/** What is over a group's apps, in order: its widgets by number, and [PLAYER]. */
val Folder.tiles: List<Int>
    get() = widgets.map { it.id }.toMutableList().apply {
        // Unplaced, as in a group from before it could be, it comes last.
        if (nowPlaying) add(if (playerAt in 0..size) playerAt else size, PLAYER)
    }

fun Folder.isHalf(tile: Int): Boolean = if (tile == PLAYER) playerHalf else widgets.any { it.id == tile && it.half }

/** Two halves that follow each other share a line; everything else has its own. */
val Folder.tileRows: List<List<Int>>
    get() = tiles.fold(emptyList()) { rows, tile ->
        val last = rows.lastOrNull()
        if (last?.size == 1 && isHalf(tile) && isHalf(last[0])) rows.dropLast(1) + listOf(last + tile) else rows + listOf(listOf(tile))
    }

fun Folder.withHalf(tile: Int, half: Boolean): Folder =
    if (tile == PLAYER) copy(playerHalf = half) else copy(widgets = widgets.map { if (it.id == tile) it.copy(half = half) else it })

private fun Folder.inOrder(order: List<Int>): Folder = copy(
    widgets = order.mapNotNull { id -> widgets.firstOrNull { it.id == id } },
    playerAt = order.indexOf(PLAYER),
)

/** [tile] trades places with the one [by] places on, if there is one. */
fun Folder.moved(tile: Int, by: Int): Folder {
    val order = tiles.toMutableList()
    val from = order.indexOf(tile)
    if (from < 0 || from + by !in order.indices) return this
    order[from] = order[from + by].also { order[from + by] = tile }
    return inOrder(order)
}

fun Folder.withoutTile(tile: Int): Folder = inOrder(tiles - tile).let { if (tile == PLAYER) it.copy(nowPlaying = false) else it }

/** The player goes on top, where it is a line and not a gap between widgets. */
fun Folder.withPlayer(): Folder = copy(nowPlaying = true, playerAt = 0)
