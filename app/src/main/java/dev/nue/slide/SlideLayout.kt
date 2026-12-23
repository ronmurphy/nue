// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** How the apps of a group or the pinned corner come out to meet the thumb. */
enum class SlideShape {
    /** A fan while the apps fit in one, a column when there are more. */
    AUTO,
    FAN,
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
    /** From one app to the next, along the column or row. */
    val step: Float,
)

/** More than this and a fan's apps are too far away or too close together. */
const val FAN_MOST = 6
private const val FAN_RADIUS = 118f
private const val FAN_CHORD = 56f
/** With a name under each app. */
private const val FAN_CHORD_NAMED = 80f
private const val COLUMN_FIRST = 62f
private const val COLUMN_STEP = 46f
private const val ROW_FIRST = 68f
private const val ROW_STEP = 60f
private const val ROW_LEAST = 46f
/** From an app's middle to the edge of the screen. */
private const val KEEP_IN = 30f
/** The thumb this close to where it came down has not chosen anything: letting go there is changing your mind. */
private const val STILL = 34f
private const val STRAY = 170f

/** Lays [count] apps out around [anchor] inside [area], [named] with room for names under them; [dp] is the pixels in one. */
fun planSlide(wanted: SlideShape, count: Int, anchor: Offset, area: Rect, dp: Float, named: Boolean = false): SlidePlan {
    val toRight = anchor.x < area.center.x
    val across = if (toRight) area.right - anchor.x else anchor.x - area.left
    val up = anchor.y - area.top >= area.bottom - anchor.y
    val along = if (up) anchor.y - area.top else area.bottom - anchor.y
    val gaps = max(count - 1, 1)
    val rowStep = min(ROW_STEP * dp, (across - (ROW_FIRST + KEEP_IN) * dp) / gaps)
    val shape = when (wanted) {
        SlideShape.ROW -> if (count <= 1 || rowStep >= ROW_LEAST * dp) SlideShape.ROW else SlideShape.COLUMN
        SlideShape.COLUMN -> SlideShape.COLUMN
        else -> if (count <= FAN_MOST) SlideShape.FAN else SlideShape.COLUMN
    }
    val sx = if (toRight) 1f else -1f
    val sy = if (up) -1f else 1f
    return when (shape) {
        SlideShape.ROW -> SlidePlan(
            shape, anchor, List(count) { Offset(anchor.x + sx * (ROW_FIRST * dp + it * rowStep), anchor.y) }, toRight, up, rowStep,
        )
        SlideShape.COLUMN -> {
            val step = min(COLUMN_STEP * dp, (along - (COLUMN_FIRST + KEEP_IN) * dp) / gaps).coerceAtLeast(1f)
            SlidePlan(
                shape, anchor, List(count) { Offset(anchor.x, anchor.y + sy * (COLUMN_FIRST * dp + it * step)) }, toRight, up, step,
            )
        }
        else -> {
            // From straight along the screen to straight up it, or as much of that as few apps need.
            val spread = min(90f, (count - 1) * 30f)
            val each = if (count > 1) spread / (count - 1) else 0f
            val reach = if (count > 1) (if (named) FAN_CHORD_NAMED else FAN_CHORD) / (2f * sin(each / 2f * PI.toFloat() / 180f)) else 0f
            val radius = min(max(FAN_RADIUS, reach) * dp, max(across, FAN_RADIUS * dp * 0.75f) - KEEP_IN * dp)
            SlidePlan(
                shape, anchor,
                List(count) {
                    val angle = (45f + spread / 2f - it * each) * PI.toFloat() / 180f
                    Offset(
                        (anchor.x + sx * radius * cos(angle)).coerceIn(area.left + KEEP_IN * dp, area.right - KEEP_IN * dp),
                        (anchor.y + sy * radius * sin(angle)).coerceIn(area.top + KEEP_IN * dp, area.bottom - KEEP_IN * dp),
                    )
                },
                toRight, up, radius,
            )
        }
    }
}

/** Which app the thumb at [finger] means, or -1. */
fun SlidePlan.pick(finger: Offset, dp: Float): Int {
    if (centers.isEmpty()) return -1
    val moved = finger - anchor
    fun along(way: Float, aside: Float, first: Float): Int =
        if (way < STILL * dp || abs(aside) > STRAY * dp) -1
        else ((way - first * dp) / step).roundToInt().coerceIn(0, centers.lastIndex)
    return when (shape) {
        SlideShape.COLUMN -> along(if (up) -moved.y else moved.y, moved.x, COLUMN_FIRST)
        SlideShape.ROW -> along(if (toRight) moved.x else -moved.x, moved.y, ROW_FIRST)
        else -> {
            val distance = moved.getDistance()
            if (distance < STILL * dp) return -1
            // By direction only, so a short flick and a long reach mean the same app.
            val turn = centers.map { c ->
                val to = c - anchor
                (to.x * moved.x + to.y * moved.y) / (to.getDistance() * distance)
            }
            val best = turn.indices.maxBy { turn[it] }
            if (turn[best] < WITHIN) -1 else best
        }
    }
}

/** The cosine of 35 degrees: pointing further off than that is pointing at none of them. */
private const val WITHIN = 0.82f
