// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.glass

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.util.Size
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.mutableStateMapOf
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The wallpaper's picture, for the glass to blur and bend.
 *
 * Android shows apps the wallpaper only with "All files access", so this is a copy: made by nue
 * itself where that was allowed, else of a picture someone picked. It is kept under the number
 * Android gave the wallpaper it is for: once that changes the copy shows something that is no
 * longer there, and is not used.
 */
class GlassPicture(private val density: Float, private val read: () -> Bitmap?) {
    /** By blur percentage, each made once, 0 being the picture itself. Read while drawing, so one arriving is drawn at once. */
    private val made = mutableStateMapOf<Int, Bitmap>()
    /** As large as the screen, so it is held only while more blurs are likely to be asked for. */
    private var whole: Bitmap? = null
    private val making = Mutex()

    /** The nearest there is until the right one is made, so a slider being dragged does not flash. */
    fun at(blur: Int): Bitmap? =
        made[blur] ?: made.keys.minByOrNull { kotlin.math.abs(it - blur) }?.let { made[it] }

    /** Makes what [wanted] needs. Unless [more] are coming, the whole picture is let go of again, if it is not itself shown. */
    suspend fun prepare(wanted: Set<Int>, more: Boolean) = making.withLock {
        val missing = wanted.filter { it !in made }
        if (missing.isNotEmpty()) {
            val full = whole ?: made[0] ?: withContext(Dispatchers.IO) { read() } ?: return@withLock
            whole = full
            missing.forEach { blur ->
                val one = if (blur == 0) full else withContext(Dispatchers.Default) { soften(full, blur / 100f * MAX_BLUR_DP * density) }
                if (made.size >= KEPT) made.keys.firstOrNull { it !in wanted }?.let { made.remove(it) }
                made[blur] = one
            }
        }
        if (0 !in wanted) made.remove(0)
        if (!more) whole = null
    }

