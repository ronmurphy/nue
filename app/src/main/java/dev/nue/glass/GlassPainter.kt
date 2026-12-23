// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.glass

import android.annotation.SuppressLint
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min

/** Rounded glass: the picture is pulled in towards the edges, a little further for red than for blue. */
private const val LIQUID = """
uniform shader picture;
uniform float4 box;
uniform float radius;
uniform float edge;
uniform float depth;
uniform float line;
layout(color) uniform half4 tint;
half4 main(float2 p) {
    float2 half_ = box.zw * 0.5;
    float2 c = p - box.xy - half_;
    float2 q = abs(c) - (half_ - radius);
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
    float cover = clamp(0.5 - d, 0.0, 1.0);
    if (cover <= 0.0) return half4(0.0);
    float2 side = float2(c.x < 0.0 ? -1.0 : 1.0, c.y < 0.0 ? -1.0 : 1.0);
    float2 n = (q.x > 0.0 && q.y > 0.0) ? normalize(q) : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    n *= side;
    float k = clamp(1.0 + d / edge, 0.0, 1.0);
    float bend = (1.0 - sqrt(max(1.0 - k * k, 0.0))) * depth;
    half3 color = half3(
        picture.eval(p - n * bend * 0.94).r,
        picture.eval(p - n * bend).g,
        picture.eval(p - n * bend * 1.06).b);
    color = mix(color, tint.rgb, tint.a);
    float lean = dot(n, float2(-0.7071, -0.7071));
    float lit = max(lean, 0.0) + 0.6 * max(-lean, 0.0);
    float rim = clamp(1.0 - abs(d + line) / line, 0.0, 1.0) * (0.25 + 0.75 * lit);
    float glow = exp(-pow((d + line * 5.0) / (line * 4.0), 2.0)) * 0.22 * lit;
    color = mix(color, half3(1.0), half(clamp(rim + glow, 0.0, 1.0)));
    return half4(color * half(cover), half(cover));
}
"""

@get:RequiresApi(Build.VERSION_CODES.TIRAMISU)
@delegate:SuppressLint("NewApi") // Lint does not carry the line above into the lazy block.
private val liquidShader by lazy { RuntimeShader(LIQUID) }

private val vivid by lazy { ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.35f) }) }

/** Where [w] by [h] of picture goes to fill [screen], centered, as a wallpaper does. */
internal fun coverScale(w: Float, h: Float, screen: Size): Triple<Float, Float, Float> {
    val scale = max(screen.width / w, screen.height / h)
    return Triple(scale, (screen.width - w * scale) / 2f, (screen.height - h * scale) / 2f)
}

/** Draws [background] over [box]. [origin] is where this canvas starts on the [screen]. */
fun DrawScope.drawPanel(
    background: SectionBackground,
    box: Rect,
    tint: Color,
    picture: GlassPicture?,
    origin: Offset,
    screen: Size,
) {
    if (background.style == PanelStyle.NONE || box.width <= 0f || box.height <= 0f) return
    val canvas = drawContext.canvas.nativeCanvas
    val area = RectF(box.left, box.top, box.right, box.bottom)
    val corners = min(background.cornersDp * density, min(box.width, box.height) / 2f)
    val color = tint.copy(alpha = background.opacity / 100f).toArgb()
    val glass = if (background.style.usesPicture) picture?.at(background.blur)?.let { aligned(it, origin, screen) } else null
    when (background.style) {
        PanelStyle.NONE -> Unit
        PanelStyle.SOLID -> canvas.drawRoundRect(area, corners, corners, fill(color))
        PanelStyle.SOFT -> {
            val fade = 14 * density
            val soft = BlurMaskFilter(fade, BlurMaskFilter.Blur.NORMAL)
            val round = corners + fade
            if (glass != null) canvas.drawRoundRect(area, round, round, Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = glass; maskFilter = soft })
            canvas.drawRoundRect(area, round, round, fill(color).apply { maskFilter = soft })
        }
        PanelStyle.AERO -> {
            shadow(canvas, area, corners)
            if (glass != null) canvas.drawRoundRect(area, corners, corners, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = glass; colorFilter = vivid })
            canvas.drawRoundRect(area, corners, corners, fill(color))
            shine(canvas, area, corners, tint)
            rim(canvas, area, corners, tint)
        }
        PanelStyle.LIQUID -> {
            shadow(canvas, area, corners)
            if (glass != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                canvas.drawRect(area, Paint().apply {
                    shader = liquidShader.apply {
                        setInputShader("picture", glass)
                        setFloatUniform("box", area.left, area.top, area.width(), area.height())
                        setFloatUniform("radius", corners)
                        setFloatUniform("edge", 15 * density)
                        setFloatUniform("depth", 26 * density)
                        setFloatUniform("line", 0.8f * density)
                        setColorUniform("tint", color)
                    }
                })
            } else {
                if (glass != null) canvas.drawRoundRect(area, corners, corners, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = glass })
                canvas.drawRoundRect(area, corners, corners, fill(color))
                rim(canvas, area, corners, tint)
            }
        }
    }
}

