// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.luminance
import dev.nue.popup.WholeScreenDialog
import dev.nue.popup.statusBarHeight
import dev.victorialauncher.R
import dev.victorialauncher.data.EntryKind
import dev.victorialauncher.ui.common.AppIcon
import dev.victorialauncher.ui.home.NueHome

/** Ticks apps from the whole list, or of the packages [among] of the main profile; the order they are ticked in is the order they are kept in. */
@Composable
fun AppChooser(title: String, home: NueHome, chosen: List<String>, onDone: (List<String>) -> Unit, ordered: Boolean = true, among: Set<String>? = null, onDismiss: () -> Unit) {
    var picked by remember { mutableStateOf(chosen.filter { it in home.apps }) }
    var query by remember { mutableStateOf("") }
    val all = remember(home.apps) {
        val first = picked.toSet()
        home.apps.values.filter { it.kind != EntryKind.PRIVATE_SPACE && (among == null || it.kind == EntryKind.APP && it.userSerial == 0L && it.packageName in among) }.map { it to home.nameOf(it) }
            .sortedWith(compareBy({ it.first.key !in first }, { it.second.lowercase() }))
    }
    WholeScreenDialog(onDismiss, darkIcons = MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(top = statusBarHeight())) {
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) }
                    TextButton({ onDone(picked) }) { Text(stringResource(R.string.action_done)) }
                }
                if (ordered) Text(
                    stringResource(R.string.nue_choose_order), Modifier.padding(horizontal = 20.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text(stringResource(R.string.applist_search)) }, singleLine = true, shape = CircleShape,
                )
                LazyColumn(Modifier.weight(1f)) {
                    items(all.filter { it.second.contains(query.trim(), ignoreCase = true) }, key = { it.first.key }) { (app, name) ->
                        val at = picked.indexOf(app.key)
                        Row(
                            Modifier.fillMaxWidth()
                                .toggleable(at >= 0, role = Role.Checkbox) { picked = if (it) picked + app.key else picked - app.key }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                        ) {
                            AppIcon(app, 40)
                            Text(name, Modifier.weight(1f), fontSize = 17.sp, maxLines = 1)
                            val scheme = MaterialTheme.colorScheme
                            Box(
                                Modifier.size(28.dp).then(
                                    if (at >= 0) Modifier.background(scheme.primary, CircleShape)
                                    else Modifier.border(2.dp, scheme.outline, CircleShape),
                                ),
                                Alignment.Center,
                            ) { if (at >= 0) Text(if (ordered) "${at + 1}" else "✓", color = scheme.onPrimary, fontSize = 13.sp) }
                        }
                    }
                }
            }
        }
    }
}
