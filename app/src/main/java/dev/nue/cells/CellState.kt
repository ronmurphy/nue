// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.cells

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import dev.victorialauncher.R
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** A slash on its way: where it would divide which cell, or null while it is too short to. */
class Cut(val from: Offset, val to: Offset, val cell: Int?, val upright: Boolean, val at: Int)

/** Where everything in the cells is, in the pixels of the area they cover, and what a finger is doing to them. */
class CellState {
    var area by mutableStateOf(Size.Zero)
    var density = 1f
    var canvas: LayoutCoordinates? = null
    var origin by mutableStateOf(Offset.Zero)
    /** How much smaller it is drawn in Edit layout. */
    var scale by mutableFloatStateOf(1f)
    /** The room above the area, under the status bar. */
    var above by mutableIntStateOf(0)
    var topBar by mutableIntStateOf(0)
    var tray by mutableIntStateOf(0)
    val boxes = mutableStateMapOf<String, Rect>()

    /** The cell the controls are for. */
    var selected by mutableStateOf<Int?>(null)
    /** Choosing apps is a page of its own; Edit layout goes on after it, with the same cell. */
    var returning = false
    /** The letters are being placed, which is done over the home screen by controls of its own. */
    var letters by mutableStateOf(false)
    var cut by mutableStateOf<Cut?>(null)
    var wall by mutableStateOf<Wall?>(null)
    var pinched by mutableStateOf<Set<Int>>(emptySet())
    var held by mutableStateOf<String?>(null)
    var heldBy by mutableStateOf(Offset.Zero)
    var over by mutableStateOf<Pair<Int, Int>?>(null)
    @get:StringRes
    var message by mutableStateOf<Int?>(null)
    /** Counts up, so the same message twice stays its full time again. */
    var said by mutableIntStateOf(0)
    /** What the cells were, and the block that was taken off the home screen then, if one was. */
    private val undos = mutableStateListOf<Pair<Cells, String?>>()
    val canUndo get() = undos.isNotEmpty()

    fun say(@StringRes text: Int) { message = text; said++ }
    fun remember(cells: Cells, gone: String? = null) { if (gone != null || undos.lastOrNull()?.first != cells) undos += cells to gone; if (undos.size > 60) undos.removeAt(0) }
    fun undo(): Pair<Cells, String?>? = undos.removeLastOrNull()

    fun leave() { selected = null; message = null; undos.clear(); drop() }
    fun drop() { cut = null; wall = null; held = null; over = null; pinched = emptySet(); heldBy = Offset.Zero }

    fun place(token: String, at: LayoutCoordinates) {
        val canvas = canvas?.takeIf { it.isAttached && at.isAttached } ?: return
        // While it is carried it is somewhere it does not belong.
        if (token == held) return
        val box = canvas.localBoundingBoxOf(at, clipBounds = false)
        if (boxes[token] != box) boxes[token] = box
    }

    /** The clock's writing is less than the room it takes, which is what it is placed by. */
    private val wholes = HashMap<String, Rect>()
    fun whole(token: String, at: LayoutCoordinates) {
        val canvas = canvas?.takeIf { it.isAttached && at.isAttached } ?: return
        if (token != held) wholes[token] = canvas.localBoundingBoxOf(at, clipBounds = false)
    }

    fun x(px: Float) = (px / area.width.coerceAtLeast(1f) * Cells.FULL).roundToInt()
    fun y(px: Float) = (px / area.height.coerceAtLeast(1f) * Cells.FULL).roundToInt()
    fun rect(cell: Cell) = Rect(
        cell.left * area.width / Cells.FULL, cell.top * area.height / Cells.FULL,
        cell.right * area.width / Cells.FULL, cell.bottom * area.height / Cells.FULL,
    )
    fun widthDp(cell: Cell) = cell.width * area.width / Cells.FULL / density
    fun heightDp(cell: Cell) = cell.height * area.height / Cells.FULL / density
    private fun units(px: Float, upright: Boolean) = ceil(px / (if (upright) area.width else area.height).coerceAtLeast(1f) * Cells.FULL).toInt()

    fun cellAt(cells: Cells, at: Offset): Cell? = cells.at(x(at.x), y(at.y))
    fun handle(wall: Wall): Offset {
        val along = (wall.from + wall.to) / 2f / Cells.FULL
        val line = wall.at.toFloat() / Cells.FULL
        return if (wall.upright) Offset(line * area.width, along * area.height) else Offset(along * area.width, line * area.height)
    }
    fun near(upright: Boolean, dp: Float) = units(dp * density, upright)

