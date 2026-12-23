// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.clock

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** nue's own clock on the home screen. */
enum class ClockStyle {
    OFF,
    /** The time over a line each for the date, the battery and what is coming up. */
    LINES,
    /** Hours over minutes, as large as fits, with bold details. For reading without glasses. */
    TALL,
}

/** What the clock says, apart from how it looks. Kept free of Android so it can be tested. */
object ClockText {
    fun time(now: LocalDateTime, is24: Boolean): String = now.say(if (is24) "HH:mm" else "h:mm")

    /** Two digits even before ten, so hours and minutes stand in line. */
    fun hours(now: LocalDateTime, is24: Boolean): String = now.say(if (is24) "HH" else "hh")

    fun minutes(now: LocalDateTime): String = now.say("mm")

    /** Read out by a screen reader, so with the half of the day where the clock leaves it out. */
    fun spoken(now: LocalDateTime, is24: Boolean, locale: Locale): String =
        now.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a", locale))

    private fun LocalDateTime.say(pattern: String) = format(DateTimeFormatter.ofPattern(pattern, Locale.ROOT))
}
