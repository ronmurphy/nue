// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.cells

import dev.nue.clock.ClockStyle
import dev.victorialauncher.data.NueSettings
import dev.victorialauncher.ui.home.NueHome

/** nue's own blocks. There is one of each, and each has a switch in settings that these turn too. */
val OWN_BLOCKS = listOf(Cells.CLOCK, Cells.RECENTS, Cells.NOW_PLAYING)

fun NueSettings.showing(token: String, on: Boolean): NueSettings = when (token) {
    Cells.CLOCK -> if (on) copy(showWidgets = true, clock = if (clock == ClockStyle.OFF) lastClock else clock)
    else copy(clock = ClockStyle.OFF, lastClock = if (clock == ClockStyle.OFF) lastClock else clock)
    Cells.RECENTS -> if (on) copy(showWidgets = true, recents = true) else copy(recents = false)
    else -> this
}

/** Leaves its cell too, so that the cell is free for something else. */
fun NueHome.takeOff(token: String, from: Cells) {
    cells.remember(from, token)
    if (token == Cells.NOW_PLAYING) { playerLeaving = true; onPlayer(false) }
    change(true) { it.showing(token, false).copy(cells = from.without(token)) }
}

/** Shows it again: in [cells] as they are given, or where there is room if it is in none of them. */
fun NueHome.putOn(token: String, cells: Cells) {
    if (token == Cells.NOW_PLAYING) { playerLeaving = false; onPlayer(true) }
    change(true) { it.showing(token, true).copy(cells = cells) }
}
