// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.layouts

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.nue.cells.Cells
import dev.nue.popup.WholeScreenDialog
import dev.victorialauncher.R
import dev.victorialauncher.VictoriaApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
private fun SavedLayout.title() = name.ifBlank { stringResource(R.string.nue_layout_first) }

/** The way in, on the front of the settings. */
@Composable
fun LayoutsRow() {
    val app = LocalContext.current.applicationContext as VictoriaApp
    val layouts by app.prefs.layouts.collectAsState(initial = null)
    var open by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.nue_layouts), style = MaterialTheme.typography.bodyLarge)
                val used = layouts?.let { l -> l.all.firstOrNull { it.id == l.active } }
                Text(used?.let { stringResource(R.string.nue_layouts_in_use, it.title()) }.orEmpty(), style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, modifier = Modifier.padding(4.dp))
        }
    }
    layouts?.let { if (open) LayoutsPage(it) { open = false } }
}

/** Shows the home screen that was just put in place. */
internal fun goHome(context: Context) {
    context.startActivity(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

@Composable
private fun LayoutsPage(layouts: Layouts, onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as VictoriaApp
    val scope = rememberCoroutineScope()
    var making by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<SavedLayout?>(null) }
    var removing by remember { mutableStateOf<SavedLayout?>(null) }
    var busy by remember { mutableStateOf(false) }
    val wallpaper by produceState<Bitmap?>(null) { value = LayoutPictures.wallpaper(context) }

    fun change(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            work()
            // The home screen reads its settings one by one: by now it has them all.
            delay(200)
            goHome(context)
            onClose()
        }
    }

    val scheme = MaterialTheme.colorScheme
    WholeScreenDialog(onClose, darkIcons = scheme.surface.luminance() > 0.5f) {
        Surface(Modifier.fillMaxSize(), color = scheme.surface.copy(alpha = 1f)) {
            LazyVerticalGrid(
                GridCells.Adaptive(148.dp), Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClose, Modifier.offset(x = (-12).dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                            Text(stringResource(R.string.nue_layouts), style = MaterialTheme.typography.headlineSmall)
                        }
                        Text(stringResource(R.string.nue_layouts_about), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                items(layouts.all, key = { it.id }) { layout ->
                    LayoutCard(
                        layout, layout.id == layouts.active, wallpaper,
                        onUse = { if (layout.id == layouts.active) { goHome(context); onClose() } else change { app.prefs.useLayout(layout.id) } },
                        onRename = { renaming = layout }, onRemove = { removing = layout },
                    )
                }
                item {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(screenShape()).clip(CARD).border(BorderStroke(2.dp, scheme.outline), CARD)
                            .clickable(role = Role.Button) { making = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(34.dp))
                            Text(stringResource(R.string.nue_layout_new), textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }

    if (making) {
        val from = layouts.all.first { it.id == layouts.active }
        NameDialog(stringResource(R.string.nue_layout_new), stringResource(R.string.nue_layout_new_detail, from.title()), "", true, { making = false }) { name, empty ->
            making = false
            val id = UUID.randomUUID().toString()
            if (!empty) LayoutPictures.copy(context, from.id, id)
            change { app.prefs.addLayout(id, name, empty) }
        }
    }
    renaming?.let { layout ->
        NameDialog(stringResource(R.string.nue_layout_rename), null, layout.title(), false, { renaming = null }) { name, _ ->
            renaming = null
            scope.launch { app.prefs.renameLayout(layout.id, name) }
        }
    }
    removing?.let { layout ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.nue_layout_remove_confirm, layout.title())) },
            text = { Text(stringResource(R.string.nue_layout_remove_body)) },
            confirmButton = {
                TextButton({
                    removing = null
                    scope.launch {
                        app.prefs.removeLayout(layout.id).forEach { app.releaseWidget(it) }
                        LayoutPictures.remove(context, layout.id)
                    }
                }) { Text(stringResource(R.string.nue_layout_remove)) }
            },
            dismissButton = { TextButton({ removing = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private val CARD = RoundedCornerShape(18.dp)

@Composable
private fun screenShape(): Float = LocalConfiguration.current.run { minOf(screenWidthDp, screenHeightDp).toFloat() / maxOf(screenWidthDp, screenHeightDp) }

@Composable
private fun LayoutCard(layout: SavedLayout, active: Boolean, wallpaper: Bitmap?, onUse: () -> Unit, onRename: () -> Unit, onRemove: () -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val picture by produceState<Bitmap?>(null, layout.id) { value = LayoutPictures.load(context, layout.id) }
    Column {
        Box(
            Modifier.fillMaxWidth().aspectRatio(screenShape()).clip(CARD)
                .background(Brush.verticalGradient(listOf(Color(0xFF3B5266), Color(0xFF1B2732))))
                .border(BorderStroke(if (active) 3.dp else 1.dp, if (active) scheme.primary else scheme.outlineVariant), CARD)
                .combinedClickable(onClickLabel = stringResource(R.string.nue_layout_use), role = Role.Button, onLongClick = { menu = true }, onClick = onUse),
        ) {
            wallpaper?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            val shot = picture
            if (shot != null) Image(shot.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else layout.values?.let(Layouts::cellsOf)?.let { CellsSketch(it) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 6.dp)) {
                Text(layout.title(), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (active) Text(stringResource(R.string.nue_layout_active), style = MaterialTheme.typography.bodySmall, color = scheme.primary)
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.nue_layout_more, layout.title())) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.nue_layout_rename)) }, { menu = false; onRename() })
                    if (!active) DropdownMenuItem({ Text(stringResource(R.string.nue_layout_remove)) }, { menu = false; onRemove() })
                }
            }
        }
    }
}

/** Where the cells are, for a layout that came with a backup and has not been on the screen yet. */
@Composable
internal fun CellsSketch(cells: Cells) = Canvas(Modifier.fillMaxSize().padding(6.dp)) {
    val gap = 3.dp.toPx()
    cells.list.forEach { c ->
        drawRoundRect(
            Color.White.copy(alpha = if (c.items.isEmpty()) 0.08f else 0.22f),
            Offset(c.left * size.width / Cells.FULL + gap, c.top * size.height / Cells.FULL + gap),
            Size(c.width * size.width / Cells.FULL - 2 * gap, c.height * size.height / Cells.FULL - 2 * gap), CornerRadius(8.dp.toPx()),
        )
    }
}

@Composable
private fun NameDialog(title: String, detail: String?, start: String, choice: Boolean, onDismiss: () -> Unit, onDone: (String, Boolean) -> Unit) {
    var name by remember { mutableStateOf(start) }
    var empty by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                detail?.let { Text(it) }
                OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(R.string.nue_layout_name)) }, singleLine = true)
                if (choice) listOf(false to R.string.nue_layout_copy, true to R.string.nue_layout_empty).forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().selectable(empty == value, role = Role.RadioButton) { empty = value }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(empty == value, null)
                        Text(stringResource(label), Modifier.padding(start = 10.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ onDone(name.trim(), empty) }, enabled = name.isNotBlank()) {
                Text(stringResource(if (choice) R.string.nue_layout_make else R.string.nue_layout_rename))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
