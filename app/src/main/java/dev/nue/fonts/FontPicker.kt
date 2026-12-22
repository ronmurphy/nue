// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.fonts

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.victorialauncher.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Search and filter Google Fonts; each row is drawn in its own font, fetched as it comes into view. */
@Composable
fun FontPicker(onPick: (Uri) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all = remember { GoogleFonts.catalogue(context) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableIntStateOf(0) }
    var fetching by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    val shown = remember(query, category) {
        all.filter { (category == 0 || it.category == category) && it.name.contains(query.trim(), ignoreCase = true) }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.systemBarsPadding().imePadding()) {
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.nue_fonts_google), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.nue_fonts_search, all.size)) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GoogleFonts.CATEGORIES.forEachIndexed { i, name ->
                        FilterChip(selected = category == i, onClick = { category = i }, label = { Text(name) })
                    }
                }
                val status = when {
                    !GoogleFonts.available(context) -> stringResource(R.string.nue_fonts_unavailable)
                    fetching != null -> stringResource(R.string.nue_fonts_getting, fetching.orEmpty())
                    failed != null -> stringResource(R.string.nue_fonts_failed, failed.orEmpty())
                    shown.isEmpty() -> stringResource(R.string.nue_fonts_none)
                    else -> null
                }
                if (status != null) Text(status, Modifier.padding(horizontal = 20.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.weight(1f)) {
                    items(shown, key = { it.name }) { family ->
                        val face by produceState(GoogleFonts.cachedPreview(family.name), family.name) {
                            if (value == null) {
                                // Rows flicked past are gone before this is up, and never asked for.
                                delay(150)
                                value = GoogleFonts.preview(context, family.name)
                            }
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = fetching == null) {
                                    fetching = family.name
                                    failed = null
                                    scope.launch {
                                        val uri = GoogleFonts.file(context, family.name)
                                        fetching = null
                                        if (uri != null) onPick(uri) else failed = family.name
                                    }
                                }
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                family.name,
                                fontSize = 20.sp,
                                fontFamily = remember(face) { face?.let { FontFamily(it) } },
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                GoogleFonts.CATEGORIES[family.category],
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
