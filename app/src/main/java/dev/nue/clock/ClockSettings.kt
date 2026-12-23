// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.clock

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.victorialauncher.R
import dev.victorialauncher.data.NueSettings
import dev.victorialauncher.ui.settings.FilledChip
import dev.victorialauncher.ui.settings.SliderRow
import dev.victorialauncher.ui.settings.SwitchRow
import dev.victorialauncher.widget.ClockWidgetAgenda
import kotlin.math.roundToInt

/** The clock's style and, once it is on, what it shows and how large. */
@Composable
fun ClockSettingsRow(nue: NueSettings, onUpdate: ((NueSettings) -> NueSettings) -> Unit) {
    val context = LocalContext.current
    val askCalendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onUpdate { it.copy(clockEvents = true) }
        else Toast.makeText(context, R.string.nue_clock_events_denied, Toast.LENGTH_LONG).show()
    }
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.nue_clock), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            ClockStyle.entries.forEach { style ->
                val name = when (style) {
                    ClockStyle.OFF -> R.string.nue_clock_off
                    ClockStyle.LINES -> R.string.nue_clock_lines
                    ClockStyle.TALL -> R.string.nue_clock_tall
                }
                FilledChip(stringResource(name), nue.clock == style) { onUpdate { it.copy(clock = style) } }
            }
        }
        if (nue.clock == ClockStyle.OFF) return@Column
        if (nue.clock == ClockStyle.TALL) {
            Text(
                stringResource(R.string.nue_clock_tall_detail),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Column(Modifier.padding(start = 24.dp)) {
            SwitchRow(stringResource(R.string.nue_clock_date), nue.clockDate) { on -> onUpdate { it.copy(clockDate = on) } }
            SwitchRow(stringResource(R.string.nue_clock_battery), nue.clockBattery) { on -> onUpdate { it.copy(clockBattery = on) } }
            SwitchRow(stringResource(R.string.nue_clock_events), nue.clockEvents) { on ->
                if (on && !ClockWidgetAgenda.hasCalendarPermission(context)) askCalendar.launch(Manifest.permission.READ_CALENDAR)
                else onUpdate { it.copy(clockEvents = on) }
            }
        }
        SliderRow(
            label = stringResource(R.string.nue_clock_size),
            value = nue.clockSizePercent.toFloat(), range = 70f..150f,
            valueLabel = "${nue.clockSizePercent}%",
            onValueChange = { size -> onUpdate { it.copy(clockSizePercent = size.roundToInt()) } },
            step = 5f,
        )
    }
}