    companion object {
        private const val MAX_BLUR_DP = 16f
        private const val KEPT = 6
        private const val PREFIX = "glass-"

        private fun wallpaperId(context: Context) =
            WallpaperManager.getInstance(context).getWallpaperId(WallpaperManager.FLAG_SYSTEM)

        private fun file(context: Context, id: Int) = File(context.filesDir, "$PREFIX$id.jpg")

        /** A moving wallpaper is an app drawing, with no picture to copy. */
        fun isLive(context: Context) = WallpaperManager.getInstance(context).wallpaperInfo != null

        fun fileNow(context: Context): File? =
            if (isLive(context)) null else file(context, wallpaperId(context)).takeIf { it.exists() }

        /** Whether one was picked, for a wallpaper that has since been changed. */
        fun isStale(context: Context) = fileNow(context) == null &&
            context.filesDir.list().orEmpty().any { it.startsWith(PREFIX) }

        /** Whether nue may read the wallpaper itself. Someone allows it in Android's settings, or never. */
        fun canRead() = Environment.isExternalStorageManager()

        private val copying = Mutex()

        /** Copies the wallpaper as it is now. With [again], also when there is a copy for it already. */
        @SuppressLint("MissingPermission")
        suspend fun copyWallpaper(context: Context, again: Boolean = false): Boolean = withContext(Dispatchers.IO) {
            copying.withLock {
                if (!canRead() || isLive(context)) return@withLock false
                if (!again && fileNow(context) != null) return@withLock true
                runCatching {
                    val manager = WallpaperManager.getInstance(context)
                    val id = wallpaperId(context)
                    // No file: the wallpaper the phone came with, which is part of Android.
                    val bytes = manager.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)
                        ?.let { ParcelFileDescriptor.AutoCloseInputStream(it).use { file -> file.readBytes() } }
                    val whole = if (bytes != null) ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, _, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    } else manager.drawable?.toBitmap() ?: return@runCatching false
                    val screen = upright(context)
                    val size = filling(whole.width, whole.height, screen)
                    val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
                    val left = shownFrom(size.width, screen.width, screen.height, bytes != null && Build.VERSION.SDK_INT >= 35, rtl)
                    val scaled = Bitmap.createScaledBitmap(whole, size.width, size.height, true)
                    val picture = Bitmap.createBitmap(scaled, left, (size.height - screen.height) / 2, screen.width, screen.height)
                    keep(context, picture, id).also {
                        // Wider than the screen, so which part shows is worked out and not known.
                        if (it && size.width > screen.width * 1.02f) guess(context, id).createNewFile()
                    }
                }.getOrDefault(false)
            }
        }

        suspend fun load(context: Context, file: File): GlassPicture? = withContext(Dispatchers.IO) {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, size)
            if (size.outWidth <= 0) null else GlassPicture(context.resources.displayMetrics.density) { BitmapFactory.decodeFile(file.path) }
        }

        /**
         * Keeps [uri], cut to the screen as Android cuts a wallpaper, and with [setWallpaper]
         * makes it the wallpaper too, which is what makes the two line up exactly.
         */
        suspend fun pick(context: Context, uri: Uri, setWallpaper: Boolean): Boolean = withContext(Dispatchers.IO) {
            runCatching {
                val picture = cut(context, ImageDecoder.createSource(context.contentResolver, uri))
                val id = if (setWallpaper) {
                    WallpaperManager.getInstance(context).setBitmap(picture, null, true, WallpaperManager.FLAG_SYSTEM)
                        .takeIf { it != 0 } ?: return@runCatching false
                } else {
                    wallpaperId(context)
                }
                copying.withLock { keep(context, picture, id) }
            }.getOrDefault(false)
        }

        /** The screen, held upright. */
        private fun upright(context: Context): Size {
            val screen = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            return Size(min(screen.width(), screen.height()), max(screen.width(), screen.height()))
        }

        /** The size a picture of [width] by [height] has once it fills [screen]. */
        private fun filling(width: Int, height: Int, screen: Size): Size {
            val scale = max(screen.width / width.toFloat(), screen.height / height.toFloat())
            return Size(max(screen.width, (width * scale).roundToInt()), max(screen.height, (height * scale).roundToInt()))
        }

        private fun cut(context: Context, source: ImageDecoder.Source): Bitmap =
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val screen = upright(context)
                val size = filling(info.size.width, info.size.height, screen)
                decoder.setTargetSize(size.width, size.height)
                val left = (size.width - screen.width) / 2
                val top = (size.height - screen.height) / 2
                decoder.crop = Rect(left, top, left + screen.width, top + screen.height)
            }

        private fun guess(context: Context, id: Int) = File(context.filesDir, "$PREFIX$id.guess")

        /** Whether the copy may not line up with the wallpaper. */
        fun mayBeOff(context: Context) = guess(context, wallpaperId(context)).exists()

        /** Makes the copy itself the wallpaper, which lines the two up exactly. */
        suspend fun setCopy(context: Context): Boolean {
            val file = fileNow(context) ?: return false
            return pick(context, Uri.fromFile(file), setWallpaper = true)
        }

        private fun keep(context: Context, picture: Bitmap, id: Int): Boolean {
            val kept = file(context, id)
            val part = File(context.filesDir, "$PREFIX$id.part")
            part.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            if (!part.renameTo(kept)) return false
            context.filesDir.listFiles().orEmpty()
                .filter { it.name.startsWith(PREFIX) && it != kept }.forEach { it.delete() }
            return true
        }

        /** Blurred at a quarter size: nobody can tell once it is blurred, and it takes a moment instead of a second. */
        private fun soften(full: Bitmap, sigma: Float): Bitmap {
            val half = Bitmap.createScaledBitmap(full, max(1, full.width / 2), max(1, full.height / 2), true)
            val small = Bitmap.createScaledBitmap(half, max(1, full.width / 4), max(1, full.height / 4), true)
            val w = small.width
            val h = small.height
            val pixels = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
            boxBlur(pixels, w, h, (sigma / 4f).roundToInt().coerceIn(1, 60))
            return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        }
    }
}

/**
 * Where the part of the wallpaper on screen starts, in one [width] wide that fills the screen from
 * top to bottom. Android shows the start of it and keeps the rest for sliding between pages.
 *
 * From Android 15 ([sideways]) the file also holds what shows with the phone on its side, which
 * reaches out as far again to both sides of the upright part (WallpaperCropper, "BALANCE").
 */
internal fun shownFrom(width: Int, screenWidth: Int, screenHeight: Int, sideways: Boolean, rtl: Boolean): Int {
    val spare = width - screenWidth
    val start = if (sideways) min((screenHeight - screenWidth) / 2, spare / 2) else 0
    return if (rtl) spare - start else start
}

/** Three passes of a box each way, which is a Gaussian to the eye. Opaque pixels only. */
internal fun boxBlur(pixels: IntArray, w: Int, h: Int, radius: Int) {
    val line = IntArray(max(w, h))
    fun pass(start: Int, stride: Int, n: Int) {
        for (i in 0 until n) line[i] = pixels[start + i * stride]
        val window = radius * 2 + 1
        var r = 0
        var g = 0
        var b = 0
        fun add(p: Int, sign: Int) {
            r += sign * (p shr 16 and 255)
            g += sign * (p shr 8 and 255)
            b += sign * (p and 255)
        }
        for (i in -radius..radius) add(line[i.coerceIn(0, n - 1)], 1)
        for (i in 0 until n) {
            pixels[start + i * stride] = (255 shl 24) or ((r / window) shl 16) or ((g / window) shl 8) or (b / window)
            add(line[min(i + radius + 1, n - 1)], 1)
            add(line[max(i - radius, 0)], -1)
        }
    }
    repeat(3) {
        for (y in 0 until h) pass(y * w, 1, w)
        for (x in 0 until w) pass(x, w, h)
    }
}
