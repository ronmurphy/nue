// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.arrange

import android.view.WindowManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import dev.nue.glass.HomeSection
import dev.nue.glass.PanelStyle
import dev.nue.glass.SectionBackground
import dev.nue.glass.drawPanel
import dev.nue.glass.panelTint
import dev.victorialauncher.ui.home.NueHome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Where everything on the home screen is, measured in the column that holds it, and what is held.
 *
 * Read only while drawing and by the drag, never while composing: every row writes here on every
 * layout, and composing from it would lay the rows out again without end.
 */
class ArrangeState {
    val cells = mutableStateMapOf<String, DragCell>()
    private val contents = mutableStateMapOf<String, Rect>()
    private val handles = HashMap<String, Rect>()
    var column: LayoutCoordinates? = null
    var origin by mutableStateOf(Offset.Zero)

    /** How much smaller everything is drawn, so that it fits above the controls. */
    var scale by mutableFloatStateOf(1f)
    /** The rows of each unit, apps side by side being one, and the unit each row is in. */
    var units: Map<String, List<String>> = emptyMap()
        set(value) { field = value; unitOf = value.entries.flatMap { (unit, keys) -> keys.map { it to unit } }.toMap() }
    var unitOf: Map<String, String> = emptyMap()
        private set
    /** The rows being held, and where each is from the first one's corner. */
    var carried by mutableStateOf<Map<String, Offset>>(emptyMap())
    /** Where the top left corner of what is held should be, whatever place it has in the list. */
    var heldAt by mutableStateOf(Offset.Zero)
    /** The places read are from before the last move until the rows have been laid out again. */
    var settling = false
        private set

    private fun boxOf(at: LayoutCoordinates): Rect? {
        val column = column?.takeIf { it.isAttached } ?: return null
        return if (at.isAttached) column.localBoundingBoxOf(at, clipBounds = false) else null
    }

    fun cell(key: String, at: LayoutCoordinates, wide: Boolean, inset: Float) {
        val box = boxOf(at) ?: return
        val rect = Rect(box.left + inset, box.top, box.right - inset, box.bottom)
        if (cells[key]?.let { it.rect == rect && it.wide == wide } != true) cells[key] = DragCell(rect, wide)
    }

    fun content(key: String, at: LayoutCoordinates) {
        val box = boxOf(at) ?: return
        if (contents[key] != box) contents[key] = box
    }

    fun noContent(key: String) { contents.remove(key) }

    fun handle(key: String, at: LayoutCoordinates) { boxOf(at)?.let { handles[key] = it } }

    fun keep(present: Set<String>) {
        cells.keys.retainAll { it in present }
        contents.keys.retainAll { it in present }
    }

    fun slotOf(at: LayoutCoordinates): Offset? = column?.takeIf { it.isAttached }?.localPositionOf(at, Offset.Zero)

    /** The rows a finger at [at] would take hold of: a whole block by its name, or else one. */
    fun grab(at: Offset): List<String> {
        handles.entries.firstOrNull { it.key in units && it.value.inflate(16f).contains(at) }?.let { return units.getValue(it.key) }
        return cells.entries.firstOrNull { !Shelves.isMark(it.key) && (contents[it.key]?.inflate(24f) ?: it.value.rect).contains(at) }
            ?.let { listOf(it.key) }.orEmpty()
    }

    fun boxOf(keys: Collection<String>): Rect? = keys.mapNotNull { cells[it]?.rect }.takeIf { it.isNotEmpty() }?.let(::around)

    fun settle(scope: CoroutineScope) {
        settling = true
        scope.launch {
            repeat(2) { withFrameNanos { } }
            settling = false
        }
    }

    /** The boxes backgrounds go in: each run of apps together, everything else, a group placed apart too, on its own. */
    fun panels(rows: List<PanelRow>, margin: Float): List<Triple<HomeSection, Rect, String>> = rows.groupBy { it.unit }.mapNotNull { (unit, own) ->
        val row = own.first()
        val apps = unit.startsWith(Shelves.APPS)
        val box = when {
            Shelves.isMark(unit) -> null
            apps -> boxOf(own.map { it.key })
            row.section == HomeSection.NOW_PLAYING -> cells[row.key]?.rect
            else -> contents[row.key]
        } ?: return@mapNotNull null
        val room = if (row.section == HomeSection.CLOCK) margin else if (row.section == HomeSection.APPS) margin * 0.6f else 0f
        Triple(row.section, box.inflate(room), unit)
    }

