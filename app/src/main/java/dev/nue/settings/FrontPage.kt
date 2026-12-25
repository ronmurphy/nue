// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.settings

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nue.arrange.wholeScreen
import dev.nue.cells.brightAccent
import dev.nue.clock.ClockStyle
import dev.nue.glass.HomeSection
import dev.nue.glass.PanelStyle
import dev.nue.glass.label
import dev.nue.layouts.CellsSketch
import dev.nue.layouts.LayoutPictures
import dev.nue.intro.Intro
import dev.nue.layouts.LayoutsRow
import dev.nue.layouts.goHome
import dev.victorialauncher.R
import dev.victorialauncher.VictoriaApp
import dev.victorialauncher.data.NueSettings
import dev.victorialauncher.ui.applist.ScrubBand
import dev.victorialauncher.ui.home.LocalNueHome
import dev.victorialauncher.ui.settings.SwitchRow

/** Remembers where the letters stand, for the picture of the home screen; null while they are not there. */
@Composable
fun KeepLetters(band: ScrubBand, left: Boolean, there: Boolean) {
    val home = LocalNueHome.current
    val screen = wholeScreen()
    val wide = with(androidx.compose.ui.platform.LocalDensity.current) { 44.dp.toPx() }
    SideEffect {
        home.lettersAt = if (!there) null
        else Rect(if (left) 0f else screen.width - wide, band.topPx, if (left) wide else screen.width, band.bottomPx)
    }
}

/** The home screen, small: touching a part of it opens the page about it, touching anywhere else edits it. */
@Composable
fun HomePicture(onOpen: (SettingsPage) -> Unit, onEdit: () -> Unit) {
    val context = LocalContext.current
    val home = LocalNueHome.current
    val app = context.applicationContext as VictoriaApp
    val layouts by app.prefs.layouts.collectAsState(initial = null)
    val active = layouts?.active
    val picture by produceState<Bitmap?>(null, active) { value = active?.let { LayoutPictures.load(context, it) } }
    val wallpaper by produceState<Bitmap?>(null) { value = LayoutPictures.wallpaper(context) }
    val screen = wholeScreen()
    // The picture is of the phone upright, so on its side the parts would not be where it shows them.
    val parts = if (screen.width > screen.height) emptyList() else home.parts() +
        listOfNotNull(home.lettersAt?.let { HomePart(SettingsPage.LETTERS, it) }, home.cornerAt?.takeIf { home.showsPins }?.let { HomePart(SettingsPage.PINS, it) })
    val shape = RoundedCornerShape(20.dp)
    val editLabel = stringResource(R.string.nue_front_edit)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            Modifier.height((LocalConfiguration.current.screenHeightDp * 0.5f).coerceIn(220f, 440f).dp)
                .aspectRatio(minOf(screen.width, screen.height) / maxOf(screen.width, screen.height), matchHeightConstraintsFirst = true),
        ) {
            val scale = maxWidth.value / minOf(screen.width, screen.height)
            Box(
                Modifier.fillMaxSize().clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF3B5266), Color(0xFF1B2732))))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .clickable(role = Role.Button, onClick = onEdit).semantics { contentDescription = editLabel },
            ) {
                wallpaper?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                val shot = picture
                if (shot != null) Image(shot.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else home.settings.shownCells?.let { CellsSketch(it) }
            }
            parts.forEachIndexed { i, part ->
                PartOfPicture(part, scale, maxWidth.value, maxHeight.value, named = parts.indexOfFirst { it.page == part.page } == i) { onOpen(part.page) }
            }
        }
        Text(
            stringResource(if (parts.isEmpty()) R.string.nue_front_edit_hint else R.string.nue_front_hint), Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
        )
    }
}

