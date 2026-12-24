// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import dev.victorialauncher.data.Folder
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.nue.arrange.Unshadowed
import dev.victorialauncher.R
import dev.victorialauncher.ui.home.NueHome

/** What a group is called where its icon alone would not say which it is: one can go without a name. */
@Composable
fun Folder.title(): String = name.ifBlank { stringResource(R.string.nue_edit_group) }

/** Asks for a new group's name, then opens the group at [at], where ⋮ fills it. */
@Composable
fun NewGroup(home: NueHome, known: Set<String>, at: Offset) {
    // It is stored before the home screen hears of it, and a group nobody knows would close again.
    val opening = home.opening
    LaunchedEffect(opening, opening in known) {
        if (opening != null && opening in known) { home.openPanel(opening, at, grows = true); home.opening = null }
    }
    if (!home.namingGroup) return
    var name by remember { mutableStateOf("") }
    val close = { home.namingGroup = false }
    Unshadowed {
        AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(R.string.nue_new_group)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.home_folder_name_label)) })
                    Text(stringResource(R.string.nue_new_group_detail))
                    Text(stringResource(R.string.nue_group_no_name))
                }
            },
            confirmButton = {
                TextButton({ close(); home.onNewGroup(name.trim()) }) { Text(stringResource(R.string.action_create)) }
            },
            dismissButton = { TextButton(close) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
