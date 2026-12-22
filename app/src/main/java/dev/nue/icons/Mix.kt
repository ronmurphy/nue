// SPDX-License-Identifier: GPL-3.0-or-later
// From TabDesk, by the same author.
package dev.nue.icons

import android.graphics.Color

internal fun mix(a: Int, b: Int, t: Float): Int {
    fun ch(x: Int, y: Int) = (x + (y - x) * t).toInt().coerceIn(0, 255)
    return Color.argb(
        ch(Color.alpha(a), Color.alpha(b)), ch(Color.red(a), Color.red(b)),
        ch(Color.green(a), Color.green(b)), ch(Color.blue(a), Color.blue(b)),
    )
}

internal fun withAlpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a shl 24)
