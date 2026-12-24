// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import dev.victorialauncher.R
import dev.victorialauncher.data.AppInfo
import dev.victorialauncher.data.HomeAlignment
import dev.victorialauncher.media.NowPlayingBus
import dev.victorialauncher.media.TransportButton
import dev.victorialauncher.ui.common.AppIcon
import dev.victorialauncher.ui.common.LocalIconConfig
import dev.victorialauncher.ui.home.LocalNueHome

/** What the row of apps adds to the player's height. */
private const val APPS_DP = 50

/** What the player has under its buttons: the time line while a book plays, the chosen apps while nothing does. */
@Composable
fun playerExtraDp(): Int {
    val playing by NowPlayingBus.state.collectAsState()
    return if (playing != null) timeLineDp() else if (LocalNueHome.current.starters.size > 1) APPS_DP else 0
}

/** The player while nothing plays: what played last, to go on with, and the other apps to start. */
@Composable
fun RestingPlayer(heightDp: Int, color: Color, alignment: HomeAlignment, tall: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val home = LocalNueHome.current
    val apps = home.starters
    LaunchedEffect(Unit) { PlayerMemory.load(context.applicationContext) }
    val saved by PlayerMemory.last.collectAsState()
    val starting by Starter.starting.collectAsState()
    val app = apps.firstOrNull { it.packageName == (starting ?: saved?.packageName) } ?: apps.first()
    val last = saved?.takeIf { it.packageName == app.packageName }
    SideEffect { Starter.resting = app.packageName }
    fun start(one: AppInfo) = Starter.start(context, one.packageName, home.nameOf(one)) { owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }

    val sized = if (tall) 70 else heightDp
    val button = (sized * 0.56f).coerceIn(18f, 64f).dp
    val art = rememberPlayerArt(app.packageName, with(LocalDensity.current) { (sized * 0.6f).coerceIn(18f, 64f).dp.roundToPx() })
    Column(modifier.fillMaxWidth().height((heightDp + playerExtraDp()).dp).padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
            val cover = @Composable {
                val side = (sized * 0.62f).dp
                val picture = last?.art
                if (picture != null) Image(picture.asImageBitmap(), null, Modifier.size(side).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                else Shown { AppIcon(app, side.value.toInt()) }
            }
            val play = @Composable {
                Box(Modifier.size(button), Alignment.Center) {
                    if (starting != null) CircularProgressIndicator(Modifier.size(button * 0.6f), color = color, strokeWidth = 2.dp)
                    else TransportButton(Icons.Filled.PlayArrow, art?.buttons?.get("play_arrow"), stringResource(R.string.nue_start_app, home.nameOf(app)), button, color) { start(app) }
                }
            }
            if (alignment == HomeAlignment.RIGHT) play() else cover()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    last?.title?.ifBlank { null } ?: home.nameOf(app), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = (sized * 0.22f).coerceIn(11f, 30f).sp,
                )
                val left = last?.left?.takeIf { it > 0 && app.packageName in home.settings.bookApps }
                Text(
                    when {
                        starting != null -> stringResource(R.string.nue_start_starting)
                        left != null -> stringResource(R.string.nue_start_left, timeText(left))
                        last != null -> stringResource(R.string.nue_start_continue)
                        else -> stringResource(R.string.nue_start_tap)
                    },
                    color = color.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = (sized * 0.17f).coerceIn(9f, 24f).sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            if (alignment == HomeAlignment.RIGHT) cover() else play()
        }
        if (apps.size > 1) Row(
            Modifier.fillMaxWidth().height(APPS_DP.dp).horizontalScroll(rememberScrollState()),
            Arrangement.spacedBy(6.dp, if (alignment == HomeAlignment.RIGHT) Alignment.End else Alignment.Start), Alignment.CenterVertically,
        ) {
            val round = RoundedCornerShape(13.dp)
            Shown {
                apps.forEach { one ->
                    val name = stringResource(R.string.nue_start_app, home.nameOf(one))
                    Box(
                        Modifier.size(46.dp).clip(round)
                            .border(2.dp, if (one == app) readable(art?.color ?: MaterialTheme.colorScheme.primary, color) else Color.Transparent, round)
                            .clickable(role = Role.Button) { start(one) }.semantics { contentDescription = name },
                        Alignment.Center,
                    ) { AppIcon(one, 36) }
                }
            }
        }
    }
}

/** Icons here even where the home screen shows names alone: there is no name beside them. */
@Composable
private fun Shown(content: @Composable () -> Unit) {
    val config = LocalIconConfig.current
    CompositionLocalProvider(LocalIconConfig provides if (config.showIcons) config else config.copy(showIcons = true), content)
}
