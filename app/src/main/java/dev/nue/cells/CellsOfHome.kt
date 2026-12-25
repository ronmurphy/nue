// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.cells

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nue.arrange.AddTray
import dev.nue.arrange.Tune
import dev.nue.clock.ClockStyle
import dev.nue.glass.label
import dev.nue.intro.Intro
import dev.nue.settings.partsOf
import androidx.compose.runtime.SideEffect
import dev.nue.slide.fadesBehind
import dev.victorialauncher.data.folderIdFromToken
import dev.victorialauncher.R
import dev.victorialauncher.service.HapticUtil
import dev.victorialauncher.ui.home.FavoriteEntry
import dev.victorialauncher.ui.home.NueHome

/** Puts what is on the home screen in its cells, and gives anything new a place. */
@Composable
fun BoxScope.CellsOfHome(
    cells: Cells, home: NueHome, favorites: List<FavoriteEntry>, widgets: List<Int>, clock: Boolean, nowPlaying: Boolean,
    editing: Boolean, textColor: Color, haptics: Boolean, above: Int, below: Int, scrolled: () -> Float, clear: Pair<Dp, Dp>,
    iconDp: Int, spaceDp: Int, sideDp: Int, viewport: Int, onViewportFilled: (Int) -> Unit,
    onAppsSeen: (Float, Float) -> Unit, onBlocksSeen: (List<Pair<Float, Float>>) -> Unit,
    entry: @Composable (FavoriteEntry, CellLook) -> Unit, block: @Composable (String, CellLook, Modifier) -> Unit,
) {
    val state = home.cells
    val view = LocalView.current
    val context = LocalContext.current
    val entries = remember(favorites) { favorites.associateBy { it.token } }
    val recents = home.settings.shownRecents
    // Its switch is stored apart from the cells and follows a moment later.
    val player = nowPlaying && !home.playerLeaving
    LaunchedEffect(nowPlaying) { if (!nowPlaying) home.playerLeaving = false }
    val present = remember(entries, widgets, clock, player, recents) {
        listOfNotNull(Cells.CLOCK.takeIf { clock }, Cells.NOW_PLAYING.takeIf { player }, Cells.RECENTS.takeIf { recents }) + widgets.map { "${Cells.WIDGET}$it" } + favorites.map { it.token }
    }
    val placed = remember(cells, present) { cells.with(present, null) }
    LaunchedEffect(present, cells, Intro.placing) {
        // Half of it is still the old home screen: saving that would put it over the new one.
        if (Intro.placing) return@LaunchedEffect
        // What was asked for from a cell goes in that cell, if it is large enough.
        val target = state.selected.takeIf { editing }
        val there = cells.with(present, target)
        if (there == cells) return@LaunchedEffect
        val refused = target?.let { state.refusal(context, there, listOf(it)) }
        if (refused != null) state.say(refused)
        home.change(true) { it.copy(cells = if (refused != null) placed else there) }
    }
    val shown = remember(placed, present) {
        val now = present.toSet()
        now + placed.list.flatMap { it.items }.filter { token -> token.startsWith(Cells.STACK) && Cells.widgetIds(token).any { it in widgets } }
    }
    LaunchedEffect(shown) { state.boxes.keys.retainAll(shown) }
    SideEffect {
        home.parts = { partsOf(placed, state.boxes, state::rect).map { it.copy(box = it.box.translate(state.origin)) } }
    }
    // A phone on its side keeps the height it has upright, and scrolls.
    val screen = LocalConfiguration.current
    val whole = if (editing || screen.screenWidthDp <= screen.screenHeightDp || screen.screenHeightDp >= 480) viewport
    else maxOf(viewport, with(LocalDensity.current) { screen.screenWidthDp.dp.roundToPx() })
    LaunchedEffect(whole) { onViewportFilled(whole) }
    // The letters keep clear of the widgets and go beside the apps.
    val showing by rememberUpdatedState(shown)
    LaunchedEffect(editing) {
        if (!editing) snapshotFlow {
            val y = state.origin.y
            state.boxes.filterKeys { it in showing }.entries.partition { Cells.isBlock(it.key) }.let { (blocks, apps) ->
                blocks.map { y + it.value.top to y + it.value.bottom } to
                    if (apps.isEmpty()) null else y + apps.minOf { it.value.top } to y + apps.maxOf { it.value.bottom }
            }
        }.collect { (blocks, apps) -> onBlocksSeen(blocks); apps?.let { onAppsSeen(it.first, it.second) } }
    }
    CellHome(
        placed, home, shown, textColor, editing, iconDp, spaceDp, sideDp, clear,
        entry = { token, look -> entries[token]?.let { entry(it, look) } }, block = block,
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .cellArea(state, editing, whole, above, below, scrolled)
            .fadesBehind(home)
            .then(
                if (!editing) Modifier else Modifier.cellTouch(
                    state, placed, shown, onChange = { next, save -> home.change(save) { it.copy(cells = next) } }, onTick = { HapticUtil.tick(view, haptics) },
                ),
            ),
    )
}

