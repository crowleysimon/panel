package com.crowleysimon.panel.notifications

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

interface NotifOps {
    fun cancel(key: String): Boolean
    fun snooze(key: String): Boolean

    /**
     * Re-reads the system's actual notification state into the repository.
     * Android's cancel/snooze APIs are `void` and can silently no-op, so the
     * repository schedules this after a successful dismissal to let reality
     * correct the optimistic removal (spec §5.2: the row must not lie).
     */
    fun refresh()
}

/** Delay before the post-dismiss truth check; long enough for a honored cancel to land. */
const val DISMISS_VERIFY_DELAY_MS = 400L

@Singleton
class NotificationRepository @Inject constructor(
    private val ops: NotifOps,
    private val scheduler: Scheduler,
) {
    private val _items = MutableStateFlow<List<NotificationItem>>(emptyList())
    val items: StateFlow<List<NotificationItem>> = _items.asStateFlow()

    private val coordinator =
        DismissCoordinator(scheduler, ::performExpiredDismiss, MAX_PENDING_DISMISS_MS)
    val pendingDismissals: StateFlow<Set<String>> = coordinator.pending

    fun replaceAll(raw: List<NotificationItem>) {
        _items.value = raw.filter { shouldShow(it.flags) }
    }

    fun dismiss(key: String) = coordinator.dismiss(key)

    fun undoDismiss(key: String) = coordinator.undo(key)

    /**
     * Resolves a notification by its stable key. Keys — never list indices — cross the
     * render/activation boundary: the listener can rewrite the list in between (the
     * deferred stale-index minor).
     */
    fun itemForKey(key: String): NotificationItem? = _items.value.find { it.key == key }

    private fun performExpiredDismiss(key: String) {
        val item = _items.value.find { it.key == key }
        val succeeded = if (item != null && needsSnoozeFirst(item.flags)) {
            ops.snooze(key) || ops.cancel(key)
        } else {
            ops.cancel(key) || ops.snooze(key)
        }
        if (succeeded) {
            _items.value = _items.value.filterNot { it.key == key }
            // The system APIs are void and may silently no-op; verify against reality.
            scheduler.schedule(DISMISS_VERIFY_DELAY_MS, "verify-$key") { ops.refresh() }
        }
        // Both failed: the item stays (and pending is already cleared) — the row snaps back.
    }
}
