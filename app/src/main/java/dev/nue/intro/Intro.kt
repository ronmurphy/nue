// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.intro

import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nue.arrange.Unshadowed
import dev.nue.cells.CellState
import dev.nue.cells.Cells
import dev.nue.cells.brightAccent
import dev.nue.popup.WholeScreenDialog
import dev.victorialauncher.R
import dev.victorialauncher.VictoriaApp
import dev.victorialauncher.ui.home.LocalNueHome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

enum class IntroStep(@StringRes val title: Int, @StringRes val about: Int) {
    LETTERS(R.string.nue_intro_letters, R.string.nue_intro_letters_about),
    MENU(R.string.nue_intro_menu, R.string.nue_intro_menu_about),
    MOVE(R.string.nue_intro_move, R.string.nue_intro_move_about),
    DONE(R.string.nue_intro_done, R.string.nue_intro_done_about),
}

/** Where someone is in the intro. Not kept with a screen: Android may start that over half way. */
object Intro {
    /** Asked for in the settings, where there is a home screen already. */
    var choosing by mutableStateOf(false)
    var step by mutableStateOf<IntroStep?>(null)
        private set
    /** A start is on its way to a home screen that is there already, one setting after another. */
    var placing by mutableStateOf(false)
        internal set
    private var start: Start? = null
    /** Something was moved, so Edit layout can go on to its next trick. */
    internal var moved by mutableStateOf(false)

    fun begin(with: Start?) { start = with; moved = false; step = IntroStep.LETTERS }
    fun end() { step = null }
    fun next() { step = after(step, start) }
    internal fun passed(which: IntroStep) { if (step == which) next() }
    fun menuOpened() = passed(IntroStep.MENU)

    /** With nothing on the home screen there is nothing to move. */
    internal fun steps(start: Start?) = IntroStep.entries.filter { it != IntroStep.MOVE || start != Start.EMPTY }
    internal fun after(step: IntroStep?, start: Start?): IntroStep? = steps(start).let { all -> all.getOrNull(all.indexOf(step ?: return null) + 1) }
    internal val here get() = steps(start).indexOf(step)
    internal val count get() = steps(start).size
    internal val wantsWidget get() = start == Start.WIDGETS

    /** What the line at the top of Edit layout says meanwhile, or null for what it always says. */
    @StringRes
    internal fun editHint(state: CellState): Int? =
        if (step != IntroStep.MOVE || state.selected != null) null else if (moved) R.string.nue_intro_divide_hint else R.string.nue_intro_move_hint
}

/** The question a new home screen begins with, and then what to try on it. */
@Composable
fun IntroOnHome(first: Boolean, onSeen: () -> Unit, listOpen: Boolean, editing: Boolean) {
    if (first || Intro.choosing) Chooser(first) { if (first) onSeen(); Intro.choosing = false }
    val step = Intro.step ?: return
    val home = LocalNueHome.current
    var tried by remember(step) { mutableStateOf(false) }
    LaunchedEffect(step, listOpen, editing) {
        val now = if (step == IntroStep.LETTERS) listOpen else step == IntroStep.MOVE && editing
        if (now) tried = true else if (tried) Intro.next()
    }
    if (editing) {
        val before = remember { home.settings.cells }
        val places = home.settings.cells?.list?.map { it.items }
        // The first cells are only made once Edit layout is there; that is not moving anything.
        LaunchedEffect(places) { if (before != null && places != before.list.map { it.items }) Intro.moved = true }
    }
    if (listOpen || editing || first || Intro.choosing) return
    Coach(step)
}

