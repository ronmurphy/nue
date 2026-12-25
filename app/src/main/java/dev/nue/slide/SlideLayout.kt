// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** How the apps of a group or the pinned corner come out to meet the thumb. */
enum class SlideShape {
    /** For the pinned corner a fan while the apps fit in one, for a group a grid. */
    AUTO,
    /** Around the thumb, in two rings when there are more than a few. */
    FAN,
    /** Rows of apps with their names, in a panel. */
    GRID,
    /** A shelf whose apps swell as the thumb goes by. */
    DOCK,
    COLUMN,
    ROW,
    /** Not at all: pressing a group only opens its menu. */
    OFF,
}

/** Where each app goes, first one first. All in pixels of the window. */
data class SlidePlan(
    val shape: SlideShape,
    val anchor: Offset,
    val centers: List<Offset>,
    /** Which way is into the screen, for the names and for the bulge of the column. */
    val toRight: Boolean,
    val up: Boolean,
    /** From one app to the next, along the column, row or dock, or across the grid. */
    val step: Float,
    /** What the apps lie on, and whether that is a circle. */
    val panel: Rect? = null,
    val round: Boolean = false,
    /** How many of a fan's apps are in the ring nearer the thumb, when there are two. */
    val inner: Int = 0,
    /** From one row of the grid to the next. */
    val rowStep: Float = 0f,
)

/** More than this and one ring's apps are too far away or too close together. */
const val RING_MOST = 6
/** More than this and two rings are full. */
const val FAN_MOST = 11
private const val INNER = 4
private const val FAN_RADIUS = 118f
private const val FAN_CHORD = 56f
/** With a name under each app. */
private const val FAN_CHORD_NAMED = 80f
private const val RING_NEAR = 112f
private const val RING_FAR = 205f
private const val RING_NEAR_NAMED = 128f
private const val RING_FAR_NAMED = 240f
/** Two rings closer to the thumb than this have their apps on top of each other. */
private const val RING_LEAST = 176f
/** From the outermost apps to the edge of the circle they lie on. */
private const val CIRCLE_PAST = 50f
private const val COLUMN_FIRST = 62f
private const val COLUMN_STEP = 46f
private const val ROW_FIRST = 68f
private const val ROW_STEP = 60f
private const val ROW_LEAST = 46f
private const val SHELF_HALF = 32f
const val CELL_WIDTH = 78f
const val CELL_HEIGHT = 82f
const val GRID_TITLE = 40f
const val GRID_PAD = 10f
/** From the thumb to the panel, so the hand does not start on it. */
private const val GRID_CLEAR = 36f
private const val DOCK_CLEAR = 76f
private const val DOCK_STEP = 60f
private const val DOCK_LEAST = 34f
/** From a panel to the edge of the screen. */
private const val MARGIN = 10f
/** From an app's middle to the edge of the screen. */
private const val WIDEST = 520f
private const val KEEP_IN = 30f
/** The thumb this close to where it came down has not chosen anything: letting go there is changing your mind. */
private const val STILL = 34f
private const val STRAY = 170f

/**
 * Lays [count] apps out around [anchor] inside [area], [named] with room for names under them;
 * [dp] is the pixels in one. In a [corner], the circle under a fan is around the thumb itself.
 * With a [split], that many of a fan's apps have the near ring to themselves.
 */