/** All in dp of the picture, which is [wide] by [high]; a finger gets at least [TOUCH] whatever is drawn. */
@Composable
private fun PartOfPicture(part: HomePart, scale: Float, wide: Float, high: Float, named: Boolean, onOpen: () -> Unit) {
    val accent = brightAccent()
    val name = stringResource(part.page.label)
    val edge = 3f
    val left = (part.box.left * scale - 2).coerceIn(edge, wide - edge)
    val top = (part.box.top * scale - 2).coerceIn(edge, high - edge)
    val right = (part.box.right * scale + 2).coerceIn(left, wide - edge)
    val bottom = (part.box.bottom * scale + 2).coerceIn(top, high - edge)
    val touchW = maxOf(right - left, TOUCH)
    val touchH = maxOf(bottom - top, TOUCH)
    val touchX = ((left + right - touchW) / 2).coerceIn(0f, maxOf(0f, wide - touchW))
    val touchY = ((top + bottom - touchH) / 2).coerceIn(0f, maxOf(0f, high - touchH))
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.offset(left.dp, top.dp).size((right - left).dp, (bottom - top).dp)) {
        Box(Modifier.fillMaxSize().border(1.5.dp, accent, shape))
        // The letters' own at their head would lie on the apps' name. The star says what it is.
        val at = when (part.page) { SettingsPage.LETTERS -> Alignment.CenterEnd; else -> Alignment.TopEnd }
        if (named && part.page != SettingsPage.PINS) Text(
            if (part.page == SettingsPage.LETTERS) "A-Z" else if (part.page == SettingsPage.APPS) stringResource(R.string.nue_background_apps) else name,
            Modifier.align(at).wrapContentSize(at, unbounded = true).offset(y = if (at == Alignment.TopEnd) (-7).dp else 0.dp)
                .background(accent, RoundedCornerShape(50)).padding(horizontal = 7.dp, vertical = 1.dp).clearAndSetSemantics {},
            color = Color.Black, fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
    }
    Box(
        Modifier.offset(touchX.dp, touchY.dp).size(touchW.dp, touchH.dp).clip(shape)
            .clickable(role = Role.Button, onClick = onOpen).semantics { contentDescription = name },
    )
}

private const val TOUCH = 44f

@Composable
fun Card(content: @Composable ColumnScope.() -> Unit) = Surface(
    shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth(),
) { Column(content = content) }

@Composable
private fun Line() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

/** A way to a page: how it is set now beside its name, or what it is about under it. */
@Composable
fun PageRow(label: String, value: String? = null, about: String? = null, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        about?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)) }
    }
    value?.let {
        Text(
            it, Modifier.padding(start = 12.dp).widthIn(max = 160.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    Icon(
        Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, modifier = Modifier.padding(start = 10.dp).size(14.dp),
        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
    )
}

/** What people change most, each with how it is now, under the picture. */
@Composable
fun Everyday(
    nue: NueSettings, icons: String, textSize: Int, others: Int, onUpdate: ((NueSettings) -> NueSettings) -> Unit,
    onOpen: (SettingsPage) -> Unit, onEdit: () -> Unit, onEverything: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    LayoutsRow()
    Card {
        PageRow(stringResource(R.string.nue_front_edit), onClick = onEdit)
        Line()
        val clock = when (nue.shownClock) {
            ClockStyle.OFF -> R.string.nue_clock_off
            ClockStyle.LINES -> R.string.nue_clock_lines
            ClockStyle.TALL -> R.string.nue_clock_tall
        }
        PageRow(stringResource(SettingsPage.CLOCK.label), stringResource(clock)) { onOpen(SettingsPage.CLOCK) }
        Line()
        PageRow(stringResource(SettingsPage.ICONS.label), icons) { onOpen(SettingsPage.ICONS) }
        Line()
        PageRow(stringResource(SettingsPage.TEXT.label), textSize.toString()) { onOpen(SettingsPage.TEXT) }
        Line()
        val behind = nue.backgrounds[HomeSection.APPS]?.style ?: PanelStyle.NONE
        PageRow(stringResource(SettingsPage.BACKGROUNDS.label), stringResource(behind.label)) { onOpen(SettingsPage.BACKGROUNDS) }
        Line()
        SwitchRow(stringResource(R.string.nue_widgets), nue.showWidgets) { on -> onUpdate { it.copy(showWidgets = on) } }
        Line()
        PageRow(stringResource(SettingsPage.PINS.label), stringResource(if (nue.showPins) nue.star.label else R.string.nue_slide_off)) { onOpen(SettingsPage.PINS) }
        Line()
        SwitchRow(stringResource(R.string.nue_search_bar), nue.searchBar) { on -> onUpdate { it.copy(searchBar = on) } }
    }
    Card { PageRow(stringResource(R.string.nue_front_all), about = stringResource(R.string.nue_front_all_about, others), onClick = onEverything) }
    Card { PageRow(stringResource(SettingsPage.PHONE.label), about = stringResource(SettingsPage.PHONE.about)) { onOpen(SettingsPage.PHONE) } }
    val context = LocalContext.current
    Card { PageRow(stringResource(R.string.nue_intro_again), about = stringResource(R.string.nue_intro_again_about)) { Intro.choosing = true; goHome(context) } }
}

/** Every page there is, with what is in it. */
@Composable
fun AllPages(onOpen: (SettingsPage) -> Unit) = Card {
    SettingsPage.entries.forEachIndexed { i, page ->
        if (i > 0) Line()
        PageRow(stringResource(page.label), about = stringResource(page.about)) { onOpen(page) }
    }
}