    /** The room of each shelf, from its name to the next one's, in a column [size] large. */
    fun shelves(size: Size, gap: Float): List<Rect> {
        val tops = listOf(0f) + listOf(Shelves.MIDDLE, Shelves.BOTTOM).map { cells[it]?.rect?.top ?: return emptyList() }
        return tops.mapIndexed { i, top -> Rect(gap, top, size.width - gap, (tops.getOrNull(i + 1) ?: size.height) - gap) }
    }
}

class PanelRow(val section: HomeSection, val key: String, val unit: String)

internal fun around(boxes: List<Rect>) =
    Rect(boxes.minOf { it.left }, boxes.minOf { it.top }, boxes.maxOf { it.right }, boxes.maxOf { it.bottom })

fun Modifier.cell(state: ArrangeState, key: String, wide: Boolean, sideInset: Dp = 0.dp): Modifier = composed {
    val inset = with(androidx.compose.ui.platform.LocalDensity.current) { sideInset.toPx() }
    onGloballyPositioned { state.cell(key, it, wide, inset) }
}

/** Follows the finger while it is held, from wherever the list has put it. */
fun Modifier.lifted(state: ArrangeState, key: String): Modifier = composed {
    val from = state.carried[key] ?: return@composed Modifier
    var slot by remember { mutableStateOf<Offset?>(null) }
    Modifier.zIndex(1f)
        .onPlaced { slot = state.slotOf(it) }
        .offset { slot?.let { (state.heldAt + from - it).round() } ?: androidx.compose.ui.unit.IntOffset.Zero }
        .graphicsLayer { scaleX = 1.04f; scaleY = 1.04f }
}

/** The outline of something that can be dragged. */
fun Modifier.tile(held: Boolean, sideInset: Dp = 0.dp): Modifier = drawBehind {
    val gap = 2.dp.toPx()
    val x = sideInset.toPx() + gap
    val box = Size(size.width - x * 2, size.height)
    val round = CornerRadius(14.dp.toPx())
    drawRoundRect(if (held) Color(0xF02F6F9F) else Color.White.copy(alpha = 0.13f), Offset(x, 0f), box, round)
    drawRoundRect(Color.White.copy(alpha = 0.75f), Offset(x, 0f), box, round, Stroke(1.2.dp.toPx()))
}

/** The text over a background that covers the wallpaper well enough needs no outline of its own. */
@Composable
fun sectionTextStyle(background: SectionBackground?): TextStyle {
    val style = LocalTextStyle.current
    val covered = background != null && background.opacity >= 50 && background.style != PanelStyle.NONE
    return if (covered) style.copy(shadow = null) else style
}

/** The display's size, which is what a wallpaper fills. */
@Composable
fun wholeScreen(): Size {
    val context = LocalContext.current
    return remember(LocalConfiguration.current) {
        val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        Size(bounds.width().toFloat(), bounds.height().toFloat())
    }
}

/** Every section's background; while arranging the shelves too, and an outline round what can be tapped. */
fun Modifier.drawPanels(
    state: ArrangeState, rows: List<PanelRow>, home: NueHome, textColor: Color, arranging: Boolean,
): Modifier = composed {
    val backgrounds = home.settings.backgrounds
    if (backgrounds.isEmpty() && !arranging) return@composed Modifier
    val tints = backgrounds.mapValues { panelTint(it.value.color, textColor) }
    val screen = wholeScreen()
    val selected = MaterialTheme.colorScheme.primary
    drawBehind {
        val dashes = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))
        if (arranging && home.tuning == null) {
            val round = CornerRadius(26.dp.toPx())
            val held = state.carried.keys.mapNotNull { state.cells[it]?.rect }.takeIf { it.isNotEmpty() }?.let { around(it).center }
            state.shelves(size, 6.dp.toPx()).forEach { box ->
                val here = held != null && held.y in box.top..box.bottom
                drawRoundRect(if (here) selected.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f), box.topLeft, box.size, round)
                drawRoundRect(
                    if (here) selected else Color.White.copy(alpha = 0.5f), box.topLeft, box.size, round,
                    Stroke(if (here) 2.5.dp.toPx() else 1.5.dp.toPx(), pathEffect = if (here) null else dashes),
                )
            }
        }
        // The edge of the screen this stands for.
        if (arranging && home.tuning != null) drawRoundRect(Color.White.copy(alpha = 0.6f), cornerRadius = CornerRadius(30.dp.toPx()), style = Stroke(1.5.dp.toPx()))
        state.panels(rows, 12.dp.toPx()).forEach { (section, box, unit) ->
            val room = Rect(minOf(4.dp.toPx(), box.left), box.top, maxOf(size.width - 4.dp.toPx(), box.left), box.bottom)
            val panel = Rect(maxOf(box.left, room.left), box.top, minOf(box.right, room.right), box.bottom)
            // The wallpaper itself stays as large as it is, however small this is drawn.
            backgrounds[section]?.let { drawPanel(it, panel, tints.getValue(section), home.picture, state.origin / state.scale, screen / state.scale) }
            if (arranging && home.tuning != null) {
                val now = home.tuning == unit
                drawRoundRect(
                    if (now) selected else Color.White.copy(alpha = 0.5f), panel.topLeft, panel.size,
                    CornerRadius((backgrounds[section]?.cornersDp ?: 24).dp.toPx()),
                    Stroke(if (now) 3.dp.toPx() else 1.5.dp.toPx(), pathEffect = if (now) null else dashes),
                )
            }
        }
    }
}