/** The bars over and under the home screen in Edit layout. */
@Composable
fun BoxScope.CellControls(
    cells: Cells, home: NueHome, sideDp: Int, iconDp: Int, spaceDp: Int, nowPlayingDp: Int, playerOn: Boolean, onNowPlaying: (Int) -> Unit,
    nameOf: (String) -> String?, onWidget: () -> Unit, onApp: () -> Unit, onLetters: () -> Unit, onDone: () -> Unit,
) {
    val state = home.cells
    val nue = home.settings
    val context = LocalContext.current
    fun set(next: Cells) = home.change(true) { it.copy(cells = next) }
    BackHandler(enabled = state.selected != null) { state.selected = null }
    CellTopBar(
        state, onUndo = { state.undo()?.let { (back, gone) -> if (state.selected?.let(back::get) == null) state.selected = null; if (gone != null) home.putOn(gone, back) else set(back) } }, onDone,
        Modifier.align(Alignment.TopCenter).onSizeChanged { state.topBar = it.height }.statusBarsPadding(),
    )
    if (home.editing != null) return
    val tray = Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp).onSizeChanged { state.tray = it.height }
    val cell = state.selected?.let(cells::get)
    // What is in it and can be seen has a box; the rest may be missing just now.
    val items = cell?.items.orEmpty().filter { it in state.boxes }
    if (cell == null || items.isEmpty()) {
        // Its place follows from the cell that is chosen, as a widget's does.
        val off = OWN_BLOCKS.filterNot { token ->
            when (token) { Cells.CLOCK -> nue.shownClock != ClockStyle.OFF; Cells.RECENTS -> nue.shownRecents; else -> playerOn }
        }
        AddTray(tray, Modifier.navigationBarsPadding(), onWidget, { home.namingGroup = true }, onApp, onLetters, off) { token -> home.putOn(token, if (cell != null) cells.without(token) else cells) }
        return
    }
    var from by remember(cell.id) { mutableStateOf<Cells?>(null) }
    // Not a local function: `::style` equals the one from before, so Compose would keep the first cell's.
    val style: (Boolean, (CellStyle) -> CellStyle) -> Unit = { last, by ->
        val before = from ?: cells
        if (last) { state.remember(before); from = null } else if (from == null) from = cells
        home.change(last) { s -> s.copy(cells = (s.cells ?: cells).change(cell.id) { it.copy(style = by(it.style)) }) }
    }
    val apps = items.filterNot(Cells::isBlock)
    val sizes = buildList {
        if (Cells.CLOCK in items) add(Tune(R.string.nue_edit_size, nue.clockSizePercent, 70..150) { v, last -> home.change(last) { it.copy(clockSizePercent = v) } })
        if (Cells.NOW_PLAYING in items) add(Tune(R.string.nue_cell_height, nowPlayingDp, 48..220) { v, _ -> onNowPlaying(v) })
        if (apps.isEmpty() && Cells.RECENTS in items) add(Tune(R.string.nue_cell_icon, cell.style.icon ?: iconDp, 24..96) { v, last -> style(last) { it.copy(icon = v) } })
        if (apps.isNotEmpty()) {
            val icon = cell.style.icon ?: iconDp
            add(Tune(R.string.nue_cell_icon, icon, 24..96) { v, last -> style(last) { it.copy(icon = v) } })
            if (apps.size > 1) {
                add(Tune(R.string.nue_cell_space, cell.style.space ?: spaceDp, 0..40) { v, last -> style(last) { it.copy(space = v) } })
                add(Tune(R.string.nue_cell_columns, columnsIn(state.widthDp(cell), icon, cell.style.columns, nue.columns), 1..6) { v, last -> style(last) { it.copy(columns = v) } })
            }
        }
    }
    val first = items.first()
    CellTray(
        cell, items.singleOrNull()?.let(nameOf) ?: stringResource(if (items.size == 1 && folderIdFromToken(first) != null) R.string.nue_edit_group else sectionOf(first).label), state, sideDp, sizes, items.any(Cells::fills), style, items, onRemove = { home.takeOff(it, cells) },
        onSplit = { upright ->
            val middle = if (upright) (cell.left + cell.right) / 2 else (cell.top + cell.bottom) / 2
            state.divide(context, cells, cell.id, upright, cells.snap(middle, upright, state.near(upright, 10f)), cell.items.filter { it in state.boxes }.toSet())?.let(::set)
        },
        onLook = { home.editing = sectionOf(first) }, tray, Modifier.navigationBarsPadding(),
    )
}
