package com.crowleysimon.panel.notifications

import android.app.Notification

const val MAX_PENDING_DISMISS_MS = 5000L

/** Group summaries would duplicate the rows underneath them. */
fun shouldShow(flags: Int): Boolean =
    (flags and Notification.FLAG_GROUP_SUMMARY) == 0

/** Ongoing notifications reject plain cancel; try snooze before cancel. */
fun needsSnoozeFirst(flags: Int): Boolean =
    (flags and Notification.FLAG_ONGOING_EVENT) != 0

/**
 * [enabledListeners] is the raw `Settings.Secure.ENABLED_NOTIFICATION_LISTENERS`
 * value: a colon-separated list of flattened component names.
 */
fun listenerEnabled(enabledListeners: String?, packageName: String): Boolean =
    enabledListeners?.split(':').orEmpty()
        .any { it.substringBefore('/') == packageName }

sealed interface OpenResult {
    data object Success : OpenResult
    data object Failed : OpenResult
}

/** Runs [send] and converts any failure (e.g. cancelled PendingIntent) into a result. */
fun attemptOpen(send: () -> Unit): OpenResult = try {
    send()
    OpenResult.Success
} catch (e: Exception) {
    OpenResult.Failed
}
