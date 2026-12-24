// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.player

import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BooksTest {
    private val seek = PlaybackState.ACTION_SEEK_TO
    private val own = PlaybackState.ACTION_REWIND or PlaybackState.ACTION_FAST_FORWARD
    private fun progress(actions: Long, duration: Long = 600_000, extras: List<Pair<String, String>> = emptyList()) =
        Progress(100_000, 1_000, 1f, duration, actions, extras)

    @Test fun positionMovesWithTheSpeedAndStopsAtTheEnd() {
        assertEquals(103_000, progress(seek).copy(speed = 1.5f).at(3_000))
        assertEquals(100_000, progress(seek).copy(speed = 0f).at(90_000))
        assertEquals(600_000, progress(seek).at(9_000_000))
    }

    @Test fun seekingIsExactAndComesFirst() {
        assertEquals(Skip.To(130_000), skipIn(progress(seek or own), 100_000, true))
        assertEquals(Skip.To(70_000), skipIn(progress(seek or own), 100_000, false))
    }

    @Test fun pastAnEndTheAppsOwnButtonIsUsedAndWithoutOneTheEndItself() {
        assertEquals(Skip.Own, skipIn(progress(seek or own), 10_000, false))
        assertEquals(Skip.To(0), skipIn(progress(seek), 10_000, false))
        assertEquals(Skip.To(600_000), skipIn(progress(seek), 590_000, true))
        assertEquals(Skip.To(620_000), skipIn(progress(seek, duration = 0), 590_000, true))
    }

    @Test fun extraButtonsAreFoundByTheirNames() {
        val extras = listOf("speed" to "Speed", "JUMP_A" to "Rewind 30 seconds", "JUMP_B" to "Forward 30 seconds")
        assertEquals(Skip.Extra("JUMP_A"), skipIn(progress(0, extras = extras), 100_000, false))
        assertEquals(Skip.Extra("JUMP_B"), skipIn(progress(0, extras = extras), 100_000, true))
    }

    @Test fun onlyChaptersMeansNoSkips() {
        assertFalse(canSkip(progress(PlaybackState.ACTION_SKIP_TO_NEXT)))
        assertFalse(canSkip(progress(PlaybackState.ACTION_REWIND)))
        assertTrue(canSkip(progress(own)))
    }

    @Test fun times() {
        assertEquals("0:00", timeText(-5))
        assertEquals("8:45", timeText(525_999))
        assertEquals("1:02:03", timeText(3_723_000))
    }
}
