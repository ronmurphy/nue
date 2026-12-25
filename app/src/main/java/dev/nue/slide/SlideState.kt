// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import dev.victorialauncher.data.AppInfo
import dev.victorialauncher.service.HapticUtil

/** The apps that are out around a thumb, and which of them it is on. One at a time on the whole screen. */
class SlideState {
    var apps by mutableStateOf<List<AppInfo>>(emptyList())
        private set
    var plan by mutableStateOf<SlidePlan?>(null)
        private set
    var hot by mutableStateOf(-1)
        private set
    /** Left out after a plain tap, to be tapped instead of slid to. */
    var stays by mutableStateOf(false)
        private set
    /** Whether these are the pinned apps, whose button stays lit. */
    var fromCorner by mutableStateOf(false)
        private set
    /** How many of the apps, from the first, are there for having been used last. */
    var recents by mutableStateOf(0)
        private set
    /** What the apps belong to, over a grid of them. */
    var title by mutableStateOf("")
        private set
    /** Where the thumb is, for the dock to swell under. */
    var finger by mutableStateOf(Offset.Zero)
        private set
    /** The part of the window apps may be put in, kept up to date by the overlay. */
    var area by mutableStateOf(Rect.Zero)
    var dp = 1f
    var haptics = true
    private var launch: (AppInfo) -> Unit = {}

    val open: Boolean get() = plan != null

    fun begin(apps: List<AppInfo>, shape: SlideShape, anchor: Offset, fromCorner: Boolean, title: String, launch: (AppInfo) -> Unit, recents: Int = 0) {
        if (apps.isEmpty() || area.isEmpty) return
        this.recents = recents
        this.fromCorner = fromCorner
        this.launch = launch
        hot = -1
        stays = false
        this.title = title
        finger = anchor
        val wanted = if (shape == SlideShape.AUTO && !fromCorner) SlideShape.GRID else shape
        val next = planSlide(wanted, apps.size, anchor, area, dp, corner = fromCorner, split = split(apps.size))
        this.apps = if (next.shape == SlideShape.FAN) middleFirst(apps.take(recents)) + apps.drop(recents) else apps
        plan = next
    }

    /** Only with others next to them do the recent ones need a ring of their own. */
    private fun split(count: Int) = if (recents < count) recents else 0

    fun move(finger: Offset, view: View) {
        val next = plan?.pick(finger, dp) ?: return
        this.finger = finger
        if (next == hot) return
        hot = next
        if (next >= 0) HapticUtil.tick(view, haptics)
    }

    fun stay() {
        val now = plan ?: return
        hot = -1
        stays = true
        plan = planSlide(now.shape, apps.size, now.anchor, area, dp, named = true, corner = fromCorner, split = split(apps.size))
    }

    fun close() { plan = null; hot = -1; stays = false }

    fun open(app: AppInfo) { close(); launch(app) }

    /** Lets go: opens the app under the thumb, if there is one. */
    fun release() {
        val app = apps.getOrNull(hot)
        if (app != null) open(app) else close()
    }
}

/** How long a group is pressed before its apps come out: longer than a tap, shorter than waiting. */
private const val PRESS_MS = 180L

/**
 * Press, slide to an app, let go. Watches the touch before the row's own tap and long press do, and
 * takes it from them only once the thumb has set off. Let go without that, a grid calls [onStay]
 * with where the thumb was, for the others the tap is still a tap, and [onHeld] is called where a long press would have been.
 */
fun Modifier.slideGroup(
    state: SlideState, apps: List<AppInfo>, shape: SlideShape, title: String, launch: (AppInfo) -> Unit, onHeld: () -> Unit,
    onStay: (Offset) -> Unit,
): Modifier = if (shape == SlideShape.OFF || apps.isEmpty()) this else composed {
    val view = LocalView.current
    val nowTitle by rememberUpdatedState(title)
    val nowApps by rememberUpdatedState(apps)
    val nowLaunch by rememberUpdatedState(launch)
    val nowStay by rememberUpdatedState(onStay)
    val nowHeld by rememberUpdatedState(onHeld)
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    onGloballyPositioned { place[0] = it }.pointerInput(state, shape) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            fun window(at: Offset) = place[0]?.takeIf { it.isAttached }?.localToWindow(at)
            val left = withTimeoutOrNull(PRESS_MS) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                }
                true
            }
            if (left != null) return@awaitEachGesture
            val anchor = window(down.position) ?: return@awaitEachGesture
            state.begin(nowApps, shape, anchor, fromCorner = false, nowTitle, nowLaunch)
            if (!state.open) return@awaitEachGesture
            HapticUtil.tick(view, state.haptics)
            var moved = false
            var done = false
            try {
                while (!done) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                    if (moved) {
                        change.consume()
                        window(change.position)?.let { state.move(it, view) }
                    }
                    if (!change.pressed) {
                        done = true
                        val held = change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
                        when {
                            moved -> state.release()
                            !held && state.plan?.shape == SlideShape.GRID -> { change.consume(); state.close(); nowStay(anchor) }
                            else -> { state.close(); if (held) nowHeld() }
                        }
                    }
                }
            } finally {
                if (!done) state.close()
            }
        }
    }
}
