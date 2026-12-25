// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.nue.arrange.Unshadowed
import dev.nue.arrange.wholeScreen
import dev.nue.glass.PanelStyle
import dev.nue.glass.drawPanel
import dev.nue.glass.panelTint
import dev.nue.glass.textOn
import dev.victorialauncher.BuildConfig
import dev.victorialauncher.R
import dev.victorialauncher.data.AppInfo
import dev.victorialauncher.service.HapticUtil
import dev.victorialauncher.ui.common.AppIcon
import dev.victorialauncher.ui.home.NueHome
import dev.victorialauncher.ui.theme.OutlinedText
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** The button in the corner that the pinned apps come out of: press and slide, or tap to leave them out. */
@Composable
fun PinnedCorner(home: NueHome, color: Color, launch: (AppInfo) -> Unit, onBounds: (Rect) -> Unit, modifier: Modifier = Modifier) {
    val mode = home.settings.star
    // All of it only while there is something to be recent.
    val recent = if (mode == StarApps.PINNED) emptyList() else remember(home.lastUsed, home.apps, home.hiddenApps) {
        recentApps(home.lastUsed, home.apps.values, home.hiddenApps, BuildConfig.APPLICATION_ID)
    }
    val star = starred(mode, recent, home.pinnedApps)
    val nowRecents by rememberUpdatedState(star.recents)
    val apps = star.apps
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    if (asking) AskForRecents { asking = false }
    if (mode != StarApps.PINNED) LifecycleResumeEffect(mode) {
        val reading = scope.launch { home.lastUsed = Recents.lastUsed(context) }
        onPauseOrDispose { reading.cancel() }
    }
    val whenEmpty by rememberUpdatedState {
        when {
            mode == StarApps.PINNED -> home.choosingPins = true
            !Recents.allowed(context) -> asking = true
            mode == StarApps.BOTH -> home.choosingPins = true
            else -> Toast.makeText(context, R.string.nue_recents_none, Toast.LENGTH_SHORT).show()
        }
    }
    val shape by rememberUpdatedState(home.settings.pinShape)
    val nowApps by rememberUpdatedState(apps)
    val nowLaunch by rememberUpdatedState(launch)
    val view = LocalView.current
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val touched = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val state = home.slide
    val label = stringResource(mode.title)
    val nowLabel by rememberUpdatedState(label)
    fun begin() {
        val at = place[0]?.takeIf { it.isAttached } ?: return
        state.begin(nowApps, shape, at.boundsInWindow().center, fromCorner = true, nowLabel, nowLaunch, nowRecents)
    }
    Box(
        // Touched out to the edges of the screen, where a thumb in the corner lands.
        modifier.semantics { role = Role.Button; contentDescription = label; onClick { if (nowApps.isEmpty()) whenEmpty() else { begin(); state.stay() }; true } }
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    if (nowApps.isEmpty()) {
                        if (waitForUpOrCancellation() != null) whenEmpty()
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
        ) { Icon(painterResource(mode.icon), null, Modifier.size(28.dp), tint = color) }
    }
}

