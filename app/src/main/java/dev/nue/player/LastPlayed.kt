// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.core.graphics.scale
import dev.victorialauncher.VictoriaApp
import dev.victorialauncher.media.NowPlaying
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File

/** What was playing last, to go on with. [left] is in milliseconds, 0 when it is not known. */
data class LastPlayed(val packageName: String, val title: String, val artist: String, val left: Long, val art: Bitmap?) {
    fun encode(): String = JSONObject().put("app", packageName).put("title", title).put("artist", artist).put("left", left).toString()

    companion object {
        fun decode(text: String, art: Bitmap?): LastPlayed? = runCatching {
            val o = JSONObject(text)
            LastPlayed(o.getString("app"), o.getString("title"), o.optString("artist"), o.optLong("left"), art)
        }.getOrNull()
    }
}

/** The packages of the apps the user chose to start from the player. */
fun packagesOf(keys: List<String>): Set<String> = keys.map { it.substringBefore('/') }.toSet()

/** Remembers only the chosen apps' playing, on this phone alone: it is in no backup. */
object PlayerMemory {
    private const val COVER = 256
    private val scope = CoroutineScope(Dispatchers.IO)
    private val lock = Mutex()
    private var read = false
    private var noted: Any? = null
    private val _last = MutableStateFlow<LastPlayed?>(null)
    val last: StateFlow<LastPlayed?> = _last

    private fun folder(context: Context) = File(context.noBackupFilesDir, "player").apply { mkdirs() }

    fun load(context: Context) {
        scope.launch {
            lock.withLock {
                if (read) return@withLock
                read = true
                val dir = folder(context)
                val text = runCatching { File(dir, "last.json").readText() }.getOrNull() ?: return@withLock
                if (_last.value == null) _last.value = LastPlayed.decode(text, BitmapFactory.decodeFile(File(dir, "cover.png").path))
            }
        }
    }

    /** Called with every word from a player, so it looks closer only at another song, a pause or the end. */
    fun note(context: Context, playing: NowPlaying, progress: Progress?, ended: Boolean) {
        val what = listOf(playing.controller.packageName, playing.title, playing.isPlaying, playing.art != null, ended)
        if (what == noted) return
        noted = what
        val left = progress?.takeIf { it.duration > 0 }?.let { it.duration - it.at(SystemClock.elapsedRealtime()) } ?: 0
        val app = context.applicationContext as VictoriaApp
        scope.launch {
            if (playing.controller.packageName !in packagesOf(app.prefs.nue.first().playerApps)) return@launch
            lock.withLock {
                read = true
                val art = playing.art?.let { runCatching { small(it) }.getOrNull() }
                val now = LastPlayed(playing.controller.packageName, playing.title, playing.artist, left, art)
                _last.value = now
                runCatching {
                    val dir = folder(app)
                    File(dir, "last.json").writeText(now.encode())
                    val cover = File(dir, "cover.png")
                    if (art == null) cover.delete() else cover.outputStream().use { art.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
        }
    }

    /** An app taken off the list is forgotten as well. */
    fun keepOnly(context: Context, packages: Set<String>) {
        scope.launch {
            lock.withLock {
                val dir = folder(context)
                val saved = _last.value ?: runCatching { LastPlayed.decode(File(dir, "last.json").readText(), null) }.getOrNull()
                if (saved == null || saved.packageName in packages) return@withLock
                _last.value = null
                noted = null
                dir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    private fun small(art: Bitmap): Bitmap {
        val most = maxOf(art.width, art.height)
        return if (most <= COVER) art else art.scale((art.width * COVER / most).coerceAtLeast(1), (art.height * COVER / most).coerceAtLeast(1))
    }
}
