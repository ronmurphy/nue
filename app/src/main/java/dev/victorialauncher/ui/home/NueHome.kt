// SPDX-License-Identifier: GPL-3.0-or-later
package dev.victorialauncher.ui.home

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.mutableIntStateOf
import dev.nue.cells.CellState
import dev.nue.glass.GlassPicture
import dev.nue.glass.HomeSection
import dev.nue.settings.HomePart
import androidx.compose.ui.geometry.Rect
import dev.nue.slide.SlideState
import dev.nue.slide.StarApps
import dev.victorialauncher.data.AppInfo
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
    /** The groups open in the panel, outermost first; the last is the one shown. */
    var panelPath by mutableStateOf(listOf<String>())
        internal set
    /** Where the thumb was when the panel was opened, in the window. */
    var panelAnchor by mutableStateOf(Offset.Zero)
        private set
    /** Whether it comes out of the thumb, or takes the place of a grid already there. */
    var panelGrows = true
        private set

    fun openPanel(id: String, at: Offset, grows: Boolean) { panelAnchor = at; panelGrows = grows; panelPath = listOf(id) }

    /** What the sliders in Edit layout are for, one unit of [dev.nue.arrange.Shelves]; null shows the shelves. */
    var tuning by mutableStateOf<String?>(null)
    /** The home screen in cells: where things are, and what is being done to them. */
    val cells = CellState()
    val startsInEdit get() = EditReturn.pending != null || cells.returning
    /** The section whose background is being changed. */
    var editing by mutableStateOf(EditReturn.pending)
    /** The copy of the wallpaper glass is made of, and the file it came from. */
    var picture by mutableStateOf<GlassPicture?>(null)
    var pictureKey: String? = null
    /** Raised when another picture was picked. */
    var pictureTick by mutableIntStateOf(0)
    /** The apps that are out around the thumb, from a group or the pinned corner. */
    val slide = SlideState()
    /** The look of what they lie on is being changed. */
    var choosingLook by mutableStateOf(false)
    var choosingPins by mutableStateOf(false)
    /** Every app there is by its key, with the names given to them, for nue's own parts. */
    var apps by mutableStateOf<Map<String, AppInfo>>(emptyMap())
    var names by mutableStateOf<Map<String, String>>(emptyMap())
    var haptics = true
    /** The apps the player can start. */
    val starters: List<AppInfo> get() = settings.playerApps.mapNotNull { apps[it] }
    val pinnedApps: List<AppInfo> get() = settings.pins.mapNotNull { apps[it] }
    /** With nothing pinned the button is still there, to choose some, unless something else has the corner. */
    val showsPins: Boolean get() = settings.showPins && (settings.star != StarApps.PINNED || pinnedApps.isNotEmpty() || !settings.cornerTaken)
    /** When each package was last used; read again each time the home screen comes back. */
    var lastUsed by mutableStateOf<Map<String, Long>>(emptyMap())
    /** Apps left out of the lists are left out of the recent ones too. */
    var hiddenApps by mutableStateOf<Set<String>>(emptySet())

    /** Whether what the apps lie on hides the home screen: glass is made of the wallpaper alone. */
    val slideHides: Boolean get() = settings.slidePanel.style.usesPicture && picture != null

    fun nameOf(app: AppInfo): String = names[app.key] ?: app.label

    /** Where things on the home screen are, for its picture in the settings. */
    var parts: () -> List<HomePart> = { emptyList() }
    var lettersAt by mutableStateOf<Rect?>(null)
    /** Edit layout was asked for in the settings: it opens once the home screen is there. */
    var editNext = false
    var cornerAt: Rect? = null

    /** The group whose widgets show the controls for their width and height. */
    var sizing by mutableStateOf<String?>(null)
    fun size(group: String) {
        sizing = group
        if (group !in panelPath && settings.opensInPanel) openPanel(group, slide.area.center, grows = true)
    }

    /** The wallpaper menu's New group is asking for a name. */
    var namingGroup by mutableStateOf(false)
    /** A group just made, to open once the home screen has it. */
    var opening by mutableStateOf<String?>(null)
    /** Whether a group stands apart from the apps, or null for one that is not on the home screen itself. */
    var standsAlone: (String) -> Boolean? = { null }
    var onPlaceGroup: (String, Boolean) -> Unit = { _, _ -> }
    var onNewGroup: (String) -> Unit = {}

    /** The player was taken off the home screen, and its switch has yet to follow. */
    var playerLeaving by mutableStateOf(false)
    var onPlayer: (Boolean) -> Unit = {}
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
