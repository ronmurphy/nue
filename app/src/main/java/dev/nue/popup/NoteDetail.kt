// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.popup

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle

/** One notification as an app's pop-up shows it: all of its text, and what can be done with it. */
class NoteDetail(val title: String, val body: String, val actions: List<Notification.Action>, private val suggested: List<String>) {
    /** The action that takes typed words, if it has one. */
    val reply: Notification.Action? = actions.firstOrNull { it.answers }
    /** The rest, as buttons. */
    val buttons: List<Notification.Action> =
        actions.filter { !it.answers && it.remoteInputs.isNullOrEmpty() && !it.title.isNullOrBlank() && it.actionIntent != null }.take(3)
    /** Answers to send with one tap: the app's own, else those Android thought of. */
    val quick: List<String> = if (reply == null) emptyList() else
        reply.remoteInputs.flatMap { it.choices?.toList().orEmpty() }.map { it.toString() }.ifEmpty { suggested }.filter { it.isNotBlank() }.take(3)

    companion object {
        private val Notification.Action.answers: Boolean
            get() = actionIntent != null && remoteInputs?.any { it.allowFreeFormInput } == true

        fun of(notification: Notification, suggested: List<String>): NoteDetail {
            val extras = notification.extras
            fun text(key: String) = extras?.getCharSequence(key)?.toString()?.trim().orEmpty()
            return NoteDetail(
                text(Notification.EXTRA_TITLE),
                text(Notification.EXTRA_BIG_TEXT).ifEmpty { text(Notification.EXTRA_TEXT) },
                notification.actions?.toList().orEmpty(), suggested,
            )
        }

        private fun send(context: Context, intent: PendingIntent, fill: Intent?): Boolean = runCatching {
            val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
            intent.send(context, 0, fill, null, null, null, options)
        }.isSuccess

        fun press(context: Context, action: Notification.Action) = send(context, action.actionIntent, null)
    }

    /** Sends [words] the way the notification's own reply box would. */
    fun answer(context: Context, words: String, chosen: Boolean): Boolean {
        val action = reply ?: return false
        val fill = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        val results = Bundle().apply { action.remoteInputs.filter { it.allowFreeFormInput }.forEach { putCharSequence(it.resultKey, words) } }
        RemoteInput.addResultsToIntent(action.remoteInputs, fill, results)
        RemoteInput.setResultsSource(fill, if (chosen) RemoteInput.SOURCE_CHOICE else RemoteInput.SOURCE_FREE_FORM_INPUT)
        return send(context, action.actionIntent, fill)
    }
}
