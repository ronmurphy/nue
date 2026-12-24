// SPDX-License-Identifier: GPL-3.0-or-later
package dev.victorialauncher.media

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import dev.nue.glass.PanelStyle
import dev.nue.player.RestingPlayer
import dev.nue.player.Skip
import dev.nue.player.Starter
import dev.nue.player.TimeLine
import dev.nue.player.canSkip
import dev.nue.player.rememberPlayerArt
import dev.nue.player.skipIn
import dev.nue.player.timeLineDp
import dev.victorialauncher.ui.home.LocalNueHome
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import dev.victorialauncher.data.HomeAlignment
import dev.victorialauncher.R
import androidx.compose.ui.res.stringResource

fun isListenerEnabled(context: Context) =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

/** Opens nue's own switch for it; the list of every app only where a phone lacks that page. */
fun askForAccess(context: Context) {
    val own = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
        ComponentName(context, NowPlayingListenerService::class.java).flattenToString(),
    )
    for (intent in listOf(own, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) {
        if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}

/**
 * Brings up whatever is playing, and reports whether anything could be.
 *
 * The launcher intent goes first even though a session may nominate its own activity, which
 * would land on the player's own screen. Sending that PendingIntent starts an activity on
 * behalf of an app that is in the background, which Android drops on sight from 12 onwards
 * unless the sender explicitly grants the privilege — and `send()` reports success either
 * way, so there is no way to notice it went nowhere and fall back. Starting the intent
 * ourselves has no such problem: we are the foreground app. In practice the launcher intent
 * resumes the player's existing task anyway, which is the same screen.
 */
fun openNowPlayingApp(context: Context): Boolean {
    if (!isListenerEnabled(context)) { askForAccess(context); return true }
    val controller = NowPlayingBus.state.value?.controller ?: return Starter.resting?.let { Starter.open(context, it) } ?: false

    context.packageManager.getLaunchIntentForPackage(controller.packageName)?.let { launch ->
        if (runCatching {
                context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
        ) {
            return true
        }
    }

    // Nothing launchable — a background service publishing a session, say. The session's own
    // activity is all that is left, so it is worth a try even knowing it may be dropped.
    val sessionActivity = controller.sessionActivity ?: return false
    return runCatching { sessionActivity.send() }.isSuccess
}

@Composable
fun NowPlayingWidget(
    heightDp: Int = 64,
    contentColor: Color = Color.White,
    alignment: HomeAlignment = HomeAlignment.LEFT,
    /**
     * Draw an empty card when nothing is playing, rather than nothing at all.
     *
     * For edit layout, where the block has a height and paddings to set and silence is no
     * reason to be unable to set them — the card is most often adjusted when it is in the way,
     * which is exactly when music has stopped.
     */
    showPlaceholder: Boolean = false,
    /** The buttons under the song, for where it has half the width. */
    tall: Boolean = false,
    /** The panel it lies on, for the time line to go with. */
    look: PanelStyle = PanelStyle.NONE,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var listenerEnabled by remember { mutableStateOf(isListenerEnabled(context)) }

    // The permission is granted in a separate system Settings screen, so re-check whenever
    // this screen comes back into the foreground instead of only once at first composition.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                listenerEnabled = isListenerEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!listenerEnabled) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .height(heightDp.dp),
            color = contentColor.copy(alpha = 0.08f),
            shape = RoundedCornerShape(16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = contentColor)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.now_playing_enable_access), color = contentColor, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.nue_player_access_detail), color = contentColor.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { askForAccess(context) }) { Text(stringResource(R.string.nue_player_access_allow)) }
            }
        }
        return
    }

    // Null unless something is actually playing, paused or buffering — see the listener
    // service. Nothing to show means nothing is drawn and no space is taken.
    val nowPlaying by NowPlayingBus.state.collectAsState()
    val current = nowPlaying ?: run {
        if (LocalNueHome.current.starters.isNotEmpty()) RestingPlayer(heightDp, contentColor, alignment, tall, modifier)
        else if (showPlaceholder) {
            Surface(
                modifier = modifier.fillMaxWidth().height(heightDp.dp),
                color = contentColor.copy(alpha = 0.08f),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxHeight().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = contentColor.copy(alpha = 0.7f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(R.string.now_playing_placeholder),
                        color = contentColor.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        return
    }

    val scope = rememberCoroutineScope()
    val dismissX = remember(current.controller.sessionToken) { Animatable(0f) }
    val dismissThresholdPx = with(LocalDensity.current) { 120.dp.toPx() }

    // Everything inside scales with the card's height, so resizing it in edit mode grows
    // the artwork, text and controls together.
    // Under each other, the parts keep a size of their own and the height only spaces them.
    val sized = if (tall) 70 else heightDp
    val artSize = (sized * 0.62f).dp
    val titleSp = (sized * 0.22f).coerceIn(11f, 30f).sp
    val artistSp = (sized * 0.17f).coerceIn(9f, 24f).sp

    val nue = LocalNueHome.current.settings
    val progress by NowPlayingBus.progress.collectAsState()
    val book = current.controller.packageName in nue.bookApps
    val skips = book && nue.bookSkips && progress?.let(::canSkip) == true
    val lineDp = timeLineDp()
    val art = rememberPlayerArt(current.controller.packageName, with(LocalDensity.current) { (sized * 0.6f).coerceIn(18f, 64f).dp.roundToPx() })
    // Where it was just sent, until the player says where it is itself: two quick skips are a minute.
    val sent = remember(current.controller.sessionToken) { mutableStateOf<Pair<Long, Long>?>(null) }
    fun position(): Long {
        val now = SystemClock.elapsedRealtime()
        val said = progress ?: return 0
        return sent.value?.takeIf { (_, at) -> said.updatedAt <= at && now - at < 3000 }?.first ?: said.at(now)
    }
    fun seekTo(to: Long) {
        sent.value = to to SystemClock.elapsedRealtime()
        current.controller.transportControls.seekTo(to)
    }
    fun skip(forward: Boolean) {
        val transport = current.controller.transportControls
        when (val way = skipIn(progress ?: return, position(), forward)) {
            is Skip.To -> seekTo(way.position)
            is Skip.Extra -> transport.sendCustomAction(way.action, null)
            Skip.Own -> if (forward) transport.fastForward() else transport.rewind()
            Skip.None -> Unit
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height((heightDp + lineDp).dp)
            .offset { IntOffset(dismissX.value.roundToInt(), 0) }
            .graphicsLayer { alpha = (1f - (dismissX.value / (dismissThresholdPx * 2.5f))).coerceIn(0f, 1f) }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    scope.launch { dismissX.snapTo((dismissX.value + delta).coerceAtLeast(0f)) }
                },
                onDragStopped = { velocity ->
                    if (dismissX.value > dismissThresholdPx || velocity > 1200f) {
                        dismissX.animateTo(dismissThresholdPx * 6f, tween(180))
                        // Stopping the session is as far as an ordinary app can go: playback
                        // ends and the session drops, which collapses this block away.
                        runCatching { current.controller.transportControls.stop() }
                        NowPlayingBus.update(null)
                    } else {
                        dismissX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                    }
                },
            ),
        // No scrim: the block sits on the wallpaper like the favorites above it do, so the
        // only thing separating it from them is its own spacing.
        color = Color.Transparent,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column {
        BoxWithConstraints(Modifier.weight(1f)) {
        // A numeral or a painted tile needs more room than an arrow, where the song's name leaves it.
        val controlGap = (heightDp * 0.10f).coerceIn(6f, 24f).dp
        val usual = (sized * 0.42f).coerceIn(18f, 64f).dp
        val controlSize = if (!skips && art == null) usual else {
            val room = (maxWidth * (if (tall) 0.9f else 0.38f) - controlGap * 2) / 3
            (sized * if (tall) 0.5f else 0.56f).coerceIn(18f, 64f).dp.coerceAtMost(room).coerceAtLeast(usual)
        }
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Mirrored for a right-handed layout so the artwork sits under the favorites'
            // icons rather than opposite them. Centering leaves it alone: a full-width card
            // has nothing to center against.
            val artwork: @Composable () -> Unit = { Box(
                modifier = Modifier.size(artSize),
                contentAlignment = Alignment.Center,
            ) {
                val cover = current.art
                if (cover != null) {
                    Image(
                        bitmap = cover.asImageBitmap(),
                        contentDescription = null,
                        // Cropped, not fitted: album art that isn't square used to letterbox
                        // inside its box and sit visibly smaller than the square it was given.
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp)),
                    )
                } else {
                    Icon(
                        Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = contentColor.copy(alpha = 0.7f),
                        modifier = Modifier.size(artSize * 0.75f),
                    )
                }
            } }
            val details: @Composable RowScope.() -> Unit = { Column(modifier = Modifier.weight(1f)) {
                Text(
                    current.title.ifBlank { stringResource(R.string.now_playing_unknown_title) },
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = titleSp,
                )
                Text(
                    current.artist,
                    color = contentColor.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = artistSp,
                )
            } }
            val controls: @Composable () -> Unit = { Row(
                horizontalArrangement = Arrangement.spacedBy(controlGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val transport = current.controller.transportControls
                val previous = { transport.skipToPrevious() }
                val next = { transport.skipToNext() }
                if (skips) TransportButton(Icons.Filled.Replay30, art?.buttons?.get("replay_30"), stringResource(R.string.nue_book_back), controlSize, contentColor, previous) { skip(false) }
                else TransportButton(Icons.Filled.SkipPrevious, art?.buttons?.get("skip_previous"), stringResource(R.string.now_playing_previous), controlSize, contentColor, onClick = previous)
                TransportButton(
                    if (current.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    art?.buttons?.get(if (current.isPlaying) "pause" else "play_arrow"),
                    stringResource(R.string.now_playing_play_pause),
                    controlSize,
                    contentColor,
                ) {
                    if (current.isPlaying) transport.pause() else transport.play()
                }
                if (skips) TransportButton(Icons.Filled.Forward30, art?.buttons?.get("forward_30"), stringResource(R.string.nue_book_forward), controlSize, contentColor, next) { skip(true) }
                else TransportButton(Icons.Filled.SkipNext, art?.buttons?.get("skip_next"), stringResource(R.string.now_playing_next), controlSize, contentColor, onClick = next)
            } }

            if (tall) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        artwork()
                        Spacer(Modifier.width(10.dp))
                        details()
                    }
                    Spacer(Modifier.height(6.dp))
                    controls()
                }
            } else if (alignment == HomeAlignment.RIGHT) {
                controls()
                Spacer(Modifier.width(12.dp))
                details()
                Spacer(Modifier.width(12.dp))
                artwork()
            } else {
                artwork()
                Spacer(Modifier.width(12.dp))
                details()
                controls()
            }
        }
        }
        if (lineDp > 0) progress?.let { p ->
            TimeLine(
                ::position, p to sent.value, p.duration, current.isPlaying, p.seeks, if (nue.playerLooks) look else PanelStyle.NONE,
                art?.color, contentColor, Modifier.padding(horizontal = 12.dp), ::seekTo,
            )
        }
        }
    }
}

/** [painted] is the button in the icon theme, whole; without it [icon] in [tint]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TransportButton(
    icon: ImageVector,
    painted: ImageBitmap?,
    description: String,
    size: Dp,
    tint: Color,
    onHold: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.size(size).clip(if (painted != null) RoundedCornerShape(size * 0.24f) else CircleShape).combinedClickable(
            role = Role.Button,
            onLongClickLabel = onHold?.let { stringResource(R.string.nue_book_chapter) },
            onLongClick = onHold?.let { hold -> { haptics.performHapticFeedback(HapticFeedbackType.LongPress); hold() } },
            onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (painted != null) Image(painted, description, Modifier.fillMaxSize())
        else Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(size * if (onHold != null) 0.8f else 0.7f))
    }
}
