// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.glass

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.nue.cells.Cells
import dev.victorialauncher.R
import dev.victorialauncher.data.NueSettings
import dev.victorialauncher.ui.home.EditReturn
import dev.victorialauncher.ui.home.NueHome
import dev.victorialauncher.ui.settings.ColorPickerDialog
import dev.victorialauncher.ui.settings.SettingsLinkRow
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@get:StringRes
val HomeSection.label: Int
    get() = when (this) {
        HomeSection.CLOCK -> R.string.nue_clock
        HomeSection.WIDGETS -> R.string.nue_widgets
        HomeSection.NOW_PLAYING -> R.string.nue_background_now_playing
        HomeSection.APPS -> R.string.nue_background_apps
        HomeSection.RECENTS -> R.string.nue_star_recent_title
    }

@get:StringRes
val PanelStyle.label: Int
    get() = when (this) {
        PanelStyle.NONE -> R.string.nue_background_none
        PanelStyle.SOLID -> R.string.nue_background_solid
        PanelStyle.SOFT -> R.string.nue_background_soft
        PanelStyle.AERO -> R.string.nue_background_aero
        PanelStyle.LIQUID -> R.string.nue_background_liquid
    }

/** The background's own color, or a tint of the wallpaper on the far side of the text from it. */
@Composable
fun panelTint(color: Int?, textColor: Color): Color {
    if (color != null) return Color(color)
    val light = textColor.luminance() < 0.5f
    val shade = Color(LocalContext.current.getColor(if (light) android.R.color.system_accent1_100 else android.R.color.system_accent1_800))
    return if (light) lerp(shade, Color.White, 0.55f) else lerp(shade, Color.Black, 0.35f)
}

/** The text's color, unless the background was given a color it could not be read on. */
fun textOn(background: SectionBackground?, textColor: Color): Color {
    val color = background?.color?.takeIf { background.style != PanelStyle.NONE && background.opacity >= 40 } ?: return textColor
    val behind = Color(color).luminance()
    val text = textColor.luminance()
    val contrast = (max(behind, text) + 0.05f) / (min(behind, text) + 0.05f)
    return if (contrast >= 3.5f) textColor else if (behind > 0.18f) Color(0xFF10161C) else Color.White
}

/** Loads the copy of the wallpaper while something needs it, and drops it once the wallpaper is another. */
@Composable
fun KeepGlassPicture(home: NueHome) {
    val context = LocalContext.current
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }
    val blurs = (home.settings.backgrounds.values + home.settings.slidePanel + home.settings.shownCells?.list.orEmpty().mapNotNull { it.style.look }).filter { it.style.usesPicture }.map { it.blur }.toSet()
    // The swatches in the sheet show every style, whichever are in use.
    val choosing = home.editing != null || home.choosingLook
    val wanted = if (choosing) blurs + PanelStyle.entries.filter { it.usesPicture }.map { it.blur } else blurs
    LaunchedEffect(wanted.isEmpty(), resumed, home.pictureTick) {
        // Where nue may read the wallpaper, a new one is followed without anyone picking it.
        if (wanted.isNotEmpty() && GlassPicture.fileNow(context) == null) GlassPicture.copyWallpaper(context)
        val file = if (wanted.isEmpty()) null else GlassPicture.fileNow(context)
        val key = file?.let { "${it.name}:${it.lastModified()}" }
        if (key != home.pictureKey) {
            home.picture = file?.let { GlassPicture.load(context, it) }
            home.pictureKey = key.takeIf { home.picture != null }
        }
    }
    LaunchedEffect(home.picture, wanted, choosing) { home.picture?.prepare(wanted, more = choosing) }
}

/**
 * Copies the wallpaper, first asking for the access Android wants for that. Whoever would rather
 * not give it picks the picture, and says whether to set it too. Call what it returns to begin.
 */
