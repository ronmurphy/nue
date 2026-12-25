// SPDX-License-Identifier: GPL-3.0-or-later
package dev.victorialauncher.data

import dev.nue.cells.Cells
import dev.nue.clock.ClockStyle
import dev.nue.glass.HomeSection
import dev.nue.glass.PanelStyle
import dev.nue.glass.SectionBackground
import dev.nue.icons.IconColours
import dev.nue.icons.IconEffects
import dev.nue.icons.Icons
import dev.nue.player.BOOK_APPS
import dev.nue.slide.SlideShape
import dev.nue.slide.StarApps

/** How text over the wallpaper is kept readable. The text color setting, unless Auto, still picks the color. */
enum class LetterStyle {
    /** Dark or light, whichever reads on the wallpaper. */
    PLAIN,
    /** A shade of the wallpaper's own color with a soft edge. */
    GLOW,
    /** White with a dark edge, whatever the wallpaper. */
    EDGE,
    /** As [GLOW], with the alphabet on a tinted bar. */
    STRIP,
}

/** What nue adds to the home screen, kept together so it travels as one value. */
data class NueSettings(
    /** Favorites side by side (2) or one under another (1). */
    val columns: Int = 2,
    /** Apps rest at the bottom of the screen, until Edit layout is used and [dev.nue.arrange.Shelves] says. */
    val lowFavorites: Boolean = true,
    /** A group opens in a panel at the bottom instead of unfolding where it is. */
    val groupPanel: Boolean = true,
    /** A search bar at the very bottom of the home screen. */
    val searchBar: Boolean = false,
    val letterStyle: LetterStyle = LetterStyle.GLOW,
    /** How app icons are redrawn: an index of [dev.nue.icons.Icons.STYLES], 0 for the apps' own. */
    val iconStyle: Int = Icons.ORIGINAL,
    val iconColours: String = IconColours.APP,
    val iconEffect: String = IconEffects.NONE,
    val showWidgets: Boolean = true,
    /** Widgets switched off but kept, with their settings and place. */
    val hiddenWidgets: Set<Int> = emptySet(),
    /** A new setup gets [ClockStyle.LINES]; off here so nothing flashes up before the settings are read. */
    val clock: ClockStyle = ClockStyle.OFF,
    /** The one it had, for when it is put back from Edit layout. */
    val lastClock: ClockStyle = ClockStyle.LINES,
    val clockDate: Boolean = true,
    val clockBattery: Boolean = true,
    /** Off until asked for: it needs leave to read the calendar. */
    val clockEvents: Boolean = false,
    val clockSizePercent: Int = 100,
    /** What is drawn behind each part of the home screen; a part left out has nothing. */
    val backgrounds: Map<HomeSection, SectionBackground> = emptyMap(),
    /** The pinned apps' button in the bottom corner. */
    val showPins: Boolean = true,
    val pins: List<String> = emptyList(),
    /** Whether that button holds the pinned apps, the ones last used, or both. */
    val star: StarApps = StarApps.PINNED,
    /** Whether one app, search or the assistant is set for the corner; only read, never saved from here. */
    val cornerTaken: Boolean = false,
    val pinsLeft: Boolean = false,
    /** The apps last used in a cell of the home screen, and the places the pinned ones keep there. */
    val recents: Boolean = false,
    val recentNames: Boolean = true,
    val recentPins: Map<String, Int> = emptyMap(),
    val pinShape: SlideShape = SlideShape.AUTO,
    /** How a pressed group's apps come out to the thumb. */
    val groupShape: SlideShape = SlideShape.AUTO,
    /** What those apps lie on; null until chosen, to go with the apps on the home screen. */
    val slideLook: SectionBackground? = null,
    /** The apps kept in another app's swipe pop-up, by that app's key. */
    val tucked: Map<String, List<String>> = emptyMap(),
    /** How far up its shelf something was moved, in dp. */
    val lifts: Map<String, Int> = emptyMap(),
    /** The home screen in cells; null until Edit layout is first opened and makes them from what was there. */
    val cells: Cells? = null,
    /** Off goes back to the home screen as it was before cells, which is kept. */
    val useCells: Boolean = true,
    /** The player's buttons and time line go with the icon theme and the panel behind them. */
    val playerLooks: Boolean = true,
    /** For a book, previous and next are 30 seconds back and forward. */
    val bookSkips: Boolean = true,
    /** How far along a book is, under the player's buttons. */
    val bookLine: Boolean = true,
    /** The apps, by key, that the player can start while nothing plays; with none it is gone until something does. */
    val playerApps: List<String> = emptyList(),
    /** The apps, by package, that play books rather than music. */
    val bookApps: Set<String> = BOOK_APPS,
    /** A home screen with nothing more to show still stretches under the finger, as Victoria's does. */
    val bounce: Boolean = false,
) {
    val slidePanel: SectionBackground
        get() = slideLook ?: backgrounds[HomeSection.APPS]?.takeIf { it.style != PanelStyle.NONE } ?: SectionBackground(PanelStyle.LIQUID)

    /** Two columns leave no room to unfold a group in place, so they always use the panel. */
    val opensInPanel: Boolean get() = groupPanel || columns == 2 || shownCells != null

    val shownCells: Cells? get() = cells.takeIf { useCells }

    /** They go with the widgets too. Only cells have room for them. */
    val shownRecents: Boolean get() = recents && showWidgets

    /** Until they are given a look, the recent apps lie on what the star's apps do. */
    val looks: Map<HomeSection, SectionBackground>
        get() = if (HomeSection.RECENTS in backgrounds) backgrounds else backgrounds + (HomeSection.RECENTS to slidePanel)

    /** The clock is one of the widgets, so it goes with them. */
    val shownClock: ClockStyle get() = if (showWidgets) clock else ClockStyle.OFF

    fun shown(widgetIds: List<Int>): List<Int> =
        if (showWidgets) widgetIds.filter { it !in hiddenWidgets } else emptyList()
}

/** What the settings screen needs to show and change [NueSettings]. */
class LayoutSettings(
    val nue: NueSettings,
    /** Every widget on the home screen with its name, hidden ones too. */
    val homeWidgets: List<Pair<Int, String>>,
    val onUpdate: ((NueSettings) -> NueSettings) -> Unit,
)
