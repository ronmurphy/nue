// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.cells

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import dev.nue.arrange.around as surround
import dev.nue.arrange.wholeScreen
import dev.nue.glass.HomeSection
import dev.nue.glass.PanelStyle
import dev.nue.glass.SectionBackground
import dev.nue.glass.drawPanel
import dev.nue.glass.panelTint
import dev.victorialauncher.R
import dev.victorialauncher.ui.home.NueHome
import kotlin.math.roundToInt

/** What a thing needs to know of the cell it is in to draw itself. */
class CellLook(
    val align: CellAlign, val iconDp: Int, val names: Boolean, val sideDp: Int, val background: SectionBackground?,
    /** The most of its size the clock has room for, in percent. */
    val clockPercent: Int,
)

fun sectionOf(token: String): HomeSection = when {
    token == Cells.CLOCK -> HomeSection.CLOCK
    token == Cells.NOW_PLAYING -> HomeSection.NOW_PLAYING
    token == Cells.RECENTS -> HomeSection.RECENTS
    Cells.isWidget(token) -> HomeSection.WIDGETS
    else -> HomeSection.APPS
}

/** How many apps stand side by side in a cell: as many as it was told, or as have room for their names. */
fun columnsIn(widthDp: Float, iconDp: Int, asked: Int?, usual: Int): Int = asked ?: when {
    widthDp < NAMED_DP -> (widthDp / (iconDp + 16)).toInt().coerceIn(1, 6)
    widthDp < TWO_DP -> 1
    else -> usual
}

/** A widget is as wide as [side] leaves it; aligned, all the room that is left over is on the other side of it. */
private fun widgetMargin(align: CellAlign, side: Int) = when (align) {
    CellAlign.LEFT -> PaddingValues(end = (2 * side).dp)
    CellAlign.CENTER -> PaddingValues(horizontal = side.dp)
    CellAlign.RIGHT -> PaddingValues(start = (2 * side).dp)
}

/** Under this there is no room for a name beside an icon. */
private const val NAMED_DP = 118f
private const val TWO_DP = 250f
/** What the letters at the edge take. */
internal const val LETTERS_DP = 56
/** What the clock takes at its usual size, with the lines under it. */
private const val CLOCK_WIDTH_DP = 260f
private const val CLOCK_HEIGHT_DP = 165f

/**
 * The home screen in cells. [entry] draws an app or group, [block] anything else; a widget is
 * given its cell's whole height, or its share of it.
 */
