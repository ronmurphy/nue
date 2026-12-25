// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.intro

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import dev.nue.cells.Cell
import dev.nue.cells.CellAlign
import dev.nue.cells.CellStyle
import dev.nue.cells.Cells
import dev.victorialauncher.R
import dev.victorialauncher.data.AppInfo
import dev.victorialauncher.data.EntryKind

/** What a home screen can look like to begin with. */
enum class Start(@StringRes val title: Int, @StringRes val about: Int, val apps: Int, val clock: Boolean = true, val labels: Boolean = true) {
    LIST(R.string.nue_intro_list, R.string.nue_intro_list_about, 6),
    WIDGETS(R.string.nue_intro_widgets, R.string.nue_intro_widgets_about, 8),
    LITTLE(R.string.nue_intro_little, R.string.nue_intro_little_about, 3, labels = false),
    EMPTY(R.string.nue_intro_empty, R.string.nue_intro_empty_about, 0, clock = false);

    fun cells(apps: List<String>): Cells {
        val full = Cells.FULL
        val clock = listOf(Cells.CLOCK)
        return Cells(
            when (this) {
                LIST -> listOf(Cell(1, 0, 0, full, 2600, clock), Cell(2, 0, 2600, full, full, apps, CellStyle(down = 250, columns = 1)))
                // A widget goes in the first cell with nothing in it.
                WIDGETS -> listOf(
                    Cell(1, 0, 0, full, 2200, clock), Cell(2, 0, 2200, full, 5200), Cell(3, 0, 5200, full, full, apps, CellStyle(columns = 2)),
                )
                LITTLE -> listOf(
                    Cell(1, 0, 0, full, 7600, clock, CellStyle(CellAlign.CENTER)), Cell(2, 0, 7600, full, full, apps, CellStyle(CellAlign.CENTER, columns = 3)),
                )
                EMPTY -> listOf(Cell(1, 0, 0, full, full))
            },
        )
    }
}

/** The apps most people want at hand, whichever ones this phone has for it, the most used first. */
fun usualApps(context: Context, apps: Collection<AppInfo>): List<String> {
    fun main(category: String) = Intent(Intent.ACTION_MAIN).addCategory(category)
    val pm = context.packageManager
    val own = apps.filter { it.kind == EntryKind.APP && it.userSerial == 0L }.groupBy { it.componentName.packageName }
    return listOf(
        Intent(Intent.ACTION_DIAL), main(Intent.CATEGORY_APP_MESSAGING), Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), main(Intent.CATEGORY_APP_GALLERY), main(Intent.CATEGORY_APP_EMAIL),
        main(Intent.CATEGORY_APP_MAPS), main(Intent.CATEGORY_APP_CALENDAR), main(Intent.CATEGORY_APP_MUSIC), main(Intent.CATEGORY_APP_CONTACTS),
    ).mapNotNull { intent ->
        // The one that is set to do it; where Android would ask, any that can.
        val found = runCatching { listOfNotNull(pm.resolveActivity(intent, 0)) + pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        found.firstNotNullOfOrNull { own[it.activityInfo.packageName]?.let { all -> all.firstOrNull { app -> app.componentName.className == it.activityInfo.name } ?: all.first() } }?.key
    }.distinct()
}

/** The middle of the emptiest part of the home screen between [top] and [bottom], or null when it is full. */
fun emptySpot(taken: List<Rect>, width: Float, top: Float, bottom: Float, room: Float): Offset? {
    fun away(at: Offset) = taken.minOfOrNull { box ->
        val dx = maxOf(box.left - at.x, at.x - box.right, 0f)
        val dy = maxOf(box.top - at.y, at.y - box.bottom, 0f)
        kotlin.math.hypot(dx, dy)
    } ?: Float.MAX_VALUE
    val spots = (0..12).flatMap { row -> listOf(0.5f, 0.35f, 0.65f).map { Offset(width * it, top + (bottom - top) * row / 12f) } }
    // The best of them; between equals the one nearest the middle, where a thumb gets to.
    val middle = (top + bottom) / 2
    return spots.maxWithOrNull(compareBy({ minOf(away(it), room * 2) }, { -kotlin.math.abs(it.y - middle) }))?.takeIf { away(it) >= room }
}
