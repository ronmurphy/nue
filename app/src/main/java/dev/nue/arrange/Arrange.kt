// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.arrange

import android.view.WindowManager
import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.nue.glass.HomeSection
import dev.nue.glass.PanelStyle
import dev.nue.glass.SectionBackground
import dev.nue.glass.drawPanel
import dev.nue.glass.label
import dev.nue.glass.panelTint
import dev.victorialauncher.R
import dev.victorialauncher.ui.home.HomeLayout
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

    var held by mutableStateOf<String?>(null)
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
        handles.keys.retainAll { it in present }
    }

    fun slotOf(at: LayoutCoordinates): Offset? = column?.takeIf { it.isAttached }?.localPositionOf(at, Offset.Zero)

    /** What a finger at [at] would take hold of, and whether that was a handle. */
    fun grab(at: Offset): Pair<String, Boolean>? {
        handles.entries.firstOrNull { it.key in cells && it.value.contains(at) }?.let { return it.key to true }
        return cells.entries.firstOrNull { it.key !in handles && (contents[it.key]?.inflate(24f) ?: it.value.rect).contains(at) }?.let { it.key to false }
    }

    fun settle(scope: CoroutineScope) {
        settling = true
        scope.launch {
            repeat(2) { withFrameNanos { } }
            settling = false
        }
    }

    fun middleOf(keys: List<String>): Float {
        val boxes = keys.mapNotNull { cells[it]?.rect }
        if (boxes.isEmpty()) return 0f
        return origin.y + (boxes.minOf { it.top } + boxes.maxOf { it.bottom }) / 2f
    }

    /** The boxes backgrounds go in: each run of apps together, everything else, a group placed apart too, on its own. */
    fun panels(items: List<Pair<HomeSection, String>>, margin: Float): List<Pair<HomeSection, Rect>> {
        val out = mutableListOf<Pair<HomeSection, Rect>>()
        var run: Rect? = null
        fun close() { run?.let { out += HomeSection.APPS to it.inflate(margin * 0.6f) }; run = null }
        items.forEach { (section, key) ->
            if (key.startsWith(HomeLayout.GROUP_PREFIX)) {
                close()
                contents[key]?.let { out += section to it.inflate(margin * 0.6f) }
            } else if (section == HomeSection.APPS) {
                val box = cells[key]?.rect ?: return@forEach
                run = run?.let { Rect(minOf(it.left, box.left), minOf(it.top, box.top), maxOf(it.right, box.right), maxOf(it.bottom, box.bottom)) } ?: box
            } else {
                close()
                val box = when (section) {
                    HomeSection.NOW_PLAYING -> cells[key]?.rect
                    else -> contents[key]
                } ?: return@forEach
                out += section to if (section == HomeSection.CLOCK) box.inflate(margin) else box
            }
        }
        close()
        return out
    }
}

fun Modifier.cell(state: ArrangeState, key: String, wide: Boolean, sideInset: Dp = 0.dp): Modifier = composed {
    val inset = with(androidx.compose.ui.platform.LocalDensity.current) { sideInset.toPx() }
    onGloballyPositioned { state.cell(key, it, wide, inset) }
}

