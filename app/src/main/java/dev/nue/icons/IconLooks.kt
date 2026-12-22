// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.icons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.victorialauncher.R
import dev.victorialauncher.data.AppInfo
import dev.victorialauncher.data.NueSettings
import dev.victorialauncher.ui.common.AppIcon
import dev.victorialauncher.ui.common.LocalIconConfig
import dev.victorialauncher.ui.theme.rememberWallpaperIsLight

/** How icons are to be redrawn, or null to leave them as the apps supply them. */
@Composable
fun rememberIconArt(nue: NueSettings): Icons.Spec? {
    val dark = isSystemInDarkTheme()
    val light = rememberWallpaperIsLight()
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    return remember(nue.iconStyle, nue.iconColours, nue.iconEffect, dark, light, accent) {
        if (nue.iconStyle == Icons.ORIGINAL && nue.iconEffect == IconEffects.NONE) null
        else Icons.Spec(nue.iconStyle, nue.iconColours, dark, accent, light, nue.iconEffect)
    }
}

/** Style, colors and effect, each choice shown on one of the user's own apps. */
@Composable
fun IconLooksRow(nue: NueSettings, app: AppInfo?, onUpdate: ((NueSettings) -> NueSettings) -> Unit) {
    Column(Modifier.padding(vertical = 12.dp)) {
        Text(
            stringResource(R.string.nue_icon_style),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Text(
            stringResource(R.string.nue_icon_style_detail),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
        Choices(app, Icons.STYLES, nue.iconStyle, { nue.copy(iconStyle = it) }) { i ->
            onUpdate { it.copy(iconStyle = i) }
        }
        if (nue.iconStyle != Icons.ORIGINAL) {
            Heading(R.string.nue_icon_colours)
            val sets = IconColours.CHOICES
            Choices(app, sets.map { it.second }, sets.indexOfFirst { it.first == nue.iconColours }, { nue.copy(iconColours = sets[it].first) }) { i ->
                onUpdate { it.copy(iconColours = sets[i].first) }
            }
        }
        Heading(R.string.nue_icon_effect)
        val effects = IconEffects.ALL
        Choices(app, effects.map { it.second }, effects.indexOfFirst { it.first == nue.iconEffect }, { nue.copy(iconEffect = effects[it].first) }) { i ->
            onUpdate { it.copy(iconEffect = effects[i].first) }
        }
    }
}

@Composable
private fun Heading(text: Int) = Text(
    stringResource(text),
    style = MaterialTheme.typography.bodyMedium,
    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
)

@Composable
private fun Choices(app: AppInfo?, names: List<String>, selected: Int, look: (Int) -> NueSettings, onPick: (Int) -> Unit) {
    val base = LocalIconConfig.current
    // Opens with the current choice in view.
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (selected - 1).coerceAtLeast(0))
    LazyRow(state = state, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(names) { i, name ->
            val on = i == selected
            val shape = RoundedCornerShape(14.dp)
            val scheme = MaterialTheme.colorScheme
            Column(
                Modifier
                    .width(78.dp)
                    .clip(shape)
                    .background(if (on) scheme.primary.copy(alpha = 0.16f) else Color.Transparent)
                    .border(2.dp, if (on) scheme.primary else Color.Transparent, shape)
                    .clickable { onPick(i) }
                    .padding(vertical = 8.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (app != null) {
                    CompositionLocalProvider(
                        LocalIconConfig provides base.copy(
                            pack = null, overrides = emptyMap(), showIcons = true, themed = false,
                            notificationBadges = false, art = rememberIconArt(look(i)),
                        ),
                    ) { AppIcon(app, 44) }
                }
                Text(
                    name,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    minLines = 2, maxLines = 2,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
