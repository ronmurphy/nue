// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.popup

import android.content.Intent
import android.content.pm.ShortcutInfo
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import dev.nue.slide.AppChooser
import dev.victorialauncher.R
import dev.victorialauncher.VictoriaApp
import dev.victorialauncher.data.AppInfo
import dev.victorialauncher.media.MAX_NOTIFICATION_LINES
import dev.victorialauncher.media.NotificationCountBus
import dev.victorialauncher.media.NotificationLine
import dev.victorialauncher.ui.common.AppIcon
import dev.victorialauncher.ui.home.LocalNueHome
import dev.victorialauncher.ui.home.NueHome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val MOST_SHORTCUTS = 6

/**
 * What swiping an app brings up: its notifications with their answers, its shortcuts, and the apps
 * tucked in with it. Put where the row is; call it inside the row's box.
 */
@Composable
fun AppPopup(app: AppInfo, expanded: Boolean, onDismiss: () -> Unit) {
    var rowTop by remember { mutableStateOf(0f) }
    Box(Modifier.size(0.dp).onGloballyPositioned { if (it.isAttached) rowTop = it.positionInWindow().y })
    if (!expanded) return
    val home = LocalNueHome.current
    WholeScreenDialog(onDismiss, dim = 0.5f) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } }.safeDrawingPadding().padding(vertical = 10.dp)) {
            Surface(
                Modifier.at(rowTop).padding(horizontal = 14.dp).widthIn(max = 460.dp).fillMaxWidth().pointerInput(Unit) { detectTapGestures { } },
                shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 8.dp,
            ) { Contents(app, home, onDismiss) }
        }
    }
}

/** Starts at [top] in the window, or higher where it would not fit, as when the keyboard comes up. */
private fun Modifier.at(top: Float) = layout { measurable, constraints ->
    val placed = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val origin = coordinates?.positionInWindow() ?: Offset.Zero
        placed.place(
            (constraints.maxWidth - placed.width) / 2,
            (top - origin.y).roundToInt().coerceIn(0, (constraints.maxHeight - placed.height).coerceAtLeast(0)),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Contents(app: AppInfo, home: NueHome, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val repository = (context.applicationContext as VictoriaApp).appRepository
    val previews by NotificationCountBus.previews.collectAsState()
    val notes = previews[app.componentName.packageName].orEmpty().filter { it.detail != null }.take(MAX_NOTIFICATION_LINES)
    val allowed = remember { context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context) }
    var shortcuts by remember { mutableStateOf<List<ShortcutInfo>>(emptyList()) }
    LaunchedEffect(app.key) {
        shortcuts = withContext(Dispatchers.IO) {
            repository.appShortcuts(app).filter { !(it.shortLabel ?: it.longLabel).isNullOrBlank() }.take(MOST_SHORTCUTS)
        }
    }
    val inside = home.settings.tucked[app.key].orEmpty()
    var choosing by remember { mutableStateOf(false) }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onDismiss(); repository.launch(app) },
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            AppIcon(app, 44)
            Text(home.nameOf(app), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        notes.forEach { line -> HorizontalDivider(); Note(line, onDismiss) }
        if (!allowed) Pill(stringResource(R.string.nue_popup_allow)) {
            onDismiss()
            runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }
        if (shortcuts.isNotEmpty()) {
            HorizontalDivider()
            Label(stringResource(R.string.nue_popup_shortcuts))
            val density = LocalConfiguration.current.densityDpi
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shortcuts.forEach { shortcut ->
                    val icon = remember(shortcut.id) {
                        runCatching { repository.shortcutIcon(shortcut, density)?.toBitmap(72, 72)?.asImageBitmap() }.getOrNull()
                    }
                    Pill(
                        (shortcut.shortLabel ?: shortcut.longLabel).toString(),
                        icon?.let { { Image(it, null, Modifier.size(20.dp)) } },
                        onHold = {
                            repository.pinAppShortcut(app, shortcut)
                            Toast.makeText(context, R.string.nue_popup_kept, Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                    ) { onDismiss(); repository.startAppShortcut(shortcut) }
                }
            }
            Text(stringResource(R.string.nue_popup_hold), style = MaterialTheme.typography.bodySmall)
        }
        HorizontalDivider()
        Label(stringResource(R.string.nue_popup_tucked))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            inside.mapNotNull { home.apps[it] }.forEach { other ->
                Column(
                    Modifier.width(68.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { onDismiss(); repository.launch(other) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AppIcon(other, 44)
                    Text(home.nameOf(other), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
            Box(
                Modifier.padding(8.dp).size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer)
                    .clickable(role = Role.Button) { choosing = true },
                Alignment.Center,
            ) { Icon(Icons.Filled.Add, stringResource(R.string.nue_popup_tuck), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        }
    }
    if (choosing) AppChooser(stringResource(R.string.nue_popup_tuck_into, home.nameOf(app)), home, inside, { keys ->
        home.change(true) { it.copy(tucked = it.tucked + (app.key to (keys - app.key))) }
        choosing = false
    }) { choosing = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Note(line: NotificationLine, onDismiss: () -> Unit) {
    val detail = line.detail ?: return
    val context = LocalContext.current
    var writing by remember(line.key) { mutableStateOf(false) }
    var words by remember(line.key) { mutableStateOf("") }
    fun answer(text: String, chosen: Boolean) {
        val sent = text.isNotBlank() && detail.answer(context, text.trim(), chosen)
        Toast.makeText(context, if (sent) R.string.nue_popup_sent else R.string.nue_popup_not_sent, Toast.LENGTH_SHORT).show()
        if (sent) { writing = false; words = "" }
    }
    Row(verticalAlignment = Alignment.Top) {
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button) { if (NotificationCountBus.open(context, line)) onDismiss() },
        ) {
            if (detail.title.isNotEmpty()) Text(detail.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.body.isNotEmpty()) Text(detail.body, maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
        IconButton({ NotificationCountBus.dismiss(line.key) }, Modifier.size(32.dp)) {
            Icon(Icons.Filled.Close, stringResource(R.string.nue_popup_clear), Modifier.size(18.dp))
        }
    }
    if (writing) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { delay(80); runCatching { focus.requestFocus() } }
        OutlinedTextField(
            words, { words = it }, Modifier.fillMaxWidth().focusRequester(focus),
            placeholder = { Text(stringResource(R.string.nue_popup_reply)) }, shape = RoundedCornerShape(22.dp), maxLines = 4,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { answer(words, false) }),
            trailingIcon = {
                IconButton({ answer(words, false) }, enabled = words.isNotBlank()) {
                    Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.nue_popup_send))
                }
            },
        )
    } else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        detail.quick.forEach { text -> Pill(text) { answer(text, true) } }
        if (detail.reply != null) Pill(stringResource(R.string.nue_popup_reply)) { writing = true }
        detail.buttons.forEach { action -> Pill(action.title.toString()) { NoteDetail.press(context, action) } }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Pill(text: String, icon: (@Composable () -> Unit)? = null, onHold: (() -> Unit)? = null, onClick: () -> Unit) = Row(
    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer)
        .combinedClickable(role = Role.Button, onLongClick = onHold, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    icon?.invoke()
    Text(text, color = MaterialTheme.colorScheme.onSecondaryContainer, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
