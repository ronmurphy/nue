// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.nue.slide.AppChooser
import dev.victorialauncher.R
import dev.victorialauncher.data.NueSettings
import dev.victorialauncher.ui.home.LocalNueHome
import dev.victorialauncher.ui.settings.SettingsLinkRow
import dev.victorialauncher.ui.settings.SwitchRow

/** The player's looks, and what it does for books. */
@Composable
fun PlayerSettings(nue: NueSettings, onUpdate: ((NueSettings) -> NueSettings) -> Unit) = Column {
    val home = LocalNueHome.current
    var choosing by remember { mutableStateOf(false) }
    val title = stringResource(R.string.nue_book_apps)
    SwitchRow(stringResource(R.string.nue_player_looks), nue.playerLooks) { on -> onUpdate { it.copy(playerLooks = on) } }
    SwitchRow(stringResource(R.string.nue_book_skips), nue.bookSkips) { on -> onUpdate { it.copy(bookSkips = on) } }
    SwitchRow(stringResource(R.string.nue_book_line), nue.bookLine) { on -> onUpdate { it.copy(bookLine = on) } }
    if (nue.bookSkips || nue.bookLine) {
        val chosen = home.apps.values.filter { it.packageName in nue.bookApps }.distinctBy { it.packageName }
        SettingsLinkRow(title, chosen.joinToString { home.nameOf(it) }.ifEmpty { stringResource(R.string.nue_pins_none) }) { choosing = true }
        Text(
            stringResource(R.string.nue_book_detail), Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodySmall,
        )
        if (choosing) AppChooser(title, home, chosen.map { it.key }, { keys ->
            val installed = home.apps.values.map { it.packageName }.toSet()
            val picked = keys.mapNotNull { home.apps[it]?.packageName }
            // Apps that are not here now stay known, for when they are installed.
            onUpdate { it.copy(bookApps = it.bookApps - installed + picked) }
            choosing = false
        }, ordered = false) { choosing = false }
    }
}