@Composable
private fun Coach(step: IntroStep) = Unshadowed {
    val home = LocalNueHome.current
    val letters = home.lettersAt
    val accent = brightAccent()
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        val wide = constraints.maxWidth.toFloat()
        val high = constraints.maxHeight.toFloat()
        val path = when (step) {
            IntroStep.LETTERS -> letters?.let { Offset(it.center.x, it.top + it.height * 0.2f) to Offset(it.center.x, it.top + it.height * 0.8f) }
            IntroStep.MENU, IntroStep.MOVE -> with(androidx.compose.ui.platform.LocalDensity.current) {
                emptySpot(home.parts().map { it.box }, wide, high * 0.12f, high * 0.66f, 36.dp.toPx())
            }?.let { it to it }
            IntroStep.DONE -> null
        }
        if (path != null) Finger(path.first - origin, path.second - origin, accent)
        val left = letters != null && letters.left < wide / 2
        // Clear of the letters, or it would lie on what it asks to be touched, and of the star.
        fun side(isLeft: Boolean) = if (home.showsPins && home.settings.pinsLeft == isLeft) 74.dp else if (letters != null && left == isLeft) 52.dp else 16.dp
        Surface(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = side(true), end = side(false), bottom = 16.dp).widthIn(max = 480.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 1f), contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp)) {
                Column(Modifier.padding(end = 8.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    val title = if (step == IntroStep.LETTERS && letters == null) R.string.nue_intro_letters_hidden else step.title
                    Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                    if (step == IntroStep.DONE && Intro.wantsWidget) Text(stringResource(R.string.nue_intro_done_widgets), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(step.about), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dots(Intro.here, Intro.count, Modifier.weight(1f))
                    if (step == IntroStep.DONE) TextButton({ Intro.end() }) { Text(stringResource(R.string.action_done)) }
                    else {
                        TextButton({ Intro.end() }) { Text(stringResource(R.string.nue_intro_skip)) }
                        // Not everyone can make every gesture.
                        TextButton({ Intro.next() }) { Text(stringResource(R.string.nue_intro_next)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Dots(at: Int, count: Int, modifier: Modifier) {
    val said = stringResource(R.string.nue_intro_step, at + 1, count)
    val scheme = MaterialTheme.colorScheme
    Row(modifier.semantics { contentDescription = said }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            Box(Modifier.size(if (i == at) 18.dp else 7.dp, 7.dp).background(if (i == at) scheme.primary else scheme.onSurface.copy(alpha = 0.3f), CircleShape))
        }
    }
}

/** Where to put a finger: sliding from [from] to [to], or held where the two are one. It takes no touches. */
@Composable
private fun Finger(from: Offset, to: Offset, color: Color) {
    val along by rememberInfiniteTransition(label = "finger").animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "along")
    Canvas(Modifier.fillMaxSize()) {
        val held = from == to
        val at = if (held) from else from + (to - from) * (along / 0.85f).coerceAtMost(1f)
        val fade = if (along < 0.85f) 1f else (1f - along) / 0.15f
        val base = 20.dp.toPx()
        if (held) drawCircle(color.copy(alpha = 0.35f * fade), base * (1f + along * 0.9f), at)
        drawCircle(color.copy(alpha = 0.4f * if (held) 1f else fade), base, at)
        drawCircle(color.copy(alpha = if (held) 1f else fade), base, at, style = Stroke(2.5.dp.toPx()))
    }
}

@Composable
private fun Chooser(first: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as VictoriaApp
    val home = LocalNueHome.current
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf(if (first) Start.LIST else null) }
    var busy by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val name = chosen?.let { stringResource(it.title) }.orEmpty()
    fun use() {
        val start = chosen
        if (start == null) { onClose(); Intro.begin(null); return }
        if (busy) return
        busy = true
        scope.launch {
            // A phone just switched on may still be reading which apps it has.
            val apps = withTimeoutOrNull(4000) { snapshotFlow { home.apps }.first { it.isNotEmpty() } }.orEmpty()
            val keys = withContext(Dispatchers.Default) { usualApps(context, apps.values) }.take(start.apps)
            Intro.placing = true
            try {
                app.prefs.applyStart(start, keys, if (first) null else UUID.randomUUID().toString() to name)
                val cells = start.cells(keys)
                withTimeoutOrNull(2000) { snapshotFlow { home.settings.cells }.first { it == cells } }
                // What is on it comes by a way of its own, and a moment later.
                delay(400)
            } finally { Intro.placing = false }
            Intro.begin(start)
            onClose()
        }
    }
    WholeScreenDialog(onClose, darkIcons = scheme.surface.luminance() > 0.5f) {
        Surface(Modifier.fillMaxSize(), color = scheme.surface.copy(alpha = 1f)) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.weight(1f).widthIn(max = 520.dp).verticalScroll(rememberScrollState()).selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.nue_intro_title), Modifier.padding(top = 20.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.nue_intro_ask), style = MaterialTheme.typography.bodyLarge)
                    if (!first) {
                        Text(stringResource(R.string.nue_intro_ask_again), style = MaterialTheme.typography.bodyMedium)
                        Option(chosen == null, stringResource(R.string.nue_intro_keep), stringResource(R.string.nue_intro_keep_about), null) { chosen = null }
                    }
                    Start.entries.forEach { start -> Option(chosen == start, stringResource(start.title), stringResource(start.about), start) { chosen = start } }
                    Spacer(Modifier.height(4.dp))
                }
                Row(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClose) { Text(stringResource(R.string.nue_intro_skip)) }
                    Spacer(Modifier.weight(1f))
                    Button(::use, enabled = !busy) { Text(stringResource(if (chosen == null) R.string.nue_intro_next else R.string.nue_intro_use)) }
                }
            }
        }
    }
}

