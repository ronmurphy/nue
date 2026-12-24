// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.os.Bundle
import android.service.media.MediaBrowserService
import android.view.KeyEvent
import android.widget.Toast
import dev.victorialauncher.R
import dev.victorialauncher.media.NowPlayingBus
import dev.victorialauncher.media.NowPlayingListenerService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Has an app that is not running go on with what it played last, without leaving the home screen.
 *
 * Asked in the ways Android has for it, the politest first: a session that is still there, the
 * service the app keeps for cars and watches, then the play button of a headset. An app may turn
 * all of them down, and is then opened.
 */
object Starter {
    private val scope = MainScope()
    private var job: Job? = null
    private val _starting = MutableStateFlow<String?>(null)
    /** The package being started. */
    val starting: StateFlow<String?> = _starting

    /** What a tap on the player opens while nothing plays. */
    var resting: String? = null

    private fun browser(context: Context, packageName: String): ComponentName? =
        context.packageManager.queryIntentServices(Intent(MediaBrowserService.SERVICE_INTERFACE).setPackage(packageName), 0)
            .firstOrNull { it.serviceInfo.exported }?.serviceInfo?.let { ComponentName(it.packageName, it.name) }

    private fun button(context: Context, packageName: String): ComponentName? =
        context.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(packageName), 0)
            .firstOrNull { it.activityInfo.exported }?.activityInfo?.let { ComponentName(it.packageName, it.name) }

    /** The apps that say they can be told to play. */
    fun players(context: Context): Set<String> {
        val pm = context.packageManager
        return (pm.queryIntentServices(Intent(MediaBrowserService.SERVICE_INTERFACE), 0).map { it.serviceInfo.packageName } +
            pm.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON), 0).map { it.activityInfo.packageName }).toSet()
    }

    fun open(context: Context, packageName: String): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    /** [here] says whether the home screen is still in front: an app must not come up over another. */
    fun start(context: Context, packageName: String, name: String, here: () -> Boolean) {
        val app = context.applicationContext
        job?.cancel()
        _starting.value = packageName
        job = scope.launch {
            try {
                if (viaSession(app, packageName) || viaBrowser(app, packageName) || viaButton(app, packageName)) return@launch
                if (here() && open(context, packageName)) Toast.makeText(app, app.getString(R.string.nue_start_opened, name), Toast.LENGTH_LONG).show()
            } finally {
                if (job === coroutineContext[Job]) _starting.value = null
            }
        }
    }

    private suspend fun viaSession(context: Context, packageName: String): Boolean {
        val session = runCatching {
            context.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(context, NowPlayingListenerService::class.java))
        }.getOrNull()?.firstOrNull { it.packageName == packageName } ?: return false
        session.transportControls.play()
        return plays(packageName, 2500)
    }

    private suspend fun viaBrowser(context: Context, packageName: String): Boolean {
        val service = browser(context, packageName) ?: return false
        val connected = CompletableDeferred<Boolean>()
        val browser = MediaBrowser(context, service, object : MediaBrowser.ConnectionCallback() {
            override fun onConnected() { connected.complete(true) }
            override fun onConnectionFailed() { connected.complete(false) }
            override fun onConnectionSuspended() { connected.complete(false) }
        }, Bundle().apply { putBoolean(MediaBrowserService.BrowserRoot.EXTRA_RECENT, true) })
        return try {
            browser.connect()
            if (withTimeoutOrNull(3000) { connected.await() } != true) return false
            MediaController(context, browser.sessionToken).transportControls.play()
            // Let go only once it plays by itself: until then this is what keeps the app alive.
            plays(packageName, 5000).also { if (it) delay(1500) }
        } catch (e: IllegalStateException) {
            false
        } catch (e: SecurityException) {
            false
        } finally {
            runCatching { browser.disconnect() }
        }
    }

    private suspend fun viaButton(context: Context, packageName: String): Boolean {
        val receiver = button(context, packageName) ?: return false
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) runCatching {
            context.sendBroadcast(
                Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(receiver).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY)),
            )
        }
        return plays(packageName, 3000)
    }

    private suspend fun plays(packageName: String, within: Long): Boolean = withTimeoutOrNull(within) {
        while (NowPlayingBus.state.value?.let { it.isPlaying && it.controller.packageName == packageName } != true) delay(100)
        true
    } ?: false
}