@Composable
fun CellHome(
    cells: Cells, home: NueHome, shown: Set<String>, textColor: Color, editing: Boolean,
    iconDp: Int, spaceDp: Int, sideDp: Int, clear: Pair<Dp, Dp>,
    entry: @Composable (String, CellLook) -> Unit,
    block: @Composable (String, CellLook, Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = home.cells
    val density = LocalDensity.current
    state.density = density.density
    Layout(
        modifier = modifier
            .onSizeChanged { state.area = Size(it.width.toFloat(), it.height.toFloat()) }
            .onPlaced { state.canvas = it }
            .onGloballyPositioned { state.origin = it.positionInWindow() }
            .drawCells(state, cells, home, shown, textColor, editing),
        content = {
            cells.list.forEach { cell ->
                key(cell.id) {
                    val carrying = state.held != null && state.held in cell.items
                    Box(Modifier.zIndex(if (carrying) 1f else 0f).fillMaxSize()) {
                        CellContent(cell, home, shown, editing, iconDp, spaceDp, sideDp, clear, entry, block)
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        fun x(at: Int) = (at.toFloat() * width / Cells.FULL).roundToInt()
        fun y(at: Int) = (at.toFloat() * height / Cells.FULL).roundToInt()
        val placed = measurables.mapIndexed { i, it ->
            val c = cells.list[i]
            it.measure(Constraints.fixed((x(c.right) - x(c.left)).coerceAtLeast(0), (y(c.bottom) - y(c.top)).coerceAtLeast(0)))
        }
        layout(width, height) { placed.forEachIndexed { i, it -> it.place(x(cells.list[i].left), y(cells.list[i].top)) } }
    }
}

@Composable
private fun CellContent(
    cell: Cell, home: NueHome, shown: Set<String>, editing: Boolean, iconDp: Int, spaceDp: Int, sideDp: Int, clear: Pair<Dp, Dp>,
    entry: @Composable (String, CellLook) -> Unit, block: @Composable (String, CellLook, Modifier) -> Unit,
) {
    val state = home.cells
    val items = cell.items.filter { it in shown }
    if (items.isEmpty()) {
        if (editing) Box(Modifier.fillMaxSize(), Alignment.Center) {
            Icon(Icons.Filled.Add, stringResource(R.string.nue_cell_empty), tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(28.dp))
        }
        return
    }
    val style = cell.style
    val icon = style.icon ?: iconDp
    val widthDp = state.widthDp(cell)
    // The room the letters' edge takes, on whichever side this cell reaches it.
    val narrow = widthDp < TWO_DP
    // In the middle only the letters themselves are kept clear, not the whole edge that opens the
    // list: with all of it, the middle would be hardly any further than the left.
    val most = if (style.align == CellAlign.CENTER) LETTERS_DP.dp else Dp.Infinity
    val start = if (cell.left == 0) minOf(clear.first, most) else 0.dp
    val end = if (cell.right == Cells.FULL) minOf(clear.second, most) else 0.dp
    // The clock in the middle keeps the same room on both sides, or it would not be the middle.
    val centered = style.align == CellAlign.CENTER && !narrow
    val blockStart = if (centered) maxOf(start, end) else start
    val blockEnd = if (centered) maxOf(start, end) else end
    // A narrow cell has no room to spare for a margin made for the whole screen.
    val side = (style.side ?: if (narrow) minOf(sideDp, 12) else sideDp)
    val inner = widthDp - start.value - end.value - 2 * (side - 8).coerceAtLeast(0)
    val columns = columnsIn(inner, icon, style.columns, home.settings.columns)
    val names = inner / columns >= NAMED_DP
    val clockRoom = (minOf((inner + start.value + end.value - blockStart.value - blockEnd.value) / CLOCK_WIDTH_DP, if (items.size == 1) state.heightDp(cell) / CLOCK_HEIGHT_DP else 1.5f) * 100).toInt().coerceIn(35, 150)
    val look = { token: String -> CellLook(style.align, icon, names, side, style.look ?: home.settings.looks[sectionOf(token)], clockRoom) }
    val fills = items.any(Cells::fills)

    @Composable
    fun Modifier.carried(token: String): Modifier =
        if (state.held != token) this else zIndex(1f).offset { state.heldBy.round() }.then(Modifier)

    Box(Modifier.fillMaxSize(), contentAlignment = if (fills) Alignment.TopStart else BiasAlignment(0f, style.down / 500f - 1f)) {
        val scroll = rememberScrollState()
        Column(
            Modifier.fillMaxWidth().then(
                if (fills) Modifier.fillMaxSize()
                // Scrolling cuts off at the edge of the cell, which what is carried has to leave.
                else if (state.held in items) Modifier.wrapContentHeight(unbounded = true)
                else Modifier.verticalScroll(scroll, enabled = !editing && scroll.maxValue > 0),
            ),
        ) {
            var i = 0
            while (i < items.size) {
                val token = items[i]
                if (Cells.isBlock(token)) {
                    val widget = Cells.fills(token)
                    val recents = token == Cells.RECENTS
                    key(token) {
                        Box(
                            Modifier.fillMaxWidth().then(if (widget) Modifier.weight(1f) else Modifier.onGloballyPositioned { state.whole(token, it) }.padding(start = blockStart, end = blockEnd)).carried(token),
                        ) {
                            block(
                                token, look(token),
                                if (recents) Modifier.fillMaxSize().padding(widgetMargin(style.align, style.side ?: 4))
                                else if (widget) Modifier.fillMaxSize().padding(widgetMargin(style.align, style.side ?: 0)).onGloballyPositioned { state.place(token, it) }
                                else Modifier,
                            )
                        }
                    }
                    i++
                } else {
                    val run = items.drop(i).takeWhile { !Cells.isBlock(it) }
                    AppLines(columns, style.align, (style.space ?: spaceDp).dp, (end - start) / 2, Modifier.padding(start = start, end = end).padding(horizontal = (side - 8).coerceAtLeast(0).dp)) {
                        run.forEach { app ->
                            key(app) {
                                Box(Modifier.carried(app).onGloballyPositioned { state.place(app, it) }, Alignment.Center) { entry(app, look(app)) }
                            }
                        }
                    }
                    i += run.size
                }
            }
        }
    }
}

/**
 * Apps in lines of [columns]. From the left, each has an equal share of the width; in the middle or
 * from the right they are only as wide as the longest name, so that there is something to align.
 * [lean] is how far the middle of the cell is from the middle of the room there is for them.
 */
@Composable
private fun AppLines(columns: Int, align: CellAlign, space: Dp, lean: Dp, modifier: Modifier, content: @Composable () -> Unit) =
    Layout(content, modifier.fillMaxWidth()) { measurables, constraints ->
        val share = constraints.maxWidth / columns
        val own = align != CellAlign.LEFT
        val used = if (own) minOf(columns, measurables.size).coerceAtLeast(1) else columns
        val width = if (own) (measurables.maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: share).coerceIn(1, constraints.maxWidth / used) else share
        val placed = measurables.map { it.measure(Constraints(minWidth = width, maxWidth = width)) }
        val lines = placed.chunked(used)
        val left = when (align) {
            CellAlign.LEFT -> 0
            CellAlign.CENTER -> (constraints.maxWidth - width * used).let { spare -> (spare / 2 + lean.roundToPx()).coerceIn(0, spare.coerceAtLeast(0)) }
            CellAlign.RIGHT -> constraints.maxWidth - width * used
        }
        val gap = space.roundToPx()
        val heights = lines.map { line -> line.maxOf { it.height } }
        layout(constraints.maxWidth, heights.sum() + gap * (lines.size - 1).coerceAtLeast(0)) {
            var y = 0
            lines.forEachIndexed { l, line ->
                line.forEachIndexed { c, it -> it.place(left + c * width, y + (heights[l] - it.height) / 2) }
                y += heights[l] + gap
            }
        }
    }

/** Draws the area smaller in Edit layout, between the two bars of controls. [whole] can be more than the screen, to scroll. */
fun Modifier.cellArea(state: CellState, editing: Boolean, whole: Int, above: Int, below: Int, scrolled: () -> Float): Modifier = layout { measurable, constraints ->
    val height = (maxOf(whole, constraints.maxHeight) - above - below).coerceAtLeast(1)
    val placed = measurable.measure(Constraints.fixed(constraints.maxWidth, height))
    val room = constraints.maxHeight - state.topBar - state.tray
    val scale = if (editing) minOf(1f, room / height.toFloat()).coerceAtLeast(0.25f) else 1f
    layout(constraints.maxWidth, constraints.maxHeight) {
        state.scale = scale
        val x = ((constraints.maxWidth - placed.width * scale) / 2f).toInt()
        placed.placeWithLayer(IntOffset(x, if (editing) state.topBar else above + scrolled().roundToInt())) {
            scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/** Edit layout dims the wallpaper, so the lighter of the theme's two accents is the one that shows. */
@Composable
internal fun brightAccent(): Color = MaterialTheme.colorScheme.let { if (it.primary.luminance() > it.inversePrimary.luminance()) it.primary else it.inversePrimary }

/** The backgrounds under everything, and in Edit layout the walls, the slash and what is held over it. */
private fun Modifier.drawCells(
    state: CellState, cells: Cells, home: NueHome, shown: Set<String>, textColor: Color, editing: Boolean,
): Modifier = composed {
    val shared = home.settings.looks
    val looks = (shared.values + cells.list.mapNotNull { it.style.look }).map { it.color }.distinct()
    val tints = looks.associateWith { panelTint(it, textColor) }
    val screen = wholeScreen()
    val bright = brightAccent()
    drawWithContent {
        val margin = 12.dp.toPx()
        fun panel(look: SectionBackground, box: Rect) {
            if (look.style == PanelStyle.NONE) return
            val edge = 4.dp.toPx()
            val within = Rect(maxOf(box.left, edge), box.top, minOf(box.right, size.width - edge), box.bottom)
            if (within.width > 0 && within.height > 0) drawPanel(look, within, tints.getValue(look.color), home.picture, state.origin / state.scale, screen / state.scale)
        }
        cells.list.forEach { cell ->
            val items = cell.items.filter { it in shown && it != state.held }
            if (items.isEmpty()) return@forEach
            val own = cell.style.look
            if (cell.style.fill) {
                (own ?: shared[sectionOf(items[0])])?.let { panel(it, state.rect(cell).deflate(4.dp.toPx())) }
                return@forEach
            }
            fun room(token: String) = when (sectionOf(token)) { HomeSection.CLOCK -> margin; HomeSection.APPS -> margin * 0.6f; else -> 0f }
            fun around(tokens: List<String>) = tokens.mapNotNull { state.boxes[it]?.inflate(room(it)) }.takeIf { it.isNotEmpty() }
                ?.let { surround(it) }
            if (own != null) around(items)?.let { panel(own, it) }
            else items.groupBy(::sectionOf).forEach { (section, tokens) -> shared[section]?.let { look ->
                (if (section == HomeSection.APPS) listOf(tokens) else tokens.map(::listOf)).forEach { t -> around(t)?.let { panel(look, it) } }
            } }
        }
        drawContent()
        if (editing) drawEditing(state, cells, bright)
    }
}

private fun DrawScope.drawEditing(state: CellState, cells: Cells, bright: Color) {
    // As thick as it looks, however small the screen is drawn.
    val dp = density / state.scale
    val round = CornerRadius(18 * dp)
    cells.list.forEach { cell ->
        val box = state.rect(cell).deflate(3 * dp)
        val lit = cell.id in state.pinched || cell.id == state.over?.first || state.cut?.cell == cell.id || cell.id == state.selected && !state.letters
        drawRoundRect(if (lit) bright.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f), box.topLeft, box.size, round)
        drawRoundRect(if (lit) bright else Color.White.copy(alpha = 0.5f), box.topLeft, box.size, round, Stroke((if (lit) 2.5f else 1.2f) * dp))
    }
    if (state.letters) return
    if (state.held == null && state.cut == null) (state.wall?.let(::listOf) ?: cells.walls()).forEach { wall ->
        val at = state.handle(wall)
        val held = state.wall != null
        val long = 34 * dp
        val thick = (if (held) 8 else 6) * dp
        val size = if (wall.upright) Size(thick, long) else Size(long, thick)
        val from = Offset(at.x - size.width / 2, at.y - size.height / 2)
        drawRoundRect(Color.Black.copy(alpha = 0.45f), from - Offset(1.5f * dp, 1.5f * dp), Size(size.width + 3 * dp, size.height + 3 * dp), CornerRadius(thick))
        drawRoundRect(if (held) bright else Color.White, from, size, CornerRadius(thick))
    }
    state.cut?.let { cut ->
        cut.cell?.let(cells::get)?.let { cell ->
            val box = state.rect(cell)
            val line = cut.at.toFloat() / Cells.FULL * if (cut.upright) size.width else size.height
            val (a, b) = if (cut.upright) Offset(line, box.top + 8 * dp) to Offset(line, box.bottom - 8 * dp) else Offset(box.left + 8 * dp, line) to Offset(box.right - 8 * dp, line)
            drawLine(bright, a, b, 4 * dp, StrokeCap.Round)
        }
        drawLine(Color.White.copy(alpha = if (cut.cell == null) 0.8f else 0.35f), cut.from, cut.to, 5 * dp, StrokeCap.Round)
    }
    state.over?.let { (id, index) ->
        val cell = cells[id] ?: return@let
        val token = cell.items.drop(index).firstOrNull { it != state.held && it in state.boxes }
        val last = cell.items.lastOrNull { it != state.held && it in state.boxes }
        val box = state.boxes[token ?: last ?: return@let] ?: return@let
        val beside = box.width < state.rect(cell).width * 0.7f
        val x = if (token != null) box.left else box.right
        val y = if (token != null) box.top else box.bottom
        if (beside) drawLine(bright, Offset(x, box.top), Offset(x, box.bottom), 4 * dp, StrokeCap.Round)
        else drawLine(bright, Offset(box.left + 12 * dp, y), Offset(box.right - 12 * dp, y), 4 * dp, StrokeCap.Round)
    }
}
