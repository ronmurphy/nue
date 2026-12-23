// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.popup

import android.app.Activity
import android.content.ContextWrapper
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import dev.nue.arrange.Unshadowed

/**
 * A dialog as large as the screen, that pads itself clear of the bars and the keyboard.
 *
 * Android keeps a dialog's window between the bars unless told not to, while Compose lays it out
 * as large as the screen: whatever was at the bottom ended up below it.
 */
@Composable
fun WholeScreenDialog(onDismiss: () -> Unit, dim: Float = 0f, darkIcons: Boolean = false, content: @Composable () -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.attributes = window?.attributes?.apply {
                width = WindowManager.LayoutParams.MATCH_PARENT
                height = WindowManager.LayoutParams.MATCH_PARENT
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                dimAmount = dim
            }
            window?.let { WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars = darkIcons }
        }
        Unshadowed(content)
    }
}

/** How tall the status bar is by the home screen's own window; a dialog's window is not told of it. */
@Composable
fun statusBarHeight(): Dp {
    var context = LocalContext.current
    while (context is ContextWrapper && context !is Activity) context = context.baseContext
    val insets = (context as? Activity)?.window?.decorView?.rootWindowInsets
    return with(LocalDensity.current) { (insets?.getInsets(WindowInsets.Type.statusBars())?.top ?: 0).toDp() }
}
