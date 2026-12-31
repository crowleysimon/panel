package com.crowleysimon.panel.notifications

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface Scheduler {
    fun schedule(delayMs: Long, token: String, action: () -> Unit)
    fun cancel(token: String)
}

/** Production scheduler; never constructed in unit tests. */
class HandlerScheduler(
    private val handler: Handler = Handler(Looper.getMainLooper()),
) : Scheduler {
    private val runnables = mutableMapOf<String, Runnable>()

    override fun schedule(delayMs: Long, token: String, action: () -> Unit) {
        cancel(token)
        val runnable = Runnable {
            runnables.remove(token)
            action()
        }
        runnables[token] = runnable
        handler.postDelayed(runnable, delayMs)
    }

    override fun cancel(token: String) {
        runnables.remove(token)?.let(handler::removeCallbacks)
    }
}

/** A stable notification key identifies the slot; its post time identifies this posting. */
data class NotificationInstance(val key: String, val postTime: Long)

/**
 * Holds optimistic dismissals for the undo window. Retaining the instance, not just the key,
 * prevents a same-key repost from being dismissed in the original posting's place.
 */
class DismissCoordinator(
    private val scheduler: Scheduler,
    private val onExpire: (NotificationInstance) -> Unit,
    private val expireMs: Long = MAX_PENDING_DISMISS_MS,
) {
    private val pendingInstances = mutableMapOf<String, NotificationInstance>()
    private val _pending = MutableStateFlow<Set<String>>(emptySet())
    val pending: StateFlow<Set<String>> = _pending.asStateFlow()

    fun dismiss(instance: NotificationInstance) {
        val key = instance.key
        if (key in pendingInstances) return
        pendingInstances[key] = instance
        _pending.value = pendingInstances.keys.toSet()
        scheduler.schedule(expireMs, key) { expire(instance) }
    }

    fun undo(key: String) {
        if (pendingInstances.remove(key) == null) return
        scheduler.cancel(key)
        _pending.value = pendingInstances.keys.toSet()
    }

    fun instanceForKey(key: String): NotificationInstance? = pendingInstances[key]

    private fun expire(instance: NotificationInstance) {
        val key = instance.key
        // A stale callback from a replaced timer must never expire the newer instance.
        if (pendingInstances[key] != instance) return
        pendingInstances.remove(key)
        _pending.value = pendingInstances.keys.toSet()
        onExpire(instance)
    }
}
