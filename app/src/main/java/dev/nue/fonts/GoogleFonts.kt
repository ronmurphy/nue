// SPDX-License-Identifier: GPL-3.0-or-later
// From TabDesk, by the same author.
package dev.nue.fonts

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.FontRequest
import android.provider.FontsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Google Fonts, fetched through Google Play services' font provider: nue itself needs no internet
 * permission or API key for it, and Play services keeps the files for every app.
 */
object GoogleFonts {
    private const val AUTHORITY = "com.google.android.gms.fonts"
    private const val PROVIDER = "com.google.android.gms"

    class Family(val name: String, val category: Int)

    val CATEGORIES = listOf("All", "Sans serif", "Serif", "Display", "Handwriting", "Monospace")
    private const val CODES = "SRDHM"

    @Volatile private var list: List<Family>? = null

    /** Families from assets/fonts.txt (Latin-script Google Fonts, most popular first). */
    fun catalogue(context: Context): List<Family> = list ?: runCatching {
        context.assets.open("fonts.txt").bufferedReader().useLines { lines ->
            lines.filter { it.length > 1 }.map { Family(it.substring(1), CODES.indexOf(it[0]) + 1) }.toList()
        }
    }.getOrDefault(emptyList()).also { list = it }

    fun available(context: Context) =
        runCatching { context.packageManager.resolveContentProvider(AUTHORITY, 0) != null }.getOrDefault(false)

    private val previews = ConcurrentHashMap<String, Typeface>()
    // A fast scroll asks for dozens at once.
    private val gate = Semaphore(3)

    fun cachedPreview(name: String): Typeface? = previews[name]

    /** [name] as a typeface for a row of the picker; null when it can't be had. */
    suspend fun preview(context: Context, name: String): Typeface? = previews[name] ?: gate.withPermit {
        withContext(Dispatchers.IO) {
            runCatching { query(context, name)?.let { FontsContract.buildTypeface(context, null, arrayOf(it)) } }
                .getOrNull()?.also { previews[name] = it }
        }
    }

    /** Where the file of [name] can be read from; null without a connection or for an unknown name. */
    suspend fun file(context: Context, name: String): Uri? =
        withContext(Dispatchers.IO) { runCatching { query(context, name)?.uri }.getOrNull() }

    private fun query(context: Context, family: String): FontsContract.FontInfo? {
        val request = FontRequest(AUTHORITY, PROVIDER, "name=$family&weight=400&besteffort=true")
        val result = FontsContract.fetchFonts(context, null, request)
        if (result.statusCode != FontsContract.FontFamilyResult.STATUS_OK) return null
        val usable = result.fonts.orEmpty().filter { it.resultCode == FontsContract.Columns.RESULT_CODE_OK }
        return usable.firstOrNull { !it.isItalic } ?: usable.firstOrNull()
    }
}
