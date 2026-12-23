// SPDX-License-Identifier: GPL-3.0-or-later
package dev.victorialauncher.ui.theme

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Parcel
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.luminance
import dev.victorialauncher.data.LetterStyle
import dev.victorialauncher.data.TextColorMode

private val LightText = Color(0xFFFFFFFF)
private val DarkText = Color(0xFF10161C)

/**
 * Text color for anything drawn over the wallpaper. AUTO asks the system for the
 * wallpaper's own colors and picks whichever reads against it, re-checking when the
 * wallpaper changes.
 */
/**
 * Whether the wallpaper is light enough that dark text reads better on it.
 *
 * Re-checked when the wallpaper changes, so anything derived from it follows along.
 */
@Composable
fun rememberWallpaperIsLight(): Boolean {
    val context = LocalContext.current
    var wallpaperIsLight by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            return@DisposableEffect onDispose { }
        }
        val manager = WallpaperManager.getInstance(context)

        fun refresh() {
            val colors = runCatching {
                manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            }.getOrNull()
            wallpaperIsLight = colors != null && luminanceOf(colors) > LIGHT_WALLPAPER
        }
        refresh()

        val listener = WallpaperManager.OnColorsChangedListener { _, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) refresh()
        }
        runCatching { manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper())) }
        onDispose { runCatching { manager.removeOnColorsChangedListener(listener) } }
    }

    return wallpaperIsLight
}

/** Above this, dark text has clearly more contrast than white. */
internal const val LIGHT_WALLPAPER = 0.35f

/**
 * How light the wallpaper is over its whole area.
 *
 * The three colors Android names are picked for being vivid, not for covering much: a picture
 * that is mostly pale cloud can be named after its ivy. The full list, with how much of the
 * picture each color covers, is only in the parcel form, so it is read from there; if that
 * ever changes shape the named colors are used instead.
 */
private fun luminanceOf(colors: WallpaperColors): Float {
    val parcel = Parcel.obtain()
    val ints = try {
        colors.writeToParcel(parcel, 0)
        val size = parcel.dataSize() / 4
        parcel.setDataPosition(0)
        IntArray(size) { parcel.readInt() }
    } catch (_: RuntimeException) {
        IntArray(0)
    } finally {
        parcel.recycle()
    }
    val named = listOfNotNull(colors.primaryColor, colors.secondaryColor, colors.tertiaryColor)
    return coverageLuminance(ints) { Color(it).luminance() }
        ?: named.map { it.luminance() }.average().toFloat()
}

/**
 * The average luminance, by area, of a parcelled WallpaperColors: a count and that many named
 * colors, a count and that many color and area pairs, then the hints. Null when it is not that.
 */
internal fun coverageLuminance(ints: IntArray, luminance: (Int) -> Float): Float? {
    val named = ints.firstOrNull()?.takeIf { it in 1..ints.size } ?: return null
    val pairs = ints.getOrNull(1 + named)?.takeIf { it in 1..ints.size } ?: return null
    val first = 2 + named
    if (first + pairs * 2 + 1 != ints.size) return null
    var area = 0.0
    var sum = 0.0
    for (i in 0 until pairs) {
        val covers = ints[first + i * 2 + 1]
        if (covers < 0) return null
        area += covers
        sum += covers.toDouble() * luminance(ints[first + i * 2])
    }
    return if (area > 0.0) (sum / area).toFloat() else null
}

/** A deep shade of the wallpaper's color on a light wallpaper, a pale one on a dark. */
@Composable
private fun wallpaperShade(light: Boolean): Color {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return if (light) DarkText else LightText
    val id = if (light) android.R.color.system_accent1_700 else android.R.color.system_accent1_100
    return Color(LocalContext.current.getColor(id))
}

/** The edge that separates text of [textColor] from whatever is behind it. */
fun haloFor(textColor: Color): Color =
    if (textColor.luminance() < 0.5f) Color(0xFFF2F8FF) else Color(0xFF06141F)

/** A second, brighter shade of the wallpaper's color, for what stands beside text of [textColor]. */
@Composable
fun wallpaperAccent(textColor: Color): Color {
    val id = if (textColor.luminance() < 0.5f) android.R.color.system_accent1_500 else android.R.color.system_accent1_200
    return Color(LocalContext.current.getColor(id))
}

/** The bar behind the alphabet in [LetterStyle.STRIP], tinted like the text on it. */
@Composable
fun stripTint(textColor: Color): Color {
    val light = textColor.luminance() < 0.5f
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return haloFor(textColor).copy(alpha = 0.8f)
    val id = if (light) android.R.color.system_accent1_100 else android.R.color.system_accent1_800
    return Color(LocalContext.current.getColor(id)).copy(alpha = 0.82f)
}

/**
 * The Material palette matched to the wallpaper rather than to the system's dark mode.
 *
 * Anything drawn over the wallpaper has to answer to the wallpaper, not to whether Settings is
 * currently dark — so the swatches offered for a color and the color MATERIAL picks come from
 * one scheme instead of two that quietly disagree.
 */
@Composable
fun rememberWallpaperPalette(): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    val light = rememberWallpaperIsLight()
    return if (light) dynamicLightColorScheme(context) else dynamicDarkColorScheme(context)
}

@Composable
fun rememberContentColor(mode: TextColorMode, customArgb: Int = 0xFFFFFFFF.toInt(), style: LetterStyle = LetterStyle.PLAIN): Color {
    // MATERIAL needs the same reading as AUTO: which of the palette's two extremes to take
    // depends on what the wallpaper is doing behind the text.
    val wallpaperIsLight = rememberWallpaperIsLight()
    val palette = rememberWallpaperPalette()

    return when (mode) {
        TextColorMode.LIGHT -> LightText
        TextColorMode.DARK -> DarkText
        TextColorMode.AUTO -> when (style) {
            LetterStyle.PLAIN -> if (wallpaperIsLight) DarkText else LightText
            LetterStyle.EDGE -> LightText
            LetterStyle.GLOW, LetterStyle.STRIP -> wallpaperShade(wallpaperIsLight)
        }
        TextColorMode.CUSTOM -> Color(customArgb)
        // The accent, taken from whichever scheme matches the wallpaper — a pale tint over a
        // dark one, a deep one over a light one, each designed to read on that surface. The
        // neutral roles were tried first and came out grey enough to be indistinguishable from
        // plain white, which left the whole option with nothing to offer over Custom.
        TextColorMode.MATERIAL ->
            palette?.primary ?: if (wallpaperIsLight) DarkText else LightText
    }
}