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

/**
 * Holds optimistic dismissals for the undo window. The system cancel is only
 * issued when the window expires without an undo (spec §5.2).
 */
class DismissCoordinator(
    private val scheduler: Scheduler,
    private val onExpire: (String) -> Unit,
    private val expireMs: Long = MAX_PENDING_DISMISS_MS,
) {
    private val _pending = MutableStateFlow<Set<String>>(emptySet())
    val pending: StateFlow<Set<String>> = _pending.asStateFlow()

    fun dismiss(key: String) {
        if (key in _pending.value) return
        _pending.value = _pending.value + key
        scheduler.schedule(expireMs, key) { expire(key) }
    }

    fun undo(key: String) {
        if (key !in _pending.value) return
        scheduler.cancel(key)
        _pending.value = _pending.value - key
    }

    private fun expire(key: String) {
        if (key !in _pending.value) return
        _pending.value = _pending.value - key
        onExpire(key)
    }
}