fun planSlide(
    wanted: SlideShape, count: Int, anchor: Offset, area: Rect, dp: Float, named: Boolean = false, corner: Boolean = false,
    split: Int = 0,
): SlidePlan {
    val toRight = anchor.x < area.center.x
    val across = if (toRight) area.right - anchor.x else anchor.x - area.left
    val up = anchor.y - area.top >= area.bottom - anchor.y
    val along = if (up) anchor.y - area.top else area.bottom - anchor.y
    val gaps = max(count - 1, 1)
    val rowStep = min(ROW_STEP * dp, (across - (ROW_FIRST + KEEP_IN) * dp) / gaps)
    val dockStep = min(DOCK_STEP * dp, (area.width - 2 * (MARGIN + SHELF_HALF) * dp) / gaps)
    val fits = (split == 0 && count <= RING_MOST) || (count <= FAN_MOST && (split == 0 || count - split <= FAN_MOST - INNER) && min(across, along) >= (RING_LEAST + KEEP_IN) * dp)
    val shape = when (wanted) {
        SlideShape.ROW -> if (count <= 1 || rowStep >= ROW_LEAST * dp) SlideShape.ROW else SlideShape.COLUMN
        SlideShape.COLUMN -> SlideShape.COLUMN
        SlideShape.DOCK -> if (dockStep >= DOCK_LEAST * dp) SlideShape.DOCK else SlideShape.GRID
        SlideShape.GRID -> SlideShape.GRID
        else -> if (fits) SlideShape.FAN else SlideShape.GRID
    }
    val sx = if (toRight) 1f else -1f
    val sy = if (up) -1f else 1f
    return when (shape) {
        SlideShape.ROW -> {
            val centers = List(count) { Offset(anchor.x + sx * (ROW_FIRST * dp + it * rowStep), anchor.y) }
            SlidePlan(shape, anchor, centers, toRight, up, rowStep, shelf(centers, area, dp))
        }
        SlideShape.COLUMN -> {
            val step = min(COLUMN_STEP * dp, (along - (COLUMN_FIRST + KEEP_IN) * dp) / gaps).coerceAtLeast(1f)
            SlidePlan(
                shape, anchor, List(count) { Offset(anchor.x, anchor.y + sy * (COLUMN_FIRST * dp + it * step)) }, toRight, up, step,
            )
        }
        SlideShape.DOCK -> {
            val half = (gaps * dockStep).let { if (count > 1) it / 2f else 0f }
            val reach = half + (MARGIN + SHELF_HALF) * dp
            val middle = if (area.width <= 2 * reach) area.center.x else anchor.x.coerceIn(area.left + reach, area.right - reach)
            val y = (anchor.y + sy * DOCK_CLEAR * dp).coerceIn(area.top + SHELF_HALF * dp, area.bottom - SHELF_HALF * dp)
            val centers = List(count) { Offset(middle - half + it * dockStep, y) }
            SlidePlan(shape, anchor, centers, toRight, up, dockStep, shelf(centers, area, dp))
        }
        SlideShape.GRID -> grid(count, anchor, area, dp, toRight, up)
        else -> fan(count, anchor, area, dp, named, corner, toRight, up, across, split)
    }
}

private fun shelf(centers: List<Offset>, area: Rect, dp: Float) = Rect(
    max(area.left, centers.minOf { it.x } - SHELF_HALF * dp), centers.first().y - SHELF_HALF * dp,
    min(area.right, centers.maxOf { it.x } + SHELF_HALF * dp), centers.first().y + SHELF_HALF * dp,
)

private fun gridRoom(across: Float, dp: Float) = across - 2 * (MARGIN + GRID_PAD) * dp

private fun mostColumns(across: Float, dp: Float) = max((gridRoom(across, dp) / (CELL_WIDTH * 0.8f * dp)).toInt(), 1)

/** How many apps go side by side in a grid of [count] on a screen [across] pixels wide. */
fun gridColumns(count: Int, across: Float, dp: Float): Int = min(
    when {
        // One alone would leave no room for the group's name.
        count <= 4 -> max(count, 2)
        count <= 6 || count == 9 -> 3
        else -> 4
    },
    mostColumns(across, dp),
)

fun gridWidth(columns: Int, across: Float, dp: Float): Float =
    columns * min(CELL_WIDTH * dp, gridRoom(across, dp) / columns) + 2 * GRID_PAD * dp

/** A panel with widgets in it has the screen's width, up to what a large phone has. */
fun widgetWidth(across: Float, dp: Float): Float = min(across - 2 * MARGIN * dp, WIDEST * dp)

fun widgetColumns(width: Float, dp: Float): Int = ((width - 2 * GRID_PAD * dp) / (CELL_WIDTH * dp)).toInt().coerceIn(2, 6)

