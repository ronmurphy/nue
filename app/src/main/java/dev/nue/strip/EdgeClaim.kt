// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.strip

import android.app.role.RoleManager
import android.graphics.Rect
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.ViewCompat
import dev.victorialauncher.data.EdgeSide
import dev.victorialauncher.ui.applist.ScrubBand
import dev.victorialauncher.ui.home.HomeSettings
import kotlin.math.roundToInt

/** What Android lets an app keep its back swipe off, per side. The home app may have all it asks for. */
private const val CAP_DP = 200

/** How far past the first and last letter the edge is still the strip's. */
const val CLAIM_MARGIN_DP = 12f

/**
 * Keeps Android's back swipe off the edge beside the letters, and only there: above and below
 * them, and wherever the strip is not in use, the edge goes on meaning back.
 *
 * With the gap following Android's gesture, the claim runs out to the glass. Stopping where that
 * gesture begins claimed only what was never in dispute, and a thumb on the letters' outer half
 * got the back arrow.
 */
@Composable
fun ClaimEdge(
    active: Boolean, settings: HomeSettings, insetLeftDp: Int, insetRightDp: Int, band: ScrubBand, view: View,
    /** The pinned apps' button, which is slid from and so near the edge that it would be a back swipe. */
    corner: androidx.compose.ui.geometry.Rect? = null,
) {
    LaunchedEffect(active, corner, settings.edgeSide, settings.edgeZoneWidthDp, settings.edgeZoneInsetAuto, insetLeftDp, insetRightDp, view, band) {
        view.post {
            if (!active || view.height <= 0) {
                ViewCompat.setSystemGestureExclusionRects(view, emptyList())
                return@post
            }
            val density = view.resources.displayMetrics.density
            val home = view.context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true
            val (top, bottom) = claimed(band, view.height, (CLAIM_MARGIN_DP * density), if (home) null else (CAP_DP * density).toInt())
            fun rect(side: EdgeSide, insetDp: Int): Rect {
                val inner = ((insetDp + settings.edgeZoneWidthDp) * density).toInt()
                val outer = if (settings.edgeZoneInsetAuto) 0 else (insetDp * density).toInt()
                return if (side == EdgeSide.LEFT) Rect(outer, top, inner, bottom)
                else Rect(view.width - inner, top, view.width - outer, bottom)
            }
            ViewCompat.setSystemGestureExclusionRects(view, buildList {
                if (settings.edgeSide != EdgeSide.RIGHT) add(rect(EdgeSide.LEFT, insetLeftDp))
                if (settings.edgeSide != EdgeSide.LEFT) add(rect(EdgeSide.RIGHT, insetRightDp))
                corner?.let {
                    val left = it.center.x < view.width / 2f
                    add(Rect(if (left) 0 else it.left.toInt(), it.top.toInt(), if (left) it.right.toInt() else view.width, it.bottom.toInt()))
                }
            })
        }
    }
    DisposableEffect(view) {
        // Settings and the other screens must get the back swipe back.
        onDispose { ViewCompat.setSystemGestureExclusionRects(view, emptyList()) }
    }
}

/** From where to where the edge is claimed. Under a [cap] the middle of the letters gets it. */
internal fun claimed(band: ScrubBand, height: Int, margin: Float, cap: Int?): Pair<Int, Int> {
    val top = (band.topPx - margin).roundToInt().coerceIn(0, height)
    val bottom = (band.bottomPx + margin).roundToInt().coerceIn(top, height)
    if (cap == null || bottom - top <= cap) return top to bottom
    val start = top + (bottom - top - cap) / 2
    return start to start + cap
}
