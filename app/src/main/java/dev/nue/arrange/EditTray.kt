// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.arrange

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nue.cells.Cells
import dev.victorialauncher.R
import kotlin.math.roundToInt

/** One slider. [onChange] is told every step, and once more with true when it is let go. */
class Tune(@StringRes val label: Int, val value: Int, val range: IntRange, val onChange: (Int, Boolean) -> Unit)

/** Where a shelf begins; an empty one says what it is for. */
@Composable
fun ShelfName(@StringRes name: Int, empty: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text(
            stringResource(name), color = Color.White, fontSize = 13.sp, textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().padding(end = 24.dp, top = 8.dp, bottom = 4.dp),
        )
    }
    if (empty) Text(
        stringResource(R.string.nue_shelf_empty), color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 34.dp),
    )
}

/** Moves a whole block of apps, which are otherwise moved one by one. */
@Composable
fun BlockGrip(state: ArrangeState, unit: String, onTap: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val name = stringResource(R.string.nue_background_apps)
    Surface(
        onClick = onTap, shape = CircleShape, color = scheme.surface.copy(alpha = 0.92f), contentColor = scheme.onSurface,
        modifier = Modifier.padding(start = 16.dp, bottom = 10.dp).onGloballyPositioned { state.handle(unit, it) },
    ) {
        Unshadowed {
            Row(Modifier.padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.DragIndicator, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(name, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun EditTopBar(adjusting: Boolean, onShelves: () -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) = Unshadowed {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (adjusting) FilledTonalButton(onShelves) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.nue_edit_shelves))
        } else Text(stringResource(R.string.nue_edit_hint), color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (adjusting) Spacer(Modifier.weight(1f))
        Button(onDone) {
            Icon(Icons.Filled.Done, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_done))
        }
    }
}

@Composable
internal fun Tray(modifier: Modifier, inset: Modifier, content: @Composable () -> Unit) = Unshadowed {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surface) {
        Column(inset.padding(horizontal = 20.dp, vertical = 14.dp)) { content() }
    }
}

/** What can be put on the shelves. [blocks] are nue's own that are not shown now. */
@Composable
fun AddTray(
    modifier: Modifier, inset: Modifier, onWidget: () -> Unit, onGroup: () -> Unit, onApp: () -> Unit, onLetters: () -> Unit,
    blocks: List<String> = emptyList(), onBlock: (String) -> Unit = {},
) = Tray(modifier, inset) {
    val items = buildList<Triple<ImageVector, Int, () -> Unit>> {
        add(Triple(Icons.Filled.Widgets, R.string.nue_edit_widget, onWidget))
        add(Triple(Icons.Filled.CreateNewFolder, R.string.nue_edit_group, onGroup))
        add(Triple(Icons.Filled.Apps, R.string.nue_edit_app, onApp))
        blocks.forEach { token ->
            val (icon, text) = when (token) {
                Cells.CLOCK -> Icons.Filled.Schedule to R.string.nue_clock
                Cells.RECENTS -> Icons.Filled.History to R.string.nue_star_recent
                else -> Icons.Filled.MusicNote to R.string.nue_background_now_playing
            }
            add(Triple(icon, text) { onBlock(token) })
        }
        add(Triple(Icons.Filled.Height, R.string.nue_edit_letters, onLetters))
    }
    // Five fit side by side, but not with the longest name among them.
    val across = if (items.size > 5 || items.size == 5 && Cells.NOW_PLAYING in blocks) (items.size + 1) / 2 else items.size
    items.chunked(across).forEach { line ->
        Row(Modifier.fillMaxWidth()) {
            line.forEach { (icon, text, onClick) ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(16.dp)), Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                    Text(stringResource(text), fontSize = 13.sp, maxLines = 1)
                }
            }
            repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** The sliders for one thing. They stay where they are, whatever they move. */
@Composable
fun TuneTray(name: String, tunes: List<Tune>, onLook: () -> Unit, modifier: Modifier, inset: Modifier) = Tray(modifier, inset) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        FilledTonalButton(onLook) {
            Icon(Icons.Filled.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.nue_edit_look))
        }
    }
    Spacer(Modifier.height(4.dp))
    tunes.forEach { TuneRow(name, it) }
}

/** One of those sliders. [name] is what it is for, so that another's does not start from where this one was held. */
@Composable
fun TuneRow(name: String, tune: Tune) {
    val label = stringResource(tune.label)
    // Followed here while held: what is stored comes back a moment later.
    var held by remember(name, tune.label) { mutableStateOf(false) }
    var at by remember(name, tune.label) { mutableFloatStateOf(tune.value.toFloat()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, modifier = Modifier.width(104.dp))
        Slider(
            value = (if (held) at else tune.value.toFloat()).coerceIn(tune.range.first.toFloat(), tune.range.last.toFloat()),
            onValueChange = {
                val before = (if (held) at else tune.value.toFloat()).roundToInt()
                held = true; at = it
                if (it.roundToInt() != before) tune.onChange(it.roundToInt(), false)
            },
            onValueChangeFinished = { if (held) tune.onChange(at.roundToInt(), true); held = false },
            valueRange = tune.range.first.toFloat()..tune.range.last.toFloat(),
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
        )
    }
}
