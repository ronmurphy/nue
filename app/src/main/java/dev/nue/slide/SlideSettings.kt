// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.nue.arrange.wholeScreen
import dev.nue.glass.BackgroundSheet
import dev.nue.glass.label
import dev.nue.popup.WholeScreenDialog
import dev.victorialauncher.R
import dev.victorialauncher.data.NueSettings
import dev.victorialauncher.ui.home.LocalNueHome
import dev.victorialauncher.ui.settings.FilledChip
import dev.victorialauncher.ui.settings.SettingsLinkRow
import dev.victorialauncher.ui.settings.SwitchRow

@get:StringRes
private val SlideShape.label: Int
    get() = when (this) {
        SlideShape.AUTO -> R.string.nue_slide_auto
        SlideShape.FAN -> R.string.nue_slide_fan
        SlideShape.GRID -> R.string.nue_slide_grid
        SlideShape.DOCK -> R.string.nue_slide_dock
        SlideShape.COLUMN -> R.string.nue_slide_column
        SlideShape.ROW -> R.string.nue_slide_row
        SlideShape.OFF -> R.string.nue_slide_off
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choice(title: String, options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp),
) {
    Text(title, style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, name) -> FilledChip(name, value == chosen) { onChoose(value) } }
    }
}

/** The pinned corner's settings. */
@Composable
fun PinnedSettings(nue: NueSettings, onUpdate: ((NueSettings) -> NueSettings) -> Unit) = Column {
    val home = LocalNueHome.current
    var choosing by remember { mutableStateOf(false) }
    val title = stringResource(R.string.nue_pins)
    SwitchRow(stringResource(R.string.nue_pins_show), nue.showPins) { on -> onUpdate { it.copy(showPins = on) } }
    if (nue.showPins) {
        val context = LocalContext.current
        var allowed by remember { mutableStateOf(true) }
        var asking by remember { mutableStateOf(false) }
        LifecycleResumeEffect(Unit) { allowed = Recents.allowed(context); onPauseOrDispose { } }
        Choice(stringResource(R.string.nue_star_holds), StarApps.entries.map { it to stringResource(it.label) }, nue.star) { star ->
            onUpdate { it.copy(star = star) }
            if (star != StarApps.PINNED && !allowed) asking = true
        }
        if (nue.star != StarApps.PINNED && !allowed) {
            SettingsLinkRow(stringResource(R.string.nue_recents_ask), stringResource(R.string.nue_recents_missing)) { asking = true }
        }
        if (asking) AskForRecents { asking = false }
        if (nue.star != StarApps.RECENT) SettingsLinkRow(
            title,
            nue.pins.mapNotNull { home.apps[it] }.joinToString { home.nameOf(it) }.ifEmpty { stringResource(R.string.nue_pins_none) },
        ) { choosing = true }
        Choice(
            stringResource(R.string.nue_pins_side),
            listOf(false to stringResource(R.string.nue_pins_right), true to stringResource(R.string.nue_pins_left)), nue.pinsLeft,
        ) { left -> onUpdate { it.copy(pinsLeft = left) } }
        Choice(
            stringResource(R.string.nue_slide_shape_pins),
            (SlideShape.entries - SlideShape.OFF).map { it to stringResource(it.label) }, nue.pinShape,
        ) { shape -> onUpdate { it.copy(pinShape = shape) } }
    }
    if (choosing) AppChooser(title, home, nue.pins, { pins -> onUpdate { it.copy(pins = pins) }; choosing = false }) { choosing = false }
}

/** What the pinned apps and the groups' apps lie on while they are out. */
@Composable
fun SlideLookSettings() {
    val home = LocalNueHome.current
    val name = stringResource(R.string.nue_slide_look)
    SettingsLinkRow(name, stringResource(home.settings.slidePanel.style.label)) { home.choosingLook = true }
    if (!home.choosingLook) return
    val close = { home.choosingLook = false }
    val textColor = MaterialTheme.colorScheme.onSurface
    WholeScreenDialog(close, dim = 0.5f) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }.navigationBarsPadding(), Alignment.BottomCenter) {
            BackgroundSheet(
                stringResource(R.string.nue_slide_look_name), home.settings.slidePanel, home, textColor, wholeScreen(),
                { value, save -> home.change(save) { it.copy(slideLook = value) } }, onSetting = {}, close, Modifier.widthIn(max = 520.dp),
            )
        }
    }
}

/** How a pressed group's apps come out. */
@Composable
fun GroupSlideSettings(nue: NueSettings, onUpdate: ((NueSettings) -> NueSettings) -> Unit) = Column {
    Choice(
        stringResource(R.string.nue_slide_shape_groups), SlideShape.entries.map { it to stringResource(it.label) }, nue.groupShape,
    ) { shape -> onUpdate { it.copy(groupShape = shape) } }
    Text(
        stringResource(R.string.nue_slide_detail), Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
        style = MaterialTheme.typography.bodySmall,
    )
}