@Composable
fun rememberGlassPicker(onSetting: () -> Unit = {}, onPicked: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf<Uri?>(null) }
    var asking by remember { mutableStateOf(false) }
    var sent by rememberSaveable { mutableStateOf(false) }
    fun copy() {
        scope.launch {
            if (GlassPicture.copyWallpaper(context, again = true)) onPicked()
            else Toast.makeText(context, R.string.nue_glass_failed, Toast.LENGTH_LONG).show()
        }
    }
    LifecycleResumeEffect(Unit) {
        if (sent) { sent = false; if (GlassPicture.canRead()) copy() }
        onPauseOrDispose { }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { chosen = it }
    fun use(uri: Uri, set: Boolean) {
        chosen = null
        if (set) onSetting()
        scope.launch {
            if (GlassPicture.pick(context, uri, set)) onPicked()
            else Toast.makeText(context, R.string.nue_glass_failed, Toast.LENGTH_LONG).show()
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.nue_glass_access_title)) },
        text = { Text(stringResource(R.string.nue_glass_access_body)) },
        confirmButton = {
            TextButton({ asking = false; sent = openFileAccess(context) }) { Text(stringResource(R.string.nue_glass_access_yes)) }
        },
        dismissButton = {
            TextButton({ asking = false; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text(stringResource(R.string.nue_glass_access_no))
            }
        },
    )
    chosen?.let { uri ->
        AlertDialog(
            onDismissRequest = { chosen = null },
            title = { Text(stringResource(R.string.nue_glass_set_title)) },
            text = { Text(stringResource(R.string.nue_glass_set_body)) },
            confirmButton = { TextButton({ use(uri, true) }) { Text(stringResource(R.string.nue_glass_set_yes)) } },
            dismissButton = { TextButton({ use(uri, false) }) { Text(stringResource(R.string.nue_glass_set_no)) } },
        )
    }
    return {
        when {
            GlassPicture.isLive(context) -> Toast.makeText(context, R.string.nue_glass_live, Toast.LENGTH_LONG).show()
            GlassPicture.canRead() -> copy()
            else -> asking = true
        }
    }
}

/** Android's own page for "All files access"; some makers only have the list of every app. */
private fun openFileAccess(context: Context): Boolean = listOf(
    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", context.packageName, null)),
    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
).any { runCatching { context.startActivity(it) }.isSuccess }

/** The row in Settings that gives nue the wallpaper's picture. */
@Composable
fun GlassPictureRow() {
    val context = LocalContext.current
    var looked by remember { mutableIntStateOf(0) }
    val state = remember(looked) {
        when {
            GlassPicture.fileNow(context) != null -> R.string.nue_glass_have
            GlassPicture.isStale(context) -> R.string.nue_glass_stale
            else -> R.string.nue_glass_need
        }
    }
    SettingsLinkRow(stringResource(R.string.nue_glass_picture), stringResource(state), rememberGlassPicker(onPicked = { looked++ }))
}

/** Everything about one section's background, over the home screen it is changing. */
@Composable
fun BackgroundSheet(section: HomeSection, home: NueHome, textColor: Color, screen: Size, onClose: () -> Unit, modifier: Modifier = Modifier) {
    // In cells, each has a look of its own.
    val cell = home.settings.shownCells?.let { all -> home.cells.selected?.let(all::get) }
    BackgroundSheet(
        stringResource(section.label), cell?.style?.look ?: home.settings.looks[section] ?: SectionBackground(), home, textColor, screen,
        { value, save ->
            home.change(save) { s ->
                if (cell == null) s.copy(backgrounds = s.backgrounds + (section to value))
                else s.copy(cells = s.cells?.change(cell.id) { it.copy(style = it.style.copy(look = value)) })
            }
        },
        onSetting = { EditReturn.mark(section) }, onClose, modifier,
        everywhere = { value ->
            home.change(true) { s ->
                s.copy(
                    backgrounds = HomeSection.entries.associateWith { value },
                    cells = s.cells?.let { all -> Cells(all.list.map { it.copy(style = it.style.copy(look = null)) }) },
                )
            }
            onClose()
        },
    )
}

