// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nue.arrange.Unshadowed
import dev.victorialauncher.R
import dev.victorialauncher.data.AppInfo
import dev.victorialauncher.service.HapticUtil
import dev.victorialauncher.ui.common.AppIcon
import dev.victorialauncher.ui.home.NueHome
import dev.victorialauncher.ui.theme.OutlinedText
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt

/** The button in the corner that the pinned apps come out of: press and slide, or tap to leave them out. */
@Composable
fun PinnedCorner(home: NueHome, color: Color, launch: (AppInfo) -> Unit, onBounds: (Rect) -> Unit, modifier: Modifier = Modifier) {
    val apps = home.pinnedApps
    val shape by rememberUpdatedState(home.settings.pinShape)
    val nowApps by rememberUpdatedState(apps)
    val nowLaunch by rememberUpdatedState(launch)
    val view = LocalView.current
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val touched = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val state = home.slide
    val label = stringResource(R.string.nue_pins)
    fun begin() {
        val at = place[0]?.takeIf { it.isAttached } ?: return
        state.begin(nowApps, shape, at.boundsInWindow().center, fromCorner = true, nowLaunch)
    }
    Box(
        // Touched out to the edges of the screen, where a thumb in the corner lands.
        modifier.semantics { role = Role.Button; contentDescription = label; onClick { if (nowApps.isEmpty()) home.choosingPins = true else { begin(); state.stay() }; true } }
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    if (nowApps.isEmpty()) {
                        if (waitForUpOrCancellation() != null) home.choosingPins = true
                        return@awaitEachGesture
                    }
                    begin()
                    if (!state.open) return@awaitEachGesture
                    HapticUtil.tick(view, state.haptics)
                    var moved = false
                    var done = false
                    try {
                        while (!done) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                            change.consume()
                            if (moved) touched[0]?.takeIf { it.isAttached }?.let { at -> state.move(at.localToWindow(change.position), view) }
                            if (!change.pressed) { done = true; if (moved) state.release() else state.stay() }
                        }
                    } finally {
                        if (!done) state.close()
                    }
                }
            }
            .onGloballyPositioned { touched[0] = it }.padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        Box(
            Modifier.size(56.dp).onGloballyPositioned { place[0] = it; onBounds(it.boundsInWindow()) }
                .background(color.copy(alpha = 0.18f), CircleShape),
            Alignment.Center,
        ) { Icon(Icons.Filled.Star, null, Modifier.size(28.dp), tint = color) }
    }
}

