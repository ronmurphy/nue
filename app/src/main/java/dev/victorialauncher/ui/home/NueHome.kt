// SPDX-License-Identifier: GPL-3.0-or-later
package dev.victorialauncher.ui.home

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.os.SystemClock
import androidx.compose.runtime.mutableIntStateOf
import dev.nue.glass.GlassPicture
import dev.nue.glass.HomeSection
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
    /** The section whose background is being changed. */
    var editing by mutableStateOf(EditReturn.pending)
    /** The copy of the wallpaper glass is made of, and the file it came from. */
    var picture by mutableStateOf<GlassPicture?>(null)
    var pictureKey: String? = null
    /** Raised when another picture was picked. */
    var pictureTick by mutableIntStateOf(0)
    var onSave: (NueSettings) -> Unit = {}

    /** Shown at once; a slider only saves where it is let go. */
    fun change(save: Boolean, by: (NueSettings) -> NueSettings) {
        settings = by(settings)
        if (save) save()
    }

    fun save() = onSave(settings)
}

/**
 * Android starts the home screen over when its wallpaper changes, its colors having changed with
 * it. Setting one from Edit layout should not end Edit layout, so where it was is kept a moment.
 */
object EditReturn {
    private var section: HomeSection? = null
    private var at = 0L
    val pending: HomeSection? get() = section?.takeIf { SystemClock.elapsedRealtime() - at < 15_000 }

    fun mark(editing: HomeSection?) { section = editing; at = SystemClock.elapsedRealtime() }
}

val LocalNueHome = compositionLocalOf { NueHome() }
