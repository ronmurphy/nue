// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.nue.glass.PanelStyle
import dev.nue.icons.IconColours
import dev.nue.icons.Icons
import dev.victorialauncher.R
import dev.victorialauncher.media.NowPlayingBus
import dev.victorialauncher.ui.common.LocalIconConfig
import dev.victorialauncher.ui.home.LocalNueHome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** What the time line adds to the player's height. */
const val LINE_DP = 34

/** The room the time line takes now: nothing for music, or when it is off. */
@Composable
fun timeLineDp(): Int {
    val nue = LocalNueHome.current.settings
    val playing by NowPlayingBus.state.collectAsState()
    val progress by NowPlayingBus.progress.collectAsState()
    val book = playing?.controller?.packageName in nue.bookApps
    return if (nue.bookLine && book && (progress?.duration ?: 0) > 0) LINE_DP else 0
}

/** The player's buttons in the icon theme, and the theme's color for the time line. */
class PlayerArt(val buttons: Map<String, ImageBitmap>, val color: Color)

val PLAYER_SYMBOLS = listOf("skip_previous", "replay_30", "play_arrow", "pause", "forward_30", "skip_next")

/** The last set painted, so the buttons are there at once when the home screen comes back. */
private var painted: Pair<Any, PlayerArt>? = null

/** Null for buttons as they come: with no icon theme, with an icon pack, or with following switched off. */
@Composable
fun rememberPlayerArt(packageName: String, px: Int): PlayerArt? {
    val config = LocalIconConfig.current
    val spec = config.art?.takeIf { config.pack == null && it.style != Icons.ORIGINAL && LocalNueHome.current.settings.playerLooks } ?: return null
    val context = LocalContext.current.applicationContext
    val key = listOf(spec, packageName, px)
    val art by produceState(painted?.takeIf { it.first == key }?.second, key) {
        value = painted?.takeIf { it.first == key }?.second ?: withContext(Dispatchers.Default) {
            val own = ownIcon(context, packageName)
            PlayerArt(
                PLAYER_SYMBOLS.mapNotNull { name -> Icons.button(context, name, own, px, spec)?.let { name to it.asImageBitmap() } }.toMap(),
                Color(IconColours.resolve(spec, spec.lightWall, own).mark),
            )
        }.also { painted = key to it }
    }
    return art
}

/** The playing app's icon: what "App colours" takes its colors from. */
private fun ownIcon(context: Context, packageName: String): Bitmap =
    runCatching { context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96) }
        .getOrElse { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }

/**
 * How far along the book is. Dragged from where it is, not from under the finger, and deaf to a tap:
 * on a line this thin either would lose the reader's place. [said] changes when [position] jumps.
 */
