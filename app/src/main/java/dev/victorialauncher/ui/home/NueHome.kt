// SPDX-License-Identifier: GPL-3.0-or-later
package dev.victorialauncher.ui.home

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.victorialauncher.data.NueSettings

/**
 * nue's own part of the home screen's state.
 *
 * Handed down around [HomeRoute] rather than through it: that function is as large as a method
 * can be, and one more value in it made D8 write a class Android refuses to load.
 */
class NueHome {
    var settings by mutableStateOf(NueSettings())
    /** While a group's panel is up, so the A-Z edge does not take its taps. */
    var groupOpen by mutableStateOf(false)
}

val LocalNueHome = compositionLocalOf { NueHome() }
