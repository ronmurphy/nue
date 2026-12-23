// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.clock

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.util.Locale

class ClockTextTest {
    private fun at(hour: Int, minute: Int) = LocalDateTime.of(2026, 12, 22, hour, minute)

    @Test
    fun `twelve hour time around noon and midnight`() {
        assertEquals("12:05", ClockText.time(at(0, 5), is24 = false))
        assertEquals("12:00", ClockText.time(at(12, 0), is24 = false))
        assertEquals("9:41", ClockText.time(at(21, 41), is24 = false))
        assertEquals("09", ClockText.hours(at(21, 41), is24 = false))
        assertEquals("41", ClockText.minutes(at(21, 41)))
    }

    @Test
    fun `twenty four hour time`() {
        assertEquals("00:05", ClockText.time(at(0, 5), is24 = true))
        assertEquals("21", ClockText.hours(at(21, 41), is24 = true))
    }

    @Test
    fun `read out with the half of the day`() {
        assertEquals("9:41 PM", ClockText.spoken(at(21, 41), is24 = false, Locale.US).replace('\u202f', ' '))
        assertEquals("21:41", ClockText.spoken(at(21, 41), is24 = true, Locale.US))
    }
}
