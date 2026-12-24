// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.cells

import android.content.Context
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import dev.victorialauncher.R
import kotlin.math.abs

/** How long a finger stays before it picks something up instead of slashing. */
private const val HOLD_MS = 300L

/**
 * Edit layout in cells. A quick stroke divides the cell it crosses, a finger that stays picks up
 * what is under it, two pulled together join their cells, the grip on a wall moves it, and a tap
 * brings the controls. Every touch is kept, so no app or widget answers one meant to arrange it.
 */
fun Modifier.cellTouch(
    state: CellState, cells: Cells, shown: Set<String>,
    onChange: (Cells, save: Boolean) -> Unit, onTick: () -> Unit,
): Modifier = composed {
    val context = LocalContext.current
    val now by rememberUpdatedState(cells)
    val showing by rememberUpdatedState(shown)
    val change by rememberUpdatedState(onChange)
    val tick by rememberUpdatedState(onTick)
    pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            down.consume()
            val start = down.position
            val began = now
            val wall = began.walls().minByOrNull { (state.handle(it) - start).getDistance() }
                ?.takeIf { (state.handle(it) - start).getDistance() < 26 * state.density / state.scale }
            val token = state.cellAt(began, start)?.let { state.tokenAt(it, start, showing) }
            val deadline = down.uptimeMillis + HOLD_MS
            var clock = down.uptimeMillis
            var holding = wall == null && token != null
            try {
                while (true) {
                    val event = if (holding) withTimeoutOrNull((deadline - clock).coerceAtLeast(1)) { next() } else next()
                    if (event == null) {
                        tick()
                        carry(state, now, showing, context, token!!, start, { change(it, true) }, tick)
                        return@awaitEachGesture
                    }
                    clock = event.changes.first().uptimeMillis
                    if (event.changes.count { it.pressed } > 1) { pinch(state, now, event, { change(it, true) }, tick); return@awaitEachGesture }
                    val finger = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                    if (!finger.pressed) {
                        state.selected = state.cellAt(now, start)?.id
                        return@awaitEachGesture
                    }
                    if ((finger.position - start).getDistance() > viewConfiguration.touchSlop / state.scale) {
                        holding = false
                        if (wall != null) pull(state, began, wall, context, change, tick)
                        else slash(state, now, showing, context, start, { change(it, true) }, tick)
                        return@awaitEachGesture
                    }
                }
            } finally {
                state.drop()
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.next(): PointerEvent =
    awaitPointerEvent(PointerEventPass.Initial).also { event -> event.changes.forEach { it.consume() } }

private suspend fun AwaitPointerEventScope.slash(
    state: CellState, cells: Cells, shown: Set<String>, context: Context, start: Offset, onDone: (Cells) -> Unit, tick: () -> Unit,
) {
    while (true) {
        val event = next()
        // A second finger that came down a moment late was meant as a pinch.
        if (event.changes.count { it.pressed } > 1) { state.cut = null; pinch(state, cells, event, onDone, tick); return }
        val finger = event.changes.first()
        if (!finger.pressed) break
        val at = finger.position
        val by = at - start
        val upright = abs(by.y) > abs(by.x)
        val middle = (start + at) / 2f
        val cell = state.cellAt(cells, middle)
        val length = if (upright) abs(by.y) / state.area.height else abs(by.x) / state.area.width
        val across = if (cell == null) 1f else (if (upright) cell.height else cell.width).toFloat() / Cells.FULL
        val near = state.near(upright, 14f)
        val line = cells.snap(if (upright) state.x(middle.x) else state.y(middle.y), upright, near)
        val within = cell != null && line > (if (upright) cell.left else cell.top) && line < (if (upright) cell.right else cell.bottom)
        val was = state.cut?.cell
        state.cut = Cut(start, at, cell?.id?.takeIf { within && length > across * 0.4f }, upright, line)
        if (state.cut?.cell != null && was == null) tick()
    }
    val cut = state.cut ?: return
    val cell = cut.cell?.let(cells::get) ?: return
    state.divide(context, cells, cell.id, cut.upright, cut.at, shown)?.let(onDone)
    tick()
}

private suspend fun AwaitPointerEventScope.pinch(state: CellState, cells: Cells, first: PointerEvent, onDone: (Cells) -> Unit, tick: () -> Unit) {
    val two = first.changes.filter { it.pressed }.take(2)
    val a = state.cellAt(cells, two[0].position)?.id
    val b = state.cellAt(cells, two[1].position)?.id
    val apart = (two[0].position - two[1].position).getDistance()
    if (a != null && b != null && a != b) state.pinched = setOf(a, b)
    var done = false
    while (true) {
        val event = next()
        if (event.changes.none { it.pressed }) return
        val now = two.mapNotNull { was -> event.changes.firstOrNull { it.id == was.id && it.pressed }?.position }
        if (done || now.size < 2 || state.pinched.isEmpty() || (now[0] - now[1]).getDistance() > apart * 0.72f) continue
        done = true
        state.pinched = emptySet()
        val joined = cells.join(a!!, b!!)
        tick()
        if (joined == null) { state.say(R.string.nue_cell_no_join); continue }
        state.remember(cells)
        if (state.selected == a || state.selected == b) state.selected = null
        onDone(joined)
    }
}

private suspend fun AwaitPointerEventScope.pull(
    state: CellState, cells: Cells, wall: Wall, context: Context, change: (Cells, Boolean) -> Unit, tick: () -> Unit,
) {
    val range = cells.range(wall) { state.least(context, it, wall.upright) }
    val widgets = cells.range(wall) { state.widgetLeast(context, it, wall.upright) }
    state.wall = wall
    var at = wall.at
    var told = false
    while (true) {
        val finger = next().changes.first()
        if (!finger.pressed) break
        val raw = if (wall.upright) state.x(finger.position.x) else state.y(finger.position.y)
        val to = cells.snap(raw, wall.upright, state.near(wall.upright, 8f), except = wall.at).coerceIn(range)
        val beyond = state.near(wall.upright, 20f)
        val stopped = raw < range.first - beyond || raw > range.last + beyond
        if (stopped && !told) {
            // Whichever of the two is what stops it here.
            val widget = if (raw < range.first) widgets.first >= range.first else widgets.last <= range.last
            state.say(if (widget) R.string.nue_cell_widget_least else R.string.nue_cell_least)
            tick()
        }
        told = stopped
        if (to != at) { at = to; state.wall = wall.copy(at = to); change(cells.move(wall, to), false) }
    }
    if (at != wall.at) { state.remember(cells); change(cells.move(wall, at), true) }
}

private suspend fun AwaitPointerEventScope.carry(
    state: CellState, cells: Cells, shown: Set<String>, context: Context, token: String, start: Offset, onDone: (Cells) -> Unit, tick: () -> Unit,
) {
    val from = cells.holding(token) ?: return
    state.heldBy = Offset.Zero
    state.held = token
    while (true) {
        val finger = next().changes.first()
        if (!finger.pressed) break
        state.heldBy = finger.position - start
        val cell = state.cellAt(cells, finger.position)
        val was = state.over?.first
        state.over = cell?.let { it.id to state.indexAt(it, finger.position, shown, token) }
        if (state.over?.first != was) tick()
    }
    val (id, index) = state.over ?: return
    val put = cells.put(token, id, index)
    if (put == cells) return
    if (id != from.id && Cells.isWidget(token)) state.refusal(context, put, listOf(id))?.let { state.say(it); return }
    state.remember(cells)
    onDone(put)
}