/** The apps while they are out, over the dimmed home screen. Always there, so it knows the screen's size. */
@Composable
fun SlideOverlay(home: NueHome, contentColor: Color) {
    val state = home.slide
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    state.dp = density.density
    state.haptics = home.haptics
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).onGloballyPositioned { state.area = it.boundsInWindow() })
    val plan = state.plan
    val dim by animateFloatAsState(if (plan != null || home.panelPath.isNotEmpty()) 0.62f else 0f, tween(140), label = "dim")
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
        val look = home.settings.slidePanel
        // Glass shows the wallpaper as it is, so what can be read on that can be read here too.
        // Anything else lies over the darkened home screen.
        val ground = if (home.slideHides) contentColor else Color.White
        val ink = if (plan.panel == null || look.style == PanelStyle.NONE) Color.White else textOn(look, ground)
        val dock = plan.shape == SlideShape.DOCK
        val grid = plan.shape == SlideShape.GRID
        val dockSize = with(density) { min(46.dp.toPx(), plan.step - 8.dp.toPx()) }
        val rise by animateFloatAsState(if (dock && state.hot >= 0) 1f else 0f, tween(110), label = "rise")
        val swells = if (dock) plan.swell(state.finger.x, rise, dockSize, state.area.left + 16 * density.density, state.area.right - 16 * density.density) else emptyList()
        // The recent apps near the thumb and the pinned ones further out.
        val rings = state.recents > 0 && plan.inner > 0
        plan.panel?.let { rest ->
            val tint = panelTint(look.color, ground)
            val screen = wholeScreen()
            val shown = if (plan.round) look.copy(cornersDp = ROUND) else look
            Box(Modifier.fillMaxSize().drawBehind {
                val whole = if (!dock) rest else {
                    val past = 9.dp.toPx() + dockSize / 2f
                    Rect(min(rest.left, swells.first().x - past * swells.first().scale), rest.top, max(rest.right, swells.last().x + past * swells.last().scale), rest.bottom)
                }
                // Out of the thumb, redrawn at each size: scaled, the glass would slip from the wallpaper.
                fun grown(at: Float, from: Float) = from + (at - from) * out.value
                val box = Rect(
                    grown(whole.left, plan.anchor.x), grown(whole.top, plan.anchor.y), grown(whole.right, plan.anchor.x), grown(whole.bottom, plan.anchor.y),
                ).translate(-origin)
                drawPanel(shown, box, tint, home.picture, origin, screen)
                if (rings) drawCircle(
                    ink.copy(alpha = 0.55f), plan.between * out.value, plan.anchor - origin,
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))),
                )
            })
            if (grid) {
                // The name over the grid is the app's while the thumb covers its own.
                val hot = state.apps.getOrNull(state.hot)
                At(Offset(rest.center.x, rest.top + with(density) { (GRID_TITLE / 2f + 4f).dp.toPx() }) - origin, { alpha = out.value }) {
                    OutlinedText(
                        hot?.let { home.nameOf(it) } ?: state.title, ink, 17.sp,
                        Modifier.widthIn(max = with(density) { rest.width.toDp() } - 96.dp),
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (state.fromCorner) At(plan.anchor - origin) {
            Box(Modifier.size(56.dp).background(scheme.primary, CircleShape), Alignment.Center) {
                Icon(painterResource(home.settings.star.icon), null, Modifier.size(28.dp), tint = scheme.onPrimary)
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
            val swollen = swells.getOrNull(i)
            val base = when {
                column -> min(36f, stepDp - 6f).coerceAtLeast(16f)
                dock -> dockSize / density.density
                grid -> min(GRID_ICON.toFloat(), with(density) { plan.rowStep.toDp().value } - 30f).coerceAtLeast(18f)
                plan.inner > 0 -> 42f
                else -> 46f
            }
            val largest = when {
                column -> 54f
                dock -> base * (1f + DOCK_SWELL)
                grid -> base * 1.12f
                plan.inner > 0 -> 56f
                else -> 62f
            }
            val lift = if (grid) with(density) { 9.dp.toPx() } else 0f
            if (grid && hot) At(center - origin) {
                Box(
                    Modifier.size((stepDp - 4f).dp, with(density) { plan.rowStep.toDp() } - 2.dp)
                        .background(scheme.primary, RoundedCornerShape(16.dp)),
                )
            }
            val name = home.nameOf(app)
            val aside = if (column) with(density) { 58.dp.toPx() } * (if (plan.toRight) 1f else -1f) else 0f
            At(plan.anchor - origin, {
                val whole = (Offset(swollen?.x ?: center.x, center.y - lift) - plan.anchor) * out.value
                translationX = whole.x + aside * swell
                // On a shelf they grow upwards.
                translationY = whole.y - (swollen?.let { dockSize * (it.scale - 1f) / 2f } ?: 0f)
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
                    Box(Modifier.graphicsLayer { val s = base * (swollen?.scale ?: (1f + (largest / base - 1f) * swell)) / largest; scaleX = s; scaleY = s }, Alignment.Center) {
                        AppIcon(app, largest.toInt())
                        if (hot && !column && !dock && !grid) Box(Modifier.size((largest + 10).dp).border(3.dp, scheme.primary, RoundedCornerShape(38)))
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
            } else if (grid || state.stays) {
                val under = if (grid) base / 2f + 2f else if (dock) base / 2f + 16f else base / 2f + 9f
                val most = if (grid || dock) stepDp - 4f else 60f
                if (most >= 38f) At(center - origin + Offset(0f, with(density) { under.dp.toPx() }), { alpha = out.value }) {
                    if (grid && hot) Unshadowed {
                        Text(name, Modifier.widthIn(max = most.dp), scheme.onPrimary, 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else OutlinedText(
                        name, if (dock) Color.White else ink, 11.sp, Modifier.widthIn(max = most.dp),
                        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // Which ring is which, where the apps have no names under them.
        if (rings && !state.stays) for ((ring, name) in listOf(plan.centers.take(plan.inner) to R.string.nue_star_recent, plan.centers.drop(plan.inner) to R.string.nue_star_pinned)) {
            At(ring.maxBy { it.y } + Offset(0f, with(density) { 40.dp.toPx() }) - origin, { alpha = out.value }) {
                Unshadowed { Text(
                    stringResource(name), Modifier.background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(9.dp)).padding(horizontal = 7.dp, vertical = 1.dp),
                    Color.White, 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                ) }
            }
        }
        // The name clear of the hand, above the app the thumb is on.
        if (!column && !grid) state.apps.getOrNull(state.hot)?.let { app ->
            val center = swells.getOrNull(state.hot)?.let { Offset(it.x, plan.centers[state.hot].y - dockSize * (it.scale - 1f)) } ?: plan.centers[state.hot]
            val way = (center - plan.anchor).let { it / it.getDistance() }.takeIf { plan.shape == SlideShape.FAN } ?: Offset(0f, -1f)
            // Past the far ring too, whose apps it would lie on.
            val clear = if (state.hot < plan.inner) plan.anchor + way * plan.centers.drop(plan.inner).maxOf { (it - plan.anchor).getDistance() } else center
            At(clear - origin, outward = way) {
                Unshadowed { Text(
                    home.nameOf(app), Modifier.background(scheme.primary, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
                    color = scheme.onPrimary, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                ) }
            }
        }
        if (state.stays && state.fromCorner && home.settings.star != StarApps.RECENT) {
            val away = with(density) { 58.dp.toPx() }
            val left = if (plan.toRight) 1f else -1f
            // On the circle or the grid; beside the others, over the darkened screen.
            val pen = if (plan.round || grid) ink else Color.White
            val at = when (plan.shape) {
                SlideShape.COLUMN -> Offset(left * away, 0f)
                SlideShape.ROW -> Offset(0f, -away)
                SlideShape.DOCK -> Offset(left * away, 0f)
                SlideShape.GRID -> plan.panel!!.let { Offset(it.right, it.top) + Offset(-26f, 24f) * density.density - plan.anchor }
                else -> Offset(left * away, -away) * 0.72f
            }
            At(plan.anchor - origin + at) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(pen.copy(alpha = 0.2f))
                        .clickable(role = Role.Button) { state.close(); home.choosingPins = true },
                    Alignment.Center,
                ) { Icon(Icons.Filled.Edit, stringResource(R.string.nue_pins_choose), Modifier.size(18.dp), tint = pen) }
            }
        }
    }
}

/** Rounder than anything is large. */
private const val ROUND = 9999

/** Lets the home screen fade behind apps that are out on something it can be seen through. */
fun Modifier.fadesBehind(home: NueHome): Modifier = composed {
    val shown by animateFloatAsState(if ((home.slide.open || home.panelPath.isNotEmpty()) && !home.slideHides) 0.2f else 1f, tween(140), label = "behind")
    graphicsLayer { alpha = shown }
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