/** Where a panel of this size goes for a thumb at [anchor]: above it or below, where there is more room. */
fun gridSpot(anchor: Offset, width: Float, height: Float, area: Rect, dp: Float): Offset {
    val up = anchor.y - area.top >= area.bottom - anchor.y
    val margin = MARGIN * dp
    val top = if (up) anchor.y - GRID_CLEAR * dp - height else anchor.y + GRID_CLEAR * dp
    // Too large for the screen, it starts at its edge.
    return Offset(
        (anchor.x - width / 2f).coerceIn(area.left + margin, max(area.right - margin - width, area.left + margin)),
        top.coerceIn(area.top + margin, max(area.bottom - margin - height, area.top + margin)),
    )
}

private fun grid(count: Int, anchor: Offset, area: Rect, dp: Float, toRight: Boolean, up: Boolean): SlidePlan {
    val wide = gridRoom(area.width, dp)
    val tall = area.height - (2 * MARGIN + GRID_PAD + GRID_TITLE) * dp
    var columns = gridColumns(count, area.width, dp)
    val most = mostColumns(area.width, dp)
    fun rows() = (count + columns - 1) / columns
    while (columns < most && rows() * CELL_HEIGHT * dp > tall) columns++
    val cell = min(CELL_WIDTH * dp, wide / columns)
    val high = min(CELL_HEIGHT * dp, tall / rows())
    val width = gridWidth(columns, area.width, dp)
    val height = rows() * high + (GRID_TITLE + GRID_PAD) * dp
    val (left, top) = gridSpot(anchor, width, height, area, dp)
    val centers = List(count) {
        Offset(left + GRID_PAD * dp + (it % columns + 0.5f) * cell, top + GRID_TITLE * dp + (it / columns + 0.5f) * high)
    }
    return SlidePlan(SlideShape.GRID, anchor, centers, toRight, up, cell, Rect(left, top, left + width, top + height), rowStep = high)
}

private fun fan(
    count: Int, anchor: Offset, area: Rect, dp: Float, named: Boolean, corner: Boolean, toRight: Boolean, up: Boolean, across: Float, split: Int,
): SlidePlan {
    val sx = if (toRight) 1f else -1f
    val sy = if (up) -1f else 1f
    val room = max(across, FAN_RADIUS * dp * 0.75f) - KEEP_IN * dp
    fun ring(n: Int, radius: Float, spread: Float) = List(n) {
        val each = if (n > 1) spread / (n - 1) else 0f
        val angle = (45f + spread / 2f - it * each) * PI.toFloat() / 180f
        Offset(
            (anchor.x + sx * radius * cos(angle)).coerceIn(area.left + KEEP_IN * dp, area.right - KEEP_IN * dp),
            (anchor.y + sy * radius * sin(angle)).coerceIn(area.top + KEEP_IN * dp, area.bottom - KEEP_IN * dp),
        )
    }
    val inner = if (split > 0) split else if (count > RING_MOST) INNER else 0
    val radius: Float
    val centers: List<Offset>
    if (inner > 0) {
        val limit = if (up) anchor.y - area.top else area.bottom - anchor.y
        radius = min((if (named) RING_FAR_NAMED else RING_FAR) * dp, min(room, limit - KEEP_IN * dp))
        val near = min((if (named) RING_NEAR_NAMED else RING_NEAR) * dp, radius * 0.56f)
        // A few stay together in the middle instead of at the two ends.
        fun spread(n: Int) = if (split > 0) min(90f, (n - 1) * 30f) else 90f
        centers = ring(inner, near, spread(inner)) + ring(count - inner, radius, spread(count - inner))
    } else {
        // From straight along the screen to straight up it, or as much of that as few apps need.
        val spread = min(90f, (count - 1) * 30f)
        val reach = if (count > 1) (if (named) FAN_CHORD_NAMED else FAN_CHORD) / (2f * sin(spread / (count - 1) / 2f * PI.toFloat() / 180f)) else 0f
        radius = min(max(FAN_RADIUS, reach) * dp, room)
        centers = ring(count, radius, spread)
    }
    // Around the thumb in a corner, where three quarters of it are off the screen; else only around the apps.
    val middle = if (corner) anchor else anchor + Offset(sx, sy) * (radius / 2f)
    val around = centers.maxOf { (it - middle).getDistance() } + CIRCLE_PAST * dp
    return SlidePlan(SlideShape.FAN, anchor, centers, toRight, up, radius, Rect(middle, around), round = true, inner = inner)
}

