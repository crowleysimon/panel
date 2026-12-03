package com.crowleysimon.panel.notifications

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production [NotifOps]: delegates to the bound listener instance at call time
 * (the service connects/disconnects independently of this singleton). Bodies
 * moved verbatim from the deleted NotificationStore object.
 */
@Singleton
class ListenerNotifOps @Inject constructor() : NotifOps {

    override fun cancel(key: String): Boolean {
        val listener = NotificationListener.instance ?: return false
        return try {
            listener.cancelNotification(key)
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun snooze(key: String): Boolean {
        val listener = NotificationListener.instance ?: return false
        return try {
            listener.snoozeNotification(key, Long.MAX_VALUE / 2)
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun refresh() {
        NotificationListener.instance?.refreshNow()
    }
}
