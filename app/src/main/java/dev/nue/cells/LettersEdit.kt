// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.cells

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.victorialauncher.data.EdgeSide
import dev.victorialauncher.ui.applist.ScrubBand
import dev.victorialauncher.ui.applist.ScrubberGeometry
import kotlin.math.roundToInt

private val LEAST = 120.dp

/** Places the letters down the side, on the same small home screen and with the same sliders as everything else. */
@Composable
fun LettersEdit(
    state: CellState, band: ScrubBand, side: EdgeSide, letters: List<Char>, lowest: Float, highest: Float,
    onChange: (ScrubBand) -> Unit, onReset: () -> Unit, onDone: () -> Unit,
) {
    val density = LocalDensity.current
    val least = with(density) { LEAST.toPx() }.coerceAtMost(highest - lowest)
    val spare = (highest - lowest - least).coerceAtLeast(1f)
    val free = (highest - lowest - band.heightPx).coerceAtLeast(0f)
    val height = ((band.heightPx - least) / spare * 100).roundToInt().coerceIn(0, 100)
    val up = if (free < 1f) 50 else ((highest - band.topPx - band.heightPx) / free * 100).roundToInt().coerceIn(0, 100)
    DisposableEffect(state) { state.letters = true; onDispose { state.letters = false } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                do { val event = awaitPointerEvent(); event.changes.forEach { it.consume() } } while (event.changes.any { it.pressed })
            }
        })
        val left = side == EdgeSide.LEFT
        val scale = state.scale
        val inset = (state.area.width * (1 - scale) / 2).roundToInt()
        val top = state.topBar + (band.topPx - state.above) * scale
        val tall = band.heightPx * scale
        val bright = MaterialTheme.colorScheme.primary
        Box(
            Modifier.align(if (left) Alignment.TopStart else Alignment.TopEnd)
                .offset { IntOffset(if (left) inset else -inset, top.roundToInt()) }.width(34.dp)
                .drawBehind {
                    val room = 10.dp.toPx()
                    val box = Size(size.width, tall + room * 2)
                    drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(0f, -room), box, CornerRadius(17.dp.toPx()))
                    drawRoundRect(bright, Offset(0f, -room), box, CornerRadius(17.dp.toPx()), Stroke(2.5.dp.toPx()))
                },
        ) {
            // As large as fits, up to the size they have on the home screen.
            val size = (tall / letters.size.coerceAtLeast(1) * 0.8f).coerceIn(with(density) { 5.dp.toPx() }, with(density) { 13.dp.toPx() })
            letters.forEachIndexed { i, letter ->
                val y = ScrubberGeometry.letterCenterY(i, 0f, tall, letters.size)
                Text(
                    letter.toString(), color = Color.White, fontSize = with(density) { size.toSp() }, lineHeight = with(density) { size.toSp() },
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.width(34.dp).offset { IntOffset(0, (y - size / 2).roundToInt()) },
                )
            }
        }
        CellTopBar(state, {}, onDone, Modifier.align(Alignment.TopCenter).onSizeChanged { state.topBar = it.height }.statusBarsPadding(), hint = false)
        LettersTray(
            height, up,
            onChange = { h, u ->
                val tallNow = if (h != null) least + spare * h / 100f else band.heightPx
                val left0 = (highest - lowest - tallNow).coerceAtLeast(0f)
                onChange(ScrubBand(highest - tallNow - left0 * (u ?: up) / 100f, tallNow))
            },
            onReset, Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp).onSizeChanged { state.tray = it.height }, Modifier.navigationBarsPadding(),
        )
    }
}
