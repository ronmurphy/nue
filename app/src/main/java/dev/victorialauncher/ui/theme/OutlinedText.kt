// SPDX-License-Identifier: GPL-3.0-or-later
package dev.victorialauncher.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import dev.victorialauncher.data.LetterStyle
import dev.victorialauncher.ui.home.LocalNueHome

/**
 * A name over the wallpaper, with an outline under it in every letter style but Plain.
 *
 * A shadow alone sinks into a wallpaper about as dark as the text. Where the ambient style has
 * no shadow, as in a group's panel, the text sits on a surface of its own and needs neither.
 */
@Composable
fun OutlinedText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    outlined: Boolean = LocalTextStyle.current.shadow != null,
    halo: Color = haloFor(color),
) {
    val style = LocalTextStyle.current
    if (!outlined || LocalNueHome.current.settings.letterStyle == LetterStyle.PLAIN) {
        Text(text, modifier, color, fontSize, fontWeight = fontWeight, textAlign = textAlign, maxLines = maxLines, overflow = overflow)
        return
    }
    Box(modifier, propagateMinConstraints = true) {
        Text(
            text,
            // Drawn twice, read out once.
            Modifier.clearAndSetSemantics {},
            halo.copy(alpha = color.alpha),
            fontSize,
            fontWeight = fontWeight,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            style = style.copy(
                shadow = null,
                drawStyle = Stroke(width = 2.5f * LocalDensity.current.density, join = StrokeJoin.Round),
            ),
        )
        Text(
            text, color = color, fontSize = fontSize, fontWeight = fontWeight, textAlign = textAlign, maxLines = maxLines, overflow = overflow,
            style = style.copy(shadow = null),
        )
    }
}