/**
 * Draws the home screen smaller, between [top] and [bottom] pixels kept for the controls. As it
 * really is, it is a whole screen high; as shelves, only as high as what is on them.
 */
fun Modifier.shrunk(state: ArrangeState, top: Int, bottom: Int, whole: Boolean): Modifier = layout { measurable, constraints ->
    val height = constraints.maxHeight
    val placed = measurable.measure(constraints.copy(minHeight = if (whole) height else 0, maxHeight = Constraints.Infinity))
    val room = (height - top - bottom).coerceAtLeast(1)
    val scale = minOf(1f, room / placed.height.coerceAtLeast(1).toFloat()).coerceAtLeast(0.35f)
    layout(constraints.maxWidth, height) {
        placed.placeWithLayer(((constraints.maxWidth - placed.width * scale) / 2f).toInt(), top) {
            scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f)
        }
        state.scale = scale
    }
}

/**
 * Picks up what the finger lands on and carries it; a tap picks it to be adjusted.
 *
 * One gesture for the whole column rather than one per tile: moving a tile to the other column
 * makes it anew, which would end a gesture of its own half way. It looks before the tiles do and
 * keeps every touch, so no app or widget answers one meant to arrange it.
 */
fun Modifier.arrange(
    state: ArrangeState, canDrag: Boolean, onTap: (String?) -> Unit,
    onHeld: () -> Unit, onMoved: (Rect) -> Unit, onDropped: () -> Unit, onCancelled: () -> Unit,
): Modifier = composed {
    val tapped by rememberUpdatedState(onTap)
    val held by rememberUpdatedState(onHeld)
    val moved by rememberUpdatedState(onMoved)
    val dropped by rememberUpdatedState(onDropped)
    val cancelled by rememberUpdatedState(onCancelled)
    pointerInput(state, canDrag) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            down.consume()
            val keys = state.grab(down.position)
            var at = down.position
            var past = false
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                at = change.position
                change.consume()
                if ((at - down.position).getDistance() > viewConfiguration.touchSlop) past = true
                if (!change.pressed) {
                    if (!past) tapped(keys.firstOrNull()?.let { state.unitOf[it] })
                    return@awaitEachGesture
                }
                if (past && canDrag && keys.isNotEmpty()) break
            }
            val box = state.boxOf(keys) ?: return@awaitEachGesture
            state.heldAt = box.topLeft + (at - down.position)
            state.carried = keys.associateWith { (state.cells[it]?.rect?.topLeft ?: box.topLeft) - box.topLeft }
            held()
            var finished = false
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    val by = change.positionChange()
                    change.consume()
                    if (!change.pressed) { finished = true; break }
                    state.heldAt += by
                    if (!state.settling) moved(Rect(state.heldAt, box.size))
                }
            } finally {
                state.carried = emptyMap()
                if (finished) dropped() else cancelled()
            }
        }
    }
}

/** On a surface of its own, text has no use for the shadow the home screen gives it over a wallpaper. */
@Composable
fun Unshadowed(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(shadow = null), content = content)