    /** The thing under a finger, the nearest if it is just beside one. */
    fun tokenAt(cell: Cell, at: Offset, shown: Set<String>): String? =
        cell.items.filter { it in shown }.firstOrNull { boxes[it]?.inflate(10 * density)?.contains(at) == true }

    /** Where in [cell]'s own list something let go at [at] would go: before the first thing that comes after it. */
    fun indexAt(cell: Cell, at: Offset, shown: Set<String>, moving: String): Int {
        val next = cell.items.firstOrNull { token ->
            val box = boxes[token]?.takeIf { token in shown && token != moving } ?: return@firstOrNull false
            at.y < box.top || at.y <= box.bottom && at.x < box.center.x && (box.width < area.width * cell.width / Cells.FULL * 0.7f || at.y < box.center.y) ||
                at.y < box.center.y && box.width >= area.width * cell.width / Cells.FULL * 0.7f
        } ?: return cell.items.size
        return cell.items.indexOf(next)
    }

    /** The least [cell] can be across, or up and down, for what is in it. */
    fun least(context: Context, cell: Cell, upright: Boolean): Int =
        maxOf(units(LEAST_DP * density, upright), widgetLeast(context, cell, upright))

    fun widgetLeast(context: Context, cell: Cell, upright: Boolean): Int =
        cell.items.flatMap(Cells::widgetIds).maxOfOrNull { units(leastOf(context, it, upright).toFloat(), upright) } ?: 0

    /** Null when both halves have room for what they would hold, or else what to say about it. */
    @StringRes
    fun refusal(context: Context, cells: Cells, changed: List<Int>): Int? {
        val all = changed.mapNotNull(cells::get)
        val tight = all.any { it.width < widgetLeast(context, it, true) || it.height < widgetLeast(context, it, false) }
        // A hair under, from rounding, is no reason to refuse.
        val small = all.any { it.width < units(LEAST_DP * density, true) - 20 || it.height < units(LEAST_DP * density, false) - 20 }
        return if (tight) R.string.nue_cell_widget_least else if (small) R.string.nue_cell_least else null
    }

    /** What is in the two halves of a slash stays where it was, unless it stood in the middle. */
    fun settled(before: Cell, cells: Cells, shown: Set<String>): Cells = Cells(cells.list.map { cell ->
        val held = cell.items.filter { it in shown }.mapNotNull { wholes[it] ?: boxes[it] }
        val within = cell.left >= before.left && cell.right <= before.right && cell.top >= before.top && cell.bottom <= before.bottom
        if (!within || held.isEmpty() || abs(before.style.down - 500) <= 50) return@map cell
        val box = rect(cell)
        val top = held.minOf { it.top }
        cell.copy(style = cell.style.copy(down = Cells.downFor(top, held.maxOf { it.bottom } - top, box.top, box.bottom)))
    })

    /** Divides a cell, unless something in it, or the cell, would get too small; then it says so. */
    fun divide(context: Context, cells: Cells, id: Int, upright: Boolean, at: Int, shown: Set<String>): Cells? {
        val cell = cells[id] ?: return null
        val halves = cells.split(id, upright, at) { token ->
            boxes[token]?.takeIf { token in shown }?.center?.let { if (upright) x(it.x) else y(it.y) }
        } ?: return null
        refusal(context, halves, halves.list.filter { it !in cells.list }.map { it.id })?.let { say(it); return null }
        remember(cells)
        return settled(cell, halves, shown)
    }

    private fun leastOf(context: Context, widget: Int, upright: Boolean): Int = leasts.getOrPut(widget) {
        val info = runCatching { AppWidgetManager.getInstance(context).getAppWidgetInfo(widget) }.getOrNull() ?: return 0
        fun of(mode: Int, resized: Int, normal: Int) =
            // One that can be resized without saying how far may be as small as a cell can.
            if (info.resizeMode and mode != 0) minOf(resized.coerceAtLeast(0), normal) else normal
        of(AppWidgetProviderInfo.RESIZE_HORIZONTAL, info.minResizeWidth, info.minWidth) to
            of(AppWidgetProviderInfo.RESIZE_VERTICAL, info.minResizeHeight, info.minHeight)
    }.let { if (upright) it.first else it.second }
    private val leasts = HashMap<Int, Pair<Int, Int>>()

    companion object { const val LEAST_DP = 56f }
}