/** Follows the finger while it is held, from wherever the list has put it. */
fun Modifier.lifted(state: ArrangeState, key: String): Modifier = composed {
    if (state.held != key) return@composed Modifier
    var slot by remember { mutableStateOf<Offset?>(null) }
    Modifier.zIndex(1f)
        .onPlaced { slot = state.slotOf(it) }
        .offset { slot?.let { (state.heldAt - it).round() } ?: androidx.compose.ui.unit.IntOffset.Zero }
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

/** Every section's background, and while arranging an outline round each section. */
fun Modifier.drawPanels(
    state: ArrangeState, items: List<Pair<HomeSection, String>>, home: NueHome, textColor: Color, arranging: Boolean,
): Modifier = composed {
    val backgrounds = home.settings.backgrounds
    if (backgrounds.isEmpty() && !arranging) return@composed Modifier
    val tints = backgrounds.mapValues { panelTint(it.value.color, textColor) }
    val screen = wholeScreen()
    val selected = MaterialTheme.colorScheme.primary
    drawBehind {
        state.panels(items, 12.dp.toPx()).forEach { (section, box) ->
            val room = Rect(minOf(4.dp.toPx(), box.left), box.top, maxOf(size.width - 4.dp.toPx(), box.left), box.bottom)
            val panel = Rect(maxOf(box.left, room.left), box.top, minOf(box.right, room.right), box.bottom)
            backgrounds[section]?.let { drawPanel(it, panel, tints.getValue(section), home.picture, state.origin, screen) }
            if (arranging) {
                val now = home.editing == section
                drawRoundRect(
                    if (now) selected else Color.White.copy(alpha = 0.6f),
                    panel.topLeft, panel.size,
                    CornerRadius((backgrounds[section]?.cornersDp ?: 24).dp.toPx()),
                    Stroke(if (now) 2.5.dp.toPx() else 1.5.dp.toPx(), pathEffect = if (now) null else PathEffect.dashPathEffect(floatArrayOf(18f, 12f))),
                )
            }
        }
    }
}

/**
 * Picks up what the finger lands on and carries it.
 *
 * One gesture for the whole column rather than one per tile: moving a tile to the other column
 * makes it anew, which would end a gesture of its own half way. It looks before the tiles do, and
 * takes the touch only once it has moved, so taps still reach what is under it. With
 * [holdFirst], a list longer than the screen, a plain drag is left to scroll it.
 */
fun Modifier.arrange(
    state: ArrangeState, holdFirst: Boolean,
    onHeld: () -> Unit, onMoved: (String, Rect) -> Unit, onDropped: () -> Unit, onCancelled: () -> Unit,
): Modifier = composed {
    val held by rememberUpdatedState(onHeld)
    val moved by rememberUpdatedState(onMoved)
    val dropped by rememberUpdatedState(onDropped)
    val cancelled by rememberUpdatedState(onCancelled)
    pointerInput(state, holdFirst) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val (key, byHandle) = state.grab(down.position) ?: return@awaitEachGesture
            var at = down.position
            /** False once the finger is up, true once it has gone past the slop. */
            suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.leaves(): Boolean {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return false
                    if (!change.pressed) return false
                    at = change.position
                    if ((at - down.position).getDistance() > viewConfiguration.touchSlop) {
                        if (!holdFirst || byHandle) change.consume()
                        return true
                    }
                }
            }
            if (holdFirst && !byHandle) {
                if (withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { leaves() } != null) return@awaitEachGesture
            } else if (!leaves()) {
                return@awaitEachGesture
            }
            val cell = state.cells[key]?.rect ?: return@awaitEachGesture
            state.heldAt = cell.topLeft + (at - down.position)
            state.held = key
            held()
            var finished = false
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    val by = change.positionChange()
                    change.consume()
                    if (!change.pressed) { finished = true; break }
                    state.heldAt += by
                    if (!state.settling) moved(key, Rect(state.heldAt, cell.size))
                }
            } finally {
                state.held = null
                if (finished) dropped() else cancelled()
            }
        }
    }
}

/** On a surface of its own, text has no use for the shadow the home screen gives it over a wallpaper. */
@Composable
fun Unshadowed(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(shadow = null), content = content)

/** Opens the background of a section, at the end of the line above it. */
@Composable
fun SectionButton(section: HomeSection, selected: Boolean, @StringRes hint: Int?, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hint != null) Text(stringResource(hint), color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        else Spacer(Modifier.weight(1f))
        Surface(
            onClick = onClick, shape = CircleShape,
            color = if (selected) scheme.primary else scheme.surface.copy(alpha = 0.92f),
            contentColor = if (selected) scheme.onPrimary else scheme.onSurface,
        ) {
            Unshadowed {
                Text(
                    stringResource(R.string.nue_background_button, stringResource(section.label)),
                    fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}
