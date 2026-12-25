// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.slide

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.victorialauncher.BuildConfig
import dev.victorialauncher.R
import dev.victorialauncher.data.AppInfo
import dev.victorialauncher.data.EntryKind
import dev.victorialauncher.ui.home.NueHome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What comes out of the star in the corner. */
enum class StarApps(@StringRes val label: Int, @StringRes val title: Int, @DrawableRes val icon: Int) {
    PINNED(R.string.nue_star_pinned, R.string.nue_pins, R.drawable.ic_star_pinned),
    RECENT(R.string.nue_star_recent, R.string.nue_star_recent_title, R.drawable.ic_star_recent),
    BOTH(R.string.nue_star_both, R.string.nue_star_both_title, R.drawable.ic_star_both),
}

/** How many recent apps come out next to the pinned ones: what the ring near the thumb holds. */
const val RECENT_NEAR = 4

/** What the star holds, the recent apps first and the last used of them first; [recents] is how many those are. */
data class Starred<T>(val apps: List<T>, val recents: Int)

/** An app that is both is only among the recent ones. */
fun <T> starred(mode: StarApps, recent: List<T>, pins: List<T>): Starred<T> = when (mode) {
    StarApps.PINNED -> Starred(pins, 0)
    StarApps.RECENT -> recent.take(RING_MOST).let { Starred(it, it.size) }
    StarApps.BOTH -> recent.take(RECENT_NEAR).let { Starred(it + (pins - it.toSet()), it.size) }
}

/** The first of these in the middle and the others to either side of it: a ring's middle is the easiest to reach. */
fun <T> middleFirst(items: List<T>): List<T> {
    val out = ArrayDeque<T>()
    items.forEachIndexed { i, item -> if (i % 2 == 1) out.addLast(item) else out.addFirst(item) }
    return out
}

/** The apps last used, by [lastUsed] of each package, without [hidden] ones or nue itself. Only this profile's are known. */
fun recentApps(lastUsed: Map<String, Long>, apps: Collection<AppInfo>, hidden: Set<String>, own: String): List<AppInfo> = apps
    .filter { it.kind == EntryKind.APP && it.userSerial == 0L && it.packageName != own && it.key !in hidden && (lastUsed[it.packageName] ?: 0L) > 0L }
    .distinctBy { it.packageName }
    .sortedByDescending { lastUsed[it.packageName] }

object Recents {
    private const val HOUR = 60 * 60 * 1000L
    private const val WEEK = 7 * 24 * HOUR

    fun allowed(context: Context): Boolean = context.getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED

    /** When each package was last in front, as far back as this year. Empty without leave to know. */
    suspend fun lastUsed(context: Context): Map<String, Long> = withContext(Dispatchers.IO) {
        if (!allowed(context)) return@withContext emptyMap<String, Long>()
        val now = System.currentTimeMillis()
        runCatching {
            // By the year, which has everything's last use in one read. To next year: after the clock
            // was once set ahead, Android keeps what is used now under a day still to come.
            val usage = context.getSystemService(UsageStatsManager::class.java)
            val last = HashMap<String, Long>()
            usage.queryUsageStats(UsageStatsManager.INTERVAL_YEARLY, now - WEEK, now + 53 * WEEK)
                // Having only run in the background is not having been used.
                .filter { it.totalTimeInForeground > 0 }
                .forEach { last.merge(it.packageName, it.lastTimeUsed, ::maxOf) }
            // Those are written down once an app has been left, which can be after the home screen is
            // back: the app just come from would be missing. Its opening is known at once.
            val events = usage.queryEvents(now - HOUR, now + HOUR)
            val event = UsageEvents.Event()
            while (events.getNextEvent(event)) {
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last.merge(event.packageName, event.timeStamp, ::maxOf)
            }
            last
        }.getOrDefault(emptyMap())
    }

    /** nue's own switch; the list of every app only where a phone lacks that page. */
    fun ask(context: Context) {
        val page = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        for (intent in listOf(Intent(page).setData(Uri.fromParts("package", context.packageName, null)), page)) {
            if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }
}

/** Reads which apps were used last each time the home screen comes back. */
@Composable
fun ReadRecents(home: NueHome) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(home) {
        val reading = scope.launch { home.lastUsed = Recents.lastUsed(context) }
        onPauseOrDispose { reading.cancel() }
    }
}

@Composable
fun rememberRecents(home: NueHome): List<AppInfo> = remember(home.lastUsed, home.apps, home.hiddenApps) {
    recentApps(home.lastUsed, home.apps.values, home.hiddenApps, BuildConfig.APPLICATION_ID)
}

/** Says what the access is for before Android's own page asks for it. */
@Composable
fun AskForRecents(onClose: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.nue_recents_ask)) },
        text = { Text(stringResource(R.string.nue_recents_why)) },
        confirmButton = { TextButton({ onClose(); Recents.ask(context) }) { Text(stringResource(R.string.nue_recents_open)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.nue_recents_later)) } },
    )
}
