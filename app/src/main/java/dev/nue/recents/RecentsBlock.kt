// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.recents

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nue.arrange.Unshadowed
import dev.nue.cells.brightAccent
import dev.nue.slide.AskForRecents
import dev.nue.slide.ReadRecents
import dev.nue.slide.Recents
import dev.nue.slide.rememberRecents
import dev.victorialauncher.R
import dev.victorialauncher.data.AppInfo
import dev.victorialauncher.data.NueSettings
import dev.victorialauncher.service.HapticUtil
import dev.victorialauncher.ui.common.AppIcon
import dev.victorialauncher.ui.home.NueHome
import dev.victorialauncher.ui.settings.SwitchRow

/**
 * The apps last used, in a grid as large as its cell. Held, one is pinned: it keeps its place while
 * the others go by. [placed] marks what the panel behind it goes around.
 */
@Composable
fun RecentsBlock(home: NueHome, iconDp: Int, color: Color, editing: Boolean, launch: (AppInfo) -> Unit, placed: Modifier, modifier: Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    val settings = home.settings
    ReadRecents(home)
    val recent = rememberRecents(home)
    val byKey = remember(recent) { recent.associateBy { it.key } }
    // One that is hidden or gone keeps its place for when it is back, but is not shown.
    val pins = settings.recentPins.filterKeys { it in home.apps && it !in home.hiddenApps }
    var asking by remember { mutableStateOf(false) }
    if (asking) Unshadowed { AskForRecents { asking = false } }
    BoxWithConstraints(modifier.padding(8.dp), Alignment.Center) {
        if (recent.isEmpty() && pins.isEmpty()) {
            val allowed = remember(home.lastUsed) { Recents.allowed(context) }
            Text(
                stringResource(if (allowed) R.string.nue_recents_none else R.string.nue_recents_missing),
                placed.clip(RoundedCornerShape(20.dp)).then(if (editing || allowed) Modifier else Modifier.clickable { asking = true }).padding(16.dp),
                color, 14.sp, textAlign = TextAlign.Center,
            )
            return@BoxWithConstraints
        }
        val accent = brightAccent()
        val names = settings.recentNames
        val under = with(LocalDensity.current) { 16.sp.toDp() }
        val each = iconDp.dp + 14.dp + if (names) under + 3.dp else 0.dp
        val room = recentsRoom(maxWidth.value - 2 * PAD, maxHeight.value - 2 * PAD, iconDp, each.value, names)
        val places = placeRecents(recent.map { it.key }, pins, room.count)
        Column(placed.fillMaxWidth().padding(PAD.dp)) {
            places.chunked(room.columns).forEach { line ->
                Row(Modifier.fillMaxWidth()) {
                    for (i in 0 until room.columns) Box(Modifier.weight(1f).height(each), Alignment.Center) {
                        val app = line.getOrNull(i)?.let { byKey[it] ?: home.apps[it] } ?: return@Box
                        val at = places.indexOf(app.key)
                        val pinned = app.key in pins
                        val name = home.nameOf(app)
                        val kept = stringResource(R.string.nue_recents_pinned)
                        val hold = stringResource(if (pinned) R.string.nue_recents_unpin else R.string.nue_recents_pin)
                        key(app.key) {
                            Column(
                                if (editing) Modifier.fillMaxSize() else Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).combinedClickable(
                                    role = Role.Button, onLongClickLabel = hold,
                                    onLongClick = {
                                        HapticUtil.tick(view, home.haptics)
                                        home.change(true) { it.copy(recentPins = if (app.key in it.recentPins) it.recentPins - app.key else it.recentPins + (app.key to at)) }
                                    },
                                ) { launch(app) }.semantics(mergeDescendants = true) { contentDescription = name; if (pinned) stateDescription = kept },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Box {
                                    AppIcon(app, iconDp)
                                    if (pinned) Box(
                                        Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(BADGE.dp).background(accent, CircleShape),
                                        Alignment.Center,
                                    ) { Icon(painterResource(R.drawable.ic_tack), null, Modifier.size((BADGE * 0.74f).dp), if (accent.luminance() > 0.4f) Color.Black else Color.White) }
                                }
                                if (names) Text(
                                    name, Modifier.padding(top = 3.dp).padding(horizontal = 2.dp), color, 12.sp, lineHeight = 16.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val PAD = 8
private const val BADGE = 20

/** The block's switch, and whether its apps have names. */
@Composable
fun RecentsSettings(nue: NueSettings, onUpdate: ((NueSettings) -> NueSettings) -> Unit) = Column {
    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }
    if (asking) AskForRecents { asking = false }
    SwitchRow(stringResource(R.string.nue_recents_show), nue.recents) { on ->
        onUpdate { it.copy(recents = on) }
        if (on && !Recents.allowed(context)) asking = true
    }
    if (nue.recents) SwitchRow(stringResource(R.string.nue_recents_names), nue.recentNames) { on -> onUpdate { it.copy(recentNames = on) } }
    Text(
        stringResource(R.string.nue_recents_detail), Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
        style = MaterialTheme.typography.bodySmall,
    )
}
