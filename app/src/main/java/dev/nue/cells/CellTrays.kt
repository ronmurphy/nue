// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.cells

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.HorizontalSplit
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.nue.glass.label
import androidx.compose.ui.unit.sp
import dev.nue.arrange.Tray
import dev.nue.arrange.Tune
import dev.nue.arrange.TuneRow
import dev.nue.arrange.Unshadowed
import dev.nue.intro.Intro
import dev.victorialauncher.R
import kotlinx.coroutines.delay

/** Undo, how it works or what just could not be done, and Done. */
@Composable
fun CellTopBar(state: CellState, onUndo: () -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier, hint: Boolean = true) = Unshadowed {
    LaunchedEffect(state.said) { if (state.message != null) { delay(2800); state.message = null } }
    Row(modifier.fillMaxWidth().height(60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (hint) FilledTonalIconButton(onUndo, enabled = state.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.nue_cell_undo)) }
        val said = state.message
        if (said != null) Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(stringResource(said), fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
        } else if (!hint) Spacer(Modifier.weight(1f)) else Text(stringResource(Intro.editHint(state) ?: R.string.nue_cell_hint), color = Color.White, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
        Button(onDone) {
            Icon(Icons.Filled.Done, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_done))
        }
    }
}

/**
 * The controls for one cell: where its things stand, or how large they are. [sizes] are the sliders
 * that belong to what is in it; [change] saves when a slider is let go.
 */
@Composable
fun CellTray(
    cell: Cell, name: String, state: CellState, sideDp: Int, sizes: List<Tune>, fills: Boolean,
    change: (Boolean, (CellStyle) -> CellStyle) -> Unit, items: List<String>, onRemove: (String) -> Unit, onSplit: (upright: Boolean) -> Unit, onLook: () -> Unit,
    modifier: Modifier, inset: Modifier,
) = Tray(modifier, inset) {
    var sizing by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        FilledTonalIconButton({ onSplit(false) }) { Icon(Icons.Filled.HorizontalSplit, stringResource(R.string.nue_cell_split_across)) }
        FilledTonalIconButton({ onSplit(true) }) { Icon(Icons.Filled.VerticalSplit, stringResource(R.string.nue_cell_split_down)) }
        val own = items.filter { it in OWN_BLOCKS }
        if (own.isNotEmpty()) Box {
            // With more in the cell, the button alone would not say what goes.
            var asking by remember(cell.id) { mutableStateOf(false) }
            FilledTonalIconButton({ if (items.size == 1) onRemove(own.first()) else asking = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.nue_cell_remove)) }
            DropdownMenu(asking, { asking = false }) {
                own.forEach { token ->
                    DropdownMenuItem({ Text(stringResource(R.string.nue_cell_remove_one, stringResource(sectionOf(token).label))) }, { asking = false; onRemove(token) })
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        FilledTonalButton(onLook) {
            Icon(Icons.Filled.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.nue_edit_look))
        }
    }
    val tabs = sizes.isNotEmpty()
    if (tabs) Choice(listOf(R.string.nue_cell_place to null, R.string.nue_cell_size to null), if (sizing) 1 else 0) { sizing = it == 1 }
    val key = "${cell.id}"
    if (tabs && sizing) sizes.forEach { TuneRow(key, it) }
    else {
        Choice(
            listOf(
                R.string.nue_cell_left to Icons.AutoMirrored.Filled.FormatAlignLeft, R.string.nue_cell_center to Icons.Filled.FormatAlignCenter,
                R.string.nue_cell_right to Icons.AutoMirrored.Filled.FormatAlignRight,
            ),
            // One that fills its cell is not on either side.
            if (fills && (cell.style.side ?: 0) == 0) -1 else cell.style.align.ordinal,
        ) { at ->
            val align = CellAlign.entries[at]
            // It has to be narrower than its cell to be on one side of it: by what the letters take.
            change(true) { it.copy(align = align, side = if (fills && align != CellAlign.CENTER) maxOf(it.side ?: 0, LETTERS_DP / 2) else it.side) }
        }
        if (!fills) {
            TuneRow(key, Tune(R.string.nue_edit_lift, 1000 - cell.style.down, 0..1000) { v, last -> change(last) { it.copy(down = 1000 - v) } })
        }
        TuneRow(key, Tune(R.string.nue_edit_side, cell.style.side ?: if (fills) 0 else sideDp, 0..96) { v, last -> change(last) { it.copy(side = v) } })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.nue_cell_fill), fontSize = 14.sp, modifier = Modifier.weight(1f))
            Switch(cell.style.fill, { on -> change(true) { it.copy(fill = on) } })
        }
    }
}

@Composable
private fun Choice(options: List<Pair<Int, ImageVector?>>, chosen: Int, onChoose: (Int) -> Unit) =
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        options.forEachIndexed { i, (label, icon) ->
            SegmentedButton(
                i == chosen, { onChoose(i) }, SegmentedButtonDefaults.itemShape(i, options.size),
                icon = { if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
            ) { Text(stringResource(label), fontSize = 13.sp, maxLines = 1) }
        }
    }

/** The controls for the letters down the side. */
@Composable
fun LettersTray(heightPercent: Int, upPercent: Int, onChange: (height: Int?, up: Int?) -> Unit, onReset: () -> Unit, modifier: Modifier, inset: Modifier) = Tray(modifier, inset) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.nue_edit_letters), fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        TextButton(onReset) { Text(stringResource(R.string.action_reset)) }
    }
    TuneRow("letters", Tune(R.string.nue_cell_height, heightPercent, 0..100) { v, _ -> onChange(v, null) })
    TuneRow("letters", Tune(R.string.nue_edit_lift, upPercent, 0..100) { v, _ -> onChange(null, v) })
}
