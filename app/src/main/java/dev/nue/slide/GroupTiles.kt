// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import dev.victorialauncher.ui.home.LocalNueHome
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WidthFull
import androidx.compose.material.icons.filled.WidthNormal
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.nue.arrange.Unshadowed
import dev.nue.player.playerExtraDp
import dev.victorialauncher.R
import dev.victorialauncher.data.Folder
import dev.victorialauncher.data.HomeAlignment
import dev.victorialauncher.media.NowPlayingWidget
import dev.victorialauncher.media.openNowPlayingApp
import dev.victorialauncher.ui.common.TouchAnchoredMenu
import dev.victorialauncher.ui.common.recordTouchPosition
import dev.victorialauncher.ui.home.HEIGHT_STEP_DP
import dev.victorialauncher.ui.home.StepperRow
import dev.victorialauncher.widget.WidgetPage
import dev.victorialauncher.widget.WidgetSlotActions

/** Narrower than this, two halves would each be too small to use. */
private const val ROOM_FOR_TWO = 280
private const val PLAYER_HEIGHT = 72
/** Alone on its line in half the width, the player has its buttons under the song. */
private const val PLAYER_TALL = 112

/** A group's widgets and music player, each on a line of its own or two halves side by side. */
@Composable
fun GroupTiles(group: Folder, actions: WidgetSlotActions, color: Color, alignment: HomeAlignment, modifier: Modifier = Modifier) {
    val home = LocalNueHome.current
    val sizing = home.sizing == group.id
    // Followed here while they change, and stored when done, or when the group is closed.
    val live = remember { mutableStateMapOf<Int, Int>() }
    val heights = group.widgets.associate { it.id to (live[it.id] ?: it.heightDp) }
    val store by rememberUpdatedState {
        val now = live.toMap()
        if (now.isNotEmpty()) actions.onArrangeFolder(group.id) { g -> g.copy(widgets = g.widgets.map { w -> now[w.id]?.let { w.copy(heightDp = it) } ?: w }) }
        if (home.sizing == group.id) home.sizing = null
    }
    DisposableEffect(group.id) { onDispose { store() } }
    val order = group.tiles

    BoxWithConstraints(modifier.fillMaxWidth().padding(bottom = 4.dp)) {
    // Unfolded on the home screen there is not always the room for two.
    val roomy = maxWidth >= ROOM_FOR_TWO.dp
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (if (roomy) group.tileRows else order.map { listOf(it) }).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tile ->
                    key(tile) {
                        val height = heights[tile]
                            ?: if (roomy && group.playerHalf) (row.mapNotNull { heights[it] }.maxOrNull() ?: PLAYER_TALL).coerceAtLeast(PLAYER_TALL) else PLAYER_HEIGHT
                        Tile(
                            group, tile, height, order, row, roomy, actions, color, alignment, Modifier.weight(1f),
                            onHeight = { home.sizing = group.id },
                        )
                    }
                }
                if (roomy && row.size == 1 && group.isHalf(row[0])) Spacer(Modifier.weight(1f))
            }
            // Under the line, where it has the room a half would not give it.
            if (sizing) row.forEachIndexed { i, tile ->
                val half = group.isHalf(tile)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val label = if (row.size == 1) R.string.nue_tile_height else if (i == 0) R.string.nue_tile_height_left else R.string.nue_tile_height_right
                    if (tile == PLAYER) Spacer(Modifier.weight(1f)) else StepperRow(
                        label = stringResource(label), value = heights[tile] ?: 0, range = 80..900, step = HEIGHT_STEP_DP,
                        onChange = { live[tile] = it }, contentColor = color, modifier = Modifier.weight(1f),
                    )
                    if (roomy) TextButton({ actions.onArrangeFolder(group.id) { it.withHalf(tile, !half) } }) {
                        Text(stringResource(if (half) R.string.nue_tile_full else R.string.nue_tile_half), color = color)
                    }
                }
            }
        }
        if (sizing) TextButton({ store() }, Modifier.align(Alignment.End)) { Text(stringResource(R.string.action_done), color = color) }
    }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(
    group: Folder, tile: Int, height: Int, order: List<Int>, row: List<Int>, roomy: Boolean, actions: WidgetSlotActions, color: Color,
    alignment: HomeAlignment, modifier: Modifier, onHeight: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var at by remember { mutableStateOf(DpOffset.Zero) }
    val density = LocalDensity.current
    fun openMenu(x: Float, y: Float) { at = with(density) { DpOffset(x.toDp(), y.toDp()) }; menu = true }
    fun arrange(change: (Folder) -> Folder) { menu = false; actions.onArrangeFolder(group.id, change) }

    Box(modifier.height((height + if (tile == PLAYER) playerExtraDp() else 0).dp)) {
        if (tile == PLAYER) {
            val context = LocalContext.current
            val touch = remember { mutableStateOf(Offset.Zero) }
            val shape = RoundedCornerShape(16.dp)
            NowPlayingWidget(
                heightDp = height, contentColor = color, alignment = alignment, tall = roomy && group.playerHalf,
                // Shown even when silent: it was put here on purpose.
                showPlaceholder = true, look = LocalNueHome.current.settings.slidePanel.style,
                modifier = Modifier.fillMaxSize().clip(shape).background(color.copy(alpha = 0.08f)).recordTouchPosition(touch)
                    .combinedClickable(onLongClick = { openMenu(touch.value.x, touch.value.y) }) { openNowPlayingApp(context) },
            )
        } else {
            WidgetPage(tile, onPressAndHold = ::openMenu)
        }
        Unshadowed {
            TouchAnchoredMenu(expanded = menu, offset = at, onDismissRequest = { menu = false }) {
                @Composable
                fun item(text: Int, icon: ImageVector, onClick: () -> Unit) = DropdownMenuItem(
                    text = { Text(stringResource(text)) }, leadingIcon = { Icon(icon, contentDescription = null) }, onClick = onClick,
                )
                val half = group.isHalf(tile)
                if (half) item(R.string.nue_tile_full, Icons.Filled.WidthFull) { arrange { it.withHalf(tile, false) } }
                else item(R.string.nue_tile_half, Icons.Filled.WidthNormal) { arrange { it.withHalf(tile, true) } }
                if (tile != PLAYER) item(R.string.handle_widget_height, Icons.Filled.Height) { menu = false; onHeight() }
                val i = order.indexOf(tile)
                if (i > 0) {
                    if (order[i - 1] in row) item(R.string.widget_move_left, Icons.AutoMirrored.Filled.ArrowBack) { arrange { it.moved(tile, -1) } }
                    else item(R.string.widget_move_up, Icons.Filled.ArrowUpward) { arrange { it.moved(tile, -1) } }
                }
                if (i in 0 until order.lastIndex) {
                    if (order[i + 1] in row) item(R.string.widget_move_right, Icons.AutoMirrored.Filled.ArrowForward) { arrange { it.moved(tile, 1) } }
                    else item(R.string.widget_move_down, Icons.Filled.ArrowDownward) { arrange { it.moved(tile, 1) } }
                }
                if (tile == PLAYER) {
                    item(R.string.folder_remove_now_playing, Icons.Filled.Delete) { arrange { it.withoutTile(PLAYER) } }
                } else {
                    item(R.string.widget_change_settings, Icons.Filled.Tune) { menu = false; actions.onWidgetSettings(tile) }
                    item(R.string.action_app_info, Icons.Filled.Info) { menu = false; actions.onAppInfo(tile) }
                    item(R.string.widget_remove_this, Icons.Filled.Delete) { menu = false; actions.onRemoveFolderWidget(group.id, tile) }
                }
            }
        }
    }
}