/** How much larger than the screen this phone shows a wallpaper, from its middle. Its maker decides: 1 or 1.1. */
private val wallpaperZoom: Float by lazy {
    runCatching {
        val system = Resources.getSystem()
        system.getFloat(system.getIdentifier("config_wallpaperMaxScale", "dimen", "android"))
    }.getOrDefault(1f).takeIf { it in 1f..1.5f } ?: 1f
}

private fun aligned(bitmap: Bitmap, origin: Offset, screen: Size): BitmapShader {
    val (cover, coverX, coverY) = coverScale(bitmap.width.toFloat(), bitmap.height.toFloat(), screen)
    val scale = cover * wallpaperZoom
    val x = screen.width / 2f + (coverX - screen.width / 2f) * wallpaperZoom
    val y = screen.height / 2f + (coverY - screen.height / 2f) * wallpaperZoom
    return BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) filterMode = BitmapShader.FILTER_MODE_LINEAR
        setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate(x - origin.x, y - origin.y) })
    }
}

private fun fill(argb: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb }

private fun DrawScope.shadow(canvas: Canvas, area: RectF, corners: Float) {
    val under = RectF(area).apply { offset(0f, 2 * density) }
    canvas.drawRoundRect(under, corners, corners, fill(0x38061828).apply { maskFilter = BlurMaskFilter(7 * density, BlurMaskFilter.Blur.OUTER) })
}

/** The light across the top half of an Aero window, less of it on dark glass. */
private fun DrawScope.shine(canvas: Canvas, area: RectF, corners: Float, tint: Color) {
    val strength = if (tint.luminance() < 0.3f) 0.14f else 0.34f
    val low = area.top + area.height() * 0.44f
    canvas.save()
    canvas.clipPath(Path().apply { addRoundRect(area, corners, corners, Path.Direction.CW) })
    val lit = Path().apply {
        moveTo(area.left, area.top)
        lineTo(area.right, area.top)
        lineTo(area.right, low + area.height() * 0.08f)
        quadTo(area.centerX(), low + area.height() * 0.06f, area.left, low - area.height() * 0.04f)
        close()
    }
    canvas.drawPath(lit, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, area.top, 0f, low,
            Color.White.copy(alpha = strength).toArgb(), Color.White.copy(alpha = strength * 0.4f).toArgb(), Shader.TileMode.CLAMP,
        )
    })
    canvas.restore()
}

private fun DrawScope.rim(canvas: Canvas, area: RectF, corners: Float, tint: Color) {
    val w = 1.2f * density
    val inner = RectF(area).apply { inset(w / 2, w / 2) }
    canvas.drawRoundRect(inner, corners - w / 2, corners - w / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = w
        color = Color.White.copy(alpha = if (tint.luminance() < 0.3f) 0.4f else 0.75f).toArgb()
    })
}
