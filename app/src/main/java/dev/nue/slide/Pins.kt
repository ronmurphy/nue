// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import dev.nue.popup.Tucked
import dev.victorialauncher.data.EntryKeys

/** The name the pinned apps are saved under. */
const val PINS = "pins"

/** The pinned apps as [saved]; before any were, the app that was alone in the corner is the first of them. */
fun readPins(saved: String?, corner: String?): List<String> = when {
    saved != null -> Tucked.decode(saved)[PINS].orEmpty()
    corner == null || corner == EntryKeys.SEARCH || corner == EntryKeys.ASSISTANT -> emptyList()
    else -> listOf(corner)
}