@Composable
private fun Option(chosen: Boolean, title: String, about: String, start: Start?, onChoose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp), color = if (chosen) scheme.primaryContainer else scheme.surfaceVariant.copy(alpha = 0.5f),
        border = if (chosen) BorderStroke(2.dp, scheme.primary) else null, modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton, onClick = onChoose).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (start != null) Sketch(start)
            Column(Modifier.padding(start = if (start != null) 16.dp else 6.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(about, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** The start as it will be, from the same cells. */
@Composable
private fun Sketch(start: Start) {
    val accent = brightAccent()
    Canvas(Modifier.size(56.dp, 100.dp).clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(Color(0xFF3B5266), Color(0xFF1B2732))))) {
        val gap = 6.dp.toPx()
        val round = CornerRadius(2.dp.toPx())
        val cells = start.cells(List(start.apps) { "$it" })
        cells.list.forEach { cell ->
            val top = size.height * cell.top / Cells.FULL
            val high = size.height * cell.height / Cells.FULL
            val center = cell.style.align == dev.nue.cells.CellAlign.CENTER
            if (Cells.CLOCK in cell.items) {
                val clock = Size(size.width * 0.5f, 8.dp.toPx())
                drawRoundRect(Color.White, Offset(if (center) (size.width - clock.width) / 2 else gap, top + (high - clock.height) / 2), clock, round)
            } else if (cell.items.isEmpty()) {
                drawRoundRect(
                    Color.White.copy(alpha = 0.7f), Offset(gap, top + gap / 2), Size(size.width - gap * 2, high - gap), CornerRadius(5.dp.toPx()),
                    style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))),
                )
            } else {
                val columns = cell.style.columns ?: 1
                val icon = 7.dp.toPx()
                val rows = (cell.items.size + columns - 1) / columns
                val line = icon + 3.dp.toPx()
                val from = top + (high - rows * line) * cell.style.down / 1000f
                val step = if (center) icon * 1.7f else (size.width - gap * 2) / columns
                val side = if (center) (size.width - step * columns + step - icon) / 2 else gap
                repeat(cell.items.size) { i ->
                    val at = Offset(side + step * (i % columns), from + line * (i / columns))
                    drawRoundRect(accent, at, Size(icon, icon), round)
                    if (start.labels) drawRoundRect(Color.White.copy(alpha = 0.6f), at + Offset(icon * 1.4f, icon * 0.3f), Size(step - icon * 1.9f, icon * 0.4f), round)
                }
            }
        }
    }
}
