// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.layouts

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import dev.nue.glass.GlassPicture
import dev.nue.intro.Intro
import dev.victorialauncher.VictoriaApp
import dev.victorialauncher.ui.home.LocalNueHome
import dev.victorialauncher.data.PrivateSpace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * A small picture of each home screen, without the wallpaper, which a home app only sees through.
 *
 * They show whatever the widgets do, so they are kept where Android's own backup does not reach.
 */
object LayoutPictures {
    private const val WIDTH = 480
    private fun folder(context: Context) = File(context.noBackupFilesDir, "layouts")
    fun file(context: Context, id: String) = File(folder(context), "$id.webp")

    fun remove(context: Context, id: String) { file(context, id).delete() }

    fun copy(context: Context, from: String, to: String) {
        runCatching { file(context, from).takeIf { it.exists() }?.copyTo(file(context, to), overwrite = true) }
    }

    suspend fun load(context: Context, id: String): Bitmap? = withContext(Dispatchers.IO) {
        file(context, id).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
    }

    /** The wallpaper, small, where nue has a copy of it. */
    suspend fun wallpaper(context: Context): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { GlassPicture.fileNow(context)?.let { BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inSampleSize = 2 }) } }.getOrNull()
    }

    suspend fun take(activity: Activity, id: String) {
        val view = activity.window.decorView
        if (view.width == 0 || view.height == 0) return
        val small = Bitmap.createBitmap(WIDTH, WIDTH * view.height / view.width, Bitmap.Config.ARGB_8888)
        val done = suspendCancellableCoroutine { next ->
            runCatching {
                PixelCopy.request(activity.window, small, { next.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
            }.onFailure { next.resume(false) }
        }
        if (!done) return
        withContext(Dispatchers.IO) {
            runCatching {
                folder(activity).mkdirs()
                val part = File(folder(activity), "$id.part")
                part.outputStream().use { small.compress(Bitmap.CompressFormat.WEBP_LOSSY, 85, it) }
                part.renameTo(file(activity, id))
            }
        }
    }
}

/** Takes the home screen's picture once it has been left alone a moment, after a change or now and then for its widgets. */
@Composable
fun KeepPicture(resting: Boolean) {
    val context = LocalContext.current
    // A dialog over it, such as the intro's question, takes the focus, and gives it back when it closes.
    val inFront = LocalWindowInfo.current.isWindowFocused
    val intro = Intro.step != null || Intro.placing
    // Nor with apps out over it: the recent ones are nobody's business in a kept picture.
    val home = LocalNueHome.current
    val covered = intro || home.slide.open || home.panelPath.isNotEmpty()
    LaunchedEffect(resting, inFront, covered) {
        if (!resting || !inFront || covered) return@LaunchedEffect
        var found: Context? = context
        while (found is ContextWrapper && found !is Activity) found = found.baseContext
        val activity = found as? Activity ?: return@LaunchedEffect
        val app = context.applicationContext as VictoriaApp
        combine(app.prefs.layouts, app.prefs.layoutNow) { layouts, now -> layouts.active to now.hashCode() }.collectLatest { shown ->
            val file = LayoutPictures.file(context, shown.first)
            if (taken == shown && System.currentTimeMillis() - file.lastModified() < OLD_MS) return@collectLatest
            delay(SETTLE_MS)
            // Something lies over it, or it shows what is only there while the private space is open.
            if (!activity.hasWindowFocus() || context.resources.configuration.run { screenWidthDp > screenHeightDp }) return@collectLatest
            if (withContext(Dispatchers.Default) { app.appRepository.privateSpace() } is PrivateSpace.Unlocked) return@collectLatest
            LayoutPictures.take(activity, shown.first)
            taken = shown
        }
    }
}

private var taken: Pair<String, Int>? = null
private const val SETTLE_MS = 1500L
private const val OLD_MS = 60 * 60 * 1000L