@Composable
fun TimeLine(position: () -> Long, said: Any?, duration: Long, playing: Boolean, seeks: Boolean, look: PanelStyle, color: Color?, text: Color, modifier: Modifier = Modifier, onSeek: (Long) -> Unit) {
    val owner = LocalLifecycleOwner.current
    val read by rememberUpdatedState(position)
    val seek by rememberUpdatedState(onSeek)
    var shown by remember { mutableLongStateOf(position()) }
    var dragged by remember { mutableStateOf<Long?>(null) }
    // Counts only while it can be seen.
    LaunchedEffect(playing, duration, said) {
        shown = read()
        if (playing) owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { shown = read(); delay(1000) }
        }
    }
    val at = (dragged ?: shown).coerceIn(0, duration)
    val name = stringResource(R.string.nue_book_time)
    val left = stringResource(R.string.nue_book_left, timeText(duration - at))
    val fill = readable(color ?: MaterialTheme.colorScheme.primary, text)
    Column(
        modifier.fillMaxWidth().height(LINE_DP.dp)
            .clearAndSetSemantics {
                contentDescription = name
                stateDescription = "${timeText(at)}, $left"
                progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), 0f..duration.toFloat())
                if (seeks) setProgress { to -> seek(to.toLong().coerceIn(0, duration)); true }
            }
            .then(if (!seeks) Modifier else Modifier.pointerInput(duration) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var to = read().toFloat()
                    val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                    dragged = to.toLong()
                    try {
                        val done = horizontalDrag(start.id) { change ->
                            to = (to + change.positionChange().x / size.width * duration).coerceIn(0f, duration.toFloat())
                            dragged = to.toLong()
                            change.consume()
                        }
                        if (done) { shown = to.toLong(); seek(to.toLong()) }
                    } finally { dragged = null }
                }
            }),
    ) {
        Canvas(Modifier.fillMaxWidth().height(18.dp)) { drawTimeLine(at.toFloat() / duration, look, fill, text, seeks) }
        Row(Modifier.fillMaxWidth().height(16.dp), Arrangement.SpaceBetween) {
            Text(timeText(at), color = text.copy(alpha = 0.8f), fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
            Text(left, color = text.copy(alpha = 0.8f), fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
        }
    }
}

/** A theme's color can be as dark, or as light, as the wallpaper; the text's color never is. */
internal fun readable(color: Color, text: Color): Color {
    val apart = if (text.luminance() > 0.5f) color.luminance() else 1f - color.luminance()
    return if (apart < 0.3f) lerp(color, text, 0.5f) else color
}

private fun DrawScope.drawTimeLine(part: Float, look: PanelStyle, fill: Color, text: Color, handle: Boolean) {
    val y = size.height / 2
    val r = 6.dp.toPx()
    val x = r + (size.width - 2 * r) * part.coerceIn(0f, 1f)
    val thick = when (look) { PanelStyle.AERO -> 8.dp; PanelStyle.LIQUID -> 6.dp; else -> 4.dp }.toPx()
    val top = y - thick / 2
    val round = CornerRadius(thick / 2)
    val whole = Size(size.width, thick)
    val done = Size(x, thick)
    when (look) {
        PanelStyle.AERO -> {
            // A glass tube with the light on its upper half, as on the panel around it.
            drawRoundRect(Color.Black.copy(alpha = 0.28f), Offset(0f, top), whole, round)
            drawRoundRect(Brush.verticalGradient(listOf(lerp(fill, Color.White, 0.55f), fill, lerp(fill, Color.Black, 0.18f)), top, top + thick), Offset(0f, top), done, round)
            drawRoundRect(Color.White.copy(alpha = 0.28f), Offset(0f, top), Size(size.width, thick * 0.45f), round)
            drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(0f, top), whole, round, Stroke(1.dp.toPx()))
            if (handle) {
                drawCircle(Color.Black.copy(alpha = 0.25f), r + 1.dp.toPx(), Offset(x, y + 1.dp.toPx()))
                drawCircle(Brush.radialGradient(listOf(Color.White, lerp(fill, Color.White, 0.3f), fill), Offset(x - r * 0.3f, y - r * 0.45f), r * 1.7f), r, Offset(x, y))
                drawCircle(Color.White.copy(alpha = 0.85f), r, Offset(x, y), style = Stroke(1.dp.toPx()))
            }
        }
        PanelStyle.LIQUID -> {
            drawRoundRect(text.copy(alpha = 0.2f), Offset(0f, top), whole, round)
            drawRoundRect(fill.copy(alpha = 0.85f), Offset(0f, top), done, round)
            drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(0f, top), whole, round, Stroke(0.8f.dp.toPx()))
            if (handle) {
                // A drop: clear in the middle, brighter towards the light and the rim.
                drawCircle(lerp(fill, Color.White, 0.55f).copy(alpha = 0.75f), r * 1.15f, Offset(x, y))
                drawCircle(Brush.linearGradient(listOf(Color.White, Color.White.copy(alpha = 0.25f)), Offset(x - r, y - r), Offset(x + r, y + r)), r * 1.15f, Offset(x, y), style = Stroke(1.4f.dp.toPx()))
            }
        }
        else -> {
            drawRoundRect(text.copy(alpha = 0.25f), Offset(0f, top), whole, round)
            if (look == PanelStyle.SOFT) drawContext.canvas.nativeCanvas.drawRoundRect(
                0f, top - thick / 2, x, top + thick * 1.5f, thick, thick,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = fill.copy(alpha = 0.6f).toArgb(); maskFilter = BlurMaskFilter(4.dp.toPx(), BlurMaskFilter.Blur.NORMAL) },
            )
            drawRoundRect(fill, Offset(0f, top), done, round)
            if (handle) drawCircle(fill, r, Offset(x, y))
        }
    }
}
