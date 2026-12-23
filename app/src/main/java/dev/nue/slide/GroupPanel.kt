// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nue.arrange.Unshadowed
import dev.nue.arrange.wholeScreen
import dev.nue.glass.PanelStyle
import dev.nue.glass.drawPanel
import dev.nue.glass.panelTint
import dev.nue.glass.textOn
import dev.victorialauncher.R
import dev.victorialauncher.ui.home.NueHome
import dev.victorialauncher.ui.theme.OutlinedText
import kotlin.math.roundToInt

/** Whether an app's name goes under its icon, as in a group's grid, instead of beside it. */
val LocalStacked = compositionLocalOf { false }

/** How large an app is in a group's grid, held or open. */
const val GRID_ICON = 46

/** How much of the screen an open group may fill, so there is always some beside it to tap. */
private const val MOST_OF_SCREEN = 0.85f

/**
 * An open group: the grid a press shows, in the same place and on the same glass, but there to be
 * used. [top] is what goes over its [count] apps, a widget say, and [menu] what ⋮ opens.
 */
@Composable
fun GroupPanel(
    name: String,
    count: Int,
    home: NueHome,
    contentColor: Color,
    menu: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
    top: (@Composable ColumnScope.(Color) -> Unit)?,
    empty: String,
    cell: @Composable (Int, Color) -> Unit,
) {
    val density = LocalDensity.current
    val dp = density.density
    val area = home.slide.area
    var origin by remember { mutableStateOf(Offset.Zero) }
    var spot by remember { mutableStateOf(Offset.Zero) }
    var menuOpen by remember { mutableStateOf(false) }
    val out = remember { Animatable(if (home.panelGrows) 0f else 1f) }
    LaunchedEffect(Unit) { out.animateTo(1f, tween(150)) }
    BackHandler { home.panelPath = home.panelPath.dropLast(1) }

    val look = home.settings.slidePanel
    val ground = if (home.slideHides) contentColor else Color.White
    val ink = if (look.style == PanelStyle.NONE) Color.White else textOn(look, ground)
    val tint = panelTint(look.color, ground)
    val screen = wholeScreen()
    // A widget wants the width even over two apps.
    val width = if (top != null) widgetWidth(area.width, dp) else gridWidth(gridColumns(count, area.width, dp), area.width, dp)
    val columns = if (top != null) widgetColumns(width, dp) else gridColumns(count, area.width, dp)

    Box(
        Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }
            .pointerInput(Unit) { detectTapGestures { home.panelPath = emptyList() } }
            // Nor does the home screen behind move.
            .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume() } },
    ) {
        Column(
            Modifier
                .layout { measurable, constraints ->
                    val placed = measurable.measure(
                        Constraints(width.roundToInt(), width.roundToInt(), 0, (area.height * MOST_OF_SCREEN).roundToInt().coerceAtLeast(1)),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        spot = gridSpot(home.panelAnchor, placed.width.toFloat(), placed.height.toFloat(), area, dp)
                        val at = spot - origin
                        placed.place(at.x.roundToInt(), at.y.roundToInt())
                    }
                }
                .drawBehind {
                    // Out of the group, redrawn at each size: scaled, the glass would slip from the wallpaper.
                    val from = home.panelAnchor - spot
                    fun grown(at: Float, start: Float) = start + (at - start) * out.value
                    val box = Rect(grown(0f, from.x), grown(0f, from.y), grown(size.width, from.x), grown(size.height, from.y))
                    drawPanel(look, box, tint, home.picture, spot, screen)
                }
                .graphicsLayer { alpha = out.value }
                // A tap between two apps is not a tap outside the panel.
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(start = GRID_PAD.dp, end = GRID_PAD.dp, bottom = GRID_PAD.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(GRID_TITLE.dp).padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (home.panelPath.size > 1) IconButton({ home.panelPath = home.panelPath.dropLast(1) }, Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), Modifier.size(20.dp), tint = ink)
                }
                OutlinedText(
                    name, ink, 17.sp, Modifier.weight(1f).padding(horizontal = 8.dp),
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Box {
                    IconButton({ menuOpen = true }, Modifier.size(36.dp)) {
                        Icon(Icons.Filled.MoreVert, stringResource(R.string.nue_group_menu), Modifier.size(22.dp), tint = ink)
                    }
                    Unshadowed { DropdownMenu(menuOpen, { menuOpen = false }) { menu { menuOpen = false } } }
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                top?.invoke(this, ink)
                CompositionLocalProvider(LocalStacked provides true) {
                    for (first in 0 until count step columns) Row {
                        val each = with(density) { ((width - 2 * GRID_PAD * dp) / columns).toDp() }
                        for (i in first until minOf(first + columns, count)) Box(Modifier.width(each)) { cell(i, ink) }
                    }
                }
                if (count == 0 && top == null) OutlinedText(empty, ink, 14.sp, Modifier.padding(8.dp))
            }
        }
    }
}