/** How far from the thumb the near ring ends and the far one begins, when there are two. */
val SlidePlan.between: Float
    get() = if (inner == 0) 0f
    else (centers.take(inner).maxOf { (it - anchor).getDistance() } + centers.drop(inner).minOf { (it - anchor).getDistance() }) / 2f

/** Which app the thumb at [finger] means, or -1. */
fun SlidePlan.pick(finger: Offset, dp: Float): Int {
    if (centers.isEmpty()) return -1
    val moved = finger - anchor
    fun along(way: Float, aside: Float, first: Float): Int =
        if (way < STILL * dp || abs(aside) > STRAY * dp) -1
        else ((way - first * dp) / step).roundToInt().coerceIn(0, centers.lastIndex)
    if (shape != SlideShape.COLUMN && shape != SlideShape.ROW && moved.getDistance() < STILL * dp) return -1
    return when (shape) {
        SlideShape.COLUMN -> along(if (up) -moved.y else moved.y, moved.x, COLUMN_FIRST)
        SlideShape.ROW -> along(if (toRight) moved.x else -moved.x, moved.y, ROW_FIRST)
        // By how far along the shelf only: the thumb may stay below it, where it covers nothing.
        SlideShape.DOCK -> {
            val shelf = centers.first()
            if (abs(finger.y - shelf.y) > STRAY * dp) -1
            else ((finger.x - shelf.x) / step).roundToInt().coerceIn(0, centers.lastIndex)
        }
        SlideShape.GRID -> centers.indexOfFirst { abs(finger.x - it.x) <= step / 2f && abs(finger.y - it.y) <= rowStep / 2f }
        else -> {
            val distance = moved.getDistance()
            // By direction only, so a short flick and a long reach mean the same app. Only with two
            // rings does it matter how far.
            val far = inner > 0 && distance > between
            val ring = if (inner == 0) centers.indices else if (far) inner..centers.lastIndex else 0 until inner
            fun turn(i: Int): Float {
                val to = centers[i] - anchor
                return (to.x * moved.x + to.y * moved.y) / (to.getDistance() * distance)
            }
            val best = ring.maxBy { turn(it) }
            if (turn(best) < WITHIN) -1 else best
        }
    }
}

/** The cosine of 35 degrees: pointing further off than that is pointing at none of them. */
private const val WITHIN = 0.82f

/** One of the dock's apps while the thumb is over it: its middle, and how many times its size. */
data class Swell(val x: Float, val scale: Float)

/** How much larger than the others the app right at the thumb gets. */
const val DOCK_SWELL = 0.75f

/**
 * The dock with the thumb at [x]: the nearer an app, the larger, and the others make room. [amount]
 * goes from 0, at rest, to 1. [size] is an app at rest, and none leaves [left] to [right].
 */
fun SlidePlan.swell(x: Float, amount: Float, size: Float, left: Float, right: Float): List<Swell> {
    val at = x.coerceIn(centers.first().x, centers.last().x)
    val scales = centers.map { c ->
        val off = (c.x - at) / step
        1f + DOCK_SWELL * amount * exp(-off * off / 1.4f)
    }
    // Each takes as much more room as it has grown; what is under the thumb stays under it.
    val more = scales.map { (it - 1f) * size }
    val near = centers.indices.minBy { abs(centers[it].x - at) }
    val xs = centers.indices.map { i ->
        val pushed = if (i == near) 0f else {
            val between = if (i > near) (near + 1 until i) else (i + 1 until near)
            (between.sumOf { more[it].toDouble() }.toFloat() + (more[i] + more[near]) / 2f) * if (i > near) 1f else -1f
        }
        centers[i].x + pushed
    }
    val first = xs.first() - size * scales.first() / 2f
    val last = xs.last() + size * scales.last() / 2f
    val room = right - left
    // Too wide for the screen, they close up again; else the whole of it only moves over.
    val squeeze = if (last - first > room) (room - size * (scales.first() + scales.last()) / 2f) / (xs.last() - xs.first()).coerceAtLeast(1f) else 1f
    val start = if (squeeze < 1f) left + size * scales.first() / 2f else xs.first() + max(left - first, 0f) - max(last - right, 0f)
    return xs.mapIndexed { i, it -> Swell(start + (it - xs.first()) * squeeze, scales[i]) }
}
