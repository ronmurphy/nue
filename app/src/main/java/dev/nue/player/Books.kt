// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.player

import android.media.session.PlaybackState
import java.util.Locale

/** The apps whose sound is a book until the user says otherwise; those not installed do no harm. */
val BOOK_APPS = setOf(
    "com.audible.application", "com.audiobookshelf.app", "com.overdrive.mobile.android.libby",
    "ak.alizandro.smartaudiobookplayer", "de.ph1b.audiobook",
)

const val SKIP_MS = 30_000L

/** How far along the player is, and what it lets others do. Times are in milliseconds. */
data class Progress(
    val position: Long,
    /** When [position] was true, on the clock that counts since the phone started. */
    val updatedAt: Long,
    /** 0 while paused. */
    val speed: Float,
    /** 0 when the app does not say. */
    val duration: Long,
    val actions: Long,
    /** The app's own extra buttons: what it wants to be sent, and the name it shows. */
    val extras: List<Pair<String, String>> = emptyList(),
) {
    fun at(now: Long): Long {
        if (updatedAt <= 0) return position.coerceAtLeast(0)
        val moved = position + ((now - updatedAt).coerceAtLeast(0) * speed).toLong()
        return if (duration > 0) moved.coerceIn(0, duration) else moved.coerceAtLeast(0)
    }

    fun can(action: Long) = actions and action != 0L

    val seeks: Boolean get() = can(PlaybackState.ACTION_SEEK_TO) && position >= 0
}

/** The way to go 30 seconds back or forward in an app. */
sealed interface Skip {
    data class To(val position: Long) : Skip
    data class Extra(val action: String) : Skip
    /** The app's own rewind or fast forward, as far as it likes. */
    data object Own : Skip
    /** Nothing but whole chapters. */
    data object None : Skip
}

private val BACK = Regex("rewind|replay|back|jump_?prev", RegexOption.IGNORE_CASE)
private val FORWARD = Regex("forward|ahead|jump_?next", RegexOption.IGNORE_CASE)

/**
 * Moving the position is exactly 30 seconds, so it comes first. Past either end of what the app
 * calls the whole (often one chapter) its own button is better, since that can cross into the next.
 */
fun skipIn(progress: Progress, from: Long, forward: Boolean): Skip {
    val target = if (forward) from + SKIP_MS else from - SKIP_MS
    val inside = target >= 0 && (progress.duration <= 0 || target <= progress.duration)
    if (progress.seeks && inside) return Skip.To(target)
    val words = if (forward) FORWARD else BACK
    progress.extras.firstOrNull { (action, name) -> words.containsMatchIn(action) || words.containsMatchIn(name) }
        ?.let { return Skip.Extra(it.first) }
    if (progress.can(if (forward) PlaybackState.ACTION_FAST_FORWARD else PlaybackState.ACTION_REWIND)) return Skip.Own
    if (progress.seeks) return Skip.To(if (forward) progress.duration else 0)
    return Skip.None
}

fun canSkip(progress: Progress): Boolean =
    skipIn(progress, progress.position, true) != Skip.None && skipIn(progress, progress.position, false) != Skip.None

/** 8:45, or 1:02:03 from an hour on. */
fun timeText(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
    else String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
}