/** The apps while they are out, over the dimmed home screen. Always there, so it knows the screen's size. */
@Composable
fun SlideOverlay(home: NueHome) {
    val state = home.slide
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    state.dp = density.density
    state.haptics = home.haptics
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).onGloballyPositioned { state.area = it.boundsInWindow() })
    val plan = state.plan
    val dim by animateFloatAsState(if (plan != null) 0.62f else 0f, tween(140), label = "dim")
    Box(
        Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }
            .graphicsLayer { alpha = 1f }
            .background(Color.Black.copy(alpha = dim))
            .then(if (state.stays) Modifier.pointerInput(Unit) { detectTapGestures { state.close() } } else Modifier),
    ) {
        if (plan == null) return@Box
        BackHandler { state.close() }
        val out = remember(plan) { Animatable(0f) }
        LaunchedEffect(plan) { out.animateTo(1f, tween(150)) }
        val scheme = MaterialTheme.colorScheme
        if (state.fromCorner) At(plan.anchor - origin) {
            Box(Modifier.size(56.dp).background(scheme.primary, CircleShape), Alignment.Center) {
                Icon(Icons.Filled.Star, null, Modifier.size(28.dp), tint = scheme.onPrimary)
            }
        }
        val column = plan.shape == SlideShape.COLUMN
        val stepDp = with(density) { plan.step.toDp().value }
        state.apps.forEachIndexed { i, app ->
            val center = plan.centers.getOrNull(i) ?: return@forEachIndexed
            val hot = state.hot == i
            // In a column the ones next to the thumb swell too, as the alphabet does.
            val near = if (state.hot < 0) 0f else if (column) exp(-((i - state.hot) * (i - state.hot)) / 1.6f) else if (hot) 1f else 0f
            val swell by animateFloatAsState(near, tween(90), label = "swell")
            val base = if (column) min(36f, stepDp - 6f).coerceAtLeast(16f) else 46f
            val largest = if (column) 54f else 62f
            val name = home.nameOf(app)
            val aside = if (column) with(density) { 58.dp.toPx() } * (if (plan.toRight) 1f else -1f) else 0f
            At(plan.anchor - origin, {
                val whole = (center - plan.anchor) * out.value
                translationX = whole.x + aside * swell
                translationY = whole.y
                alpha = out.value
            }) {
                Box(
                    Modifier.size(largest.dp).then(
                        if (!state.stays) Modifier.semantics { contentDescription = name }
                        else Modifier.clip(CircleShape).clickable(onClickLabel = name, role = Role.Button) { state.open(app) }
                            .semantics { contentDescription = name },
                    ),
                    Alignment.Center,
                ) {
                    Box(Modifier.graphicsLayer { val s = (base + (largest - base) * swell) / largest; scaleX = s; scaleY = s }, Alignment.Center) {
                        AppIcon(app, largest.toInt())
                        if (hot && !column) Box(Modifier.size((largest + 10).dp).border(3.dp, scheme.primary, RoundedCornerShape(38)))
                    }
                }
            }
            if (column) {
                val iconEdge = with(density) { (base / 2f + 12f).dp.toPx() }
                At(plan.anchor - origin, {
                    val whole = (center - plan.anchor) * out.value
                    val way = if (plan.toRight) 1f else -1f
                    translationX = whole.x + aside * swell + way * (iconEdge + size.width / 2f + swell * (largest - base).dp.toPx() / 2f)
                    translationY = whole.y
                    alpha = out.value
                }) {
                    // Too close together to all be read: only those around the thumb.
                    if (stepDp >= 22f || near > 0.3f) OutlinedText(
                        name, Color.White, (14 + 8 * near).sp, Modifier.widthIn(max = 200.dp),
                        fontWeight = if (hot) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (state.stays) {
                At(center - origin + Offset(0f, with(density) { 32.dp.toPx() })) {
                    OutlinedText(
                        name, Color.White, 11.sp, Modifier.widthIn(max = 60.dp),
                        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // The name clear of the hand, above the app the thumb is on.
        if (!column) state.apps.getOrNull(state.hot)?.let { app ->
            val center = plan.centers[state.hot]
            val way = (center - plan.anchor).let { it / it.getDistance() }.takeIf { plan.shape == SlideShape.FAN } ?: Offset(0f, -1f)
            At(center - origin, outward = way) {
                Unshadowed { Text(
                    home.nameOf(app), Modifier.background(scheme.primary, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
                    color = scheme.onPrimary, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                ) }
            }
        }
        if (state.stays && state.fromCorner) {
            val away = with(density) { 58.dp.toPx() }
            val left = if (plan.toRight) 1f else -1f
            val at = when (plan.shape) {
                SlideShape.COLUMN -> Offset(left * away, 0f)
                SlideShape.ROW -> Offset(0f, -away)
                else -> Offset(left * away, -away) * 0.72f
            }
            At(plan.anchor - origin + at) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))
                        .clickable(role = Role.Button) { state.close(); home.choosingPins = true },
                    Alignment.Center,
                ) { Icon(Icons.Filled.Edit, stringResource(R.string.nue_pins_choose), Modifier.size(18.dp), tint = Color.White) }
            }
        }
    }
}

/** Puts [content]'s middle at [center], or just past an app there going [outward], no further than the edges of the screen. */
@Composable
private fun At(
    center: Offset, layer: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)? = null, outward: Offset? = null,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier.layout { measurable, constraints ->
            val placed = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(constraints.maxWidth, constraints.maxHeight) {
                var x = (center.x - placed.width / 2f).roundToInt()
                var y = (center.y - placed.height / 2f).roundToInt()
                if (outward != null) {
                    val clear = 40.dp.toPx()
                    x = (x + outward.x * (clear + placed.width / 2f)).roundToInt().coerceIn(0, (constraints.maxWidth - placed.width).coerceAtLeast(0))
                    y = (y + outward.y * (clear + placed.height / 2f)).roundToInt().coerceAtLeast(0)
                }
                if (layer != null) placed.placeWithLayer(x, y, layerBlock = layer) else placed.place(x, y)
            }
        },
    ) { content() }
}