/** The same for any [background]: [onSet] is given each change, and whether to save it yet. */
@Composable
fun BackgroundSheet(
    name: String, background: SectionBackground, home: NueHome, textColor: Color, screen: Size,
    onSet: (SectionBackground, Boolean) -> Unit, onSetting: () -> Unit, onClose: () -> Unit,
    modifier: Modifier = Modifier, everywhere: ((SectionBackground) -> Unit)? = null,
) {
    fun set(value: SectionBackground, save: Boolean = true) = onSet(value, save)
    val pick = rememberGlassPicker(onSetting = onSetting) { home.pictureTick++ }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickingColor by remember { mutableStateOf(false) }
    Surface(
        modifier.fillMaxWidth().padding(12.dp).pointerInput(Unit) { detectTapGestures { } },
        shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp,
    ) {
        Column(
            Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.nue_background_behind, name), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClose) { Icon(Icons.Filled.Close, stringResource(R.string.action_done)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PanelStyle.entries.forEach { style ->
                    Swatch(style, background, home.picture, textColor, screen, Modifier.weight(1f)) {
                        if (style != background.style) set(background.restyled(style))
                    }
                }
            }
            if (background.style != PanelStyle.NONE) {
                if (background.style.usesPicture && home.picture == null) Column {
                    Text(stringResource(R.string.nue_glass_why), style = MaterialTheme.typography.bodySmall)
                    TextButton(pick) { Text(stringResource(R.string.nue_glass_pick)) }
                }
                Amount(R.string.nue_background_opacity, background.opacity, 100, "%", { set(background.copy(opacity = it), false) }) { home.save() }
                if (background.style.usesPicture) {
                    Amount(R.string.nue_background_blur, background.blur, 100, "%", { set(background.copy(blur = it), false) }) { home.save() }
                }
                Amount(R.string.nue_background_corners, background.cornersDp, SectionBackground.MAX_CORNERS, "", { set(background.copy(cornersDp = it), false) }) { home.save() }
                Row(Modifier.padding(vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Text(stringResource(R.string.nue_background_color), Modifier.weight(1f), fontSize = 14.sp)
                    val given = listOf(null to R.string.nue_background_color_auto, WHITE to R.string.nue_background_color_white, BLACK to R.string.nue_background_color_black)
                    given.forEach { (color, label) ->
                        Dot(panelTint(color, textColor), background.color == color, stringResource(label)) { set(background.copy(color = color)) }
                    }
                    val own = background.color?.takeIf { it != WHITE && it != BLACK }
                    Dot(own?.let { Color(it) } ?: Color.Transparent, own != null, stringResource(R.string.nue_background_color_own), own == null) { pickingColor = true }
                }
                if (background.style.usesPicture && home.picture != null) {
                    TextButton(pick) { Text(stringResource(R.string.nue_glass_again)) }
                    if (remember(home.picture) { GlassPicture.mayBeOff(context) }) TextButton({
                        onSetting()
                        scope.launch {
                            if (GlassPicture.setCopy(context)) home.pictureTick++
                            else Toast.makeText(context, R.string.nue_glass_failed, Toast.LENGTH_LONG).show()
                        }
                    }) { Text(stringResource(R.string.nue_glass_align)) }
                }
            }
            if (everywhere != null) OutlinedButton(
                { everywhere(background) },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            ) { Text(stringResource(if (background.style == PanelStyle.NONE) R.string.nue_background_nowhere else R.string.nue_background_everywhere)) }
        }
    }
    if (pickingColor) ColorPickerDialog(
        (background.color?.let { Color(it) } ?: panelTint(null, textColor)).toArgb(),
        { set(background.copy(color = it)); pickingColor = false }, { pickingColor = false },
    )
}

private const val WHITE = 0xFFFFFFFF.toInt()
private const val BLACK = 0xFF000000.toInt()

/** A style as it looks over this very bit of the wallpaper. */
@Composable
private fun Swatch(
    style: PanelStyle, current: SectionBackground, picture: GlassPicture?, textColor: Color, screen: Size,
    modifier: Modifier, onClick: () -> Unit,
) {
    val selected = current.style == style
    val accent = MaterialTheme.colorScheme.primary
    var origin by remember { mutableStateOf(Offset.Zero) }
    val shown = if (selected) current else current.restyled(style)
    val tint = panelTint(shown.color, textColor)
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .border(if (selected) 3.dp else 1.dp, if (selected) accent else accent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                .padding(5.dp).clip(RoundedCornerShape(10.dp))
                .onGloballyPositioned { origin = it.positionInWindow() }
                .drawBehind {
                    if (style == PanelStyle.NONE) return@drawBehind
                    val whole = Rect(Offset.Zero, size)
                    // Something to see through to, where the panel does not cover.
                    drawPanel(SectionBackground(PanelStyle.LIQUID, 0, 0, 0), whole.inflate(24f), tint, picture, origin, screen)
                    drawPanel(shown.copy(cornersDp = min(shown.cornersDp, 10)), whole.deflate(4.dp.toPx()), tint, picture, origin, screen)
                },
        )
        Text(
            stringResource(style.label), fontSize = 12.sp, maxLines = 1, textAlign = TextAlign.Center,
            fontWeight = if (selected) FontWeight.Bold else null, color = if (selected) accent else Color.Unspecified,
        )
    }
}

@Composable
private fun Amount(@StringRes label: Int, value: Int, most: Int, unit: String, onChange: (Int) -> Unit, onDone: () -> Unit) {
    val name = stringResource(label)
    var at by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(0.3f), fontSize = 14.sp)
        Slider(
            at, { at = it; if (it.roundToInt() != value) onChange(it.roundToInt()) },
            Modifier.weight(0.56f).semantics { contentDescription = name },
            valueRange = 0f..most.toFloat(), onValueChangeFinished = onDone,
        )
        Text("$value$unit", Modifier.weight(0.14f), fontSize = 14.sp, textAlign = TextAlign.End)
    }
}

@Composable
private fun Dot(color: Color, selected: Boolean, label: String, own: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(color)
            .border(if (selected) 3.dp else 1.dp, if (selected) scheme.primary else scheme.onSurface.copy(alpha = 0.4f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        Alignment.Center,
    ) { if (own) Icon(Icons.Filled.Edit, null, Modifier.size(16.dp)) }
}
