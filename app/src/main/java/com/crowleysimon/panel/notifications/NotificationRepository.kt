package com.crowleysimon.panel.notifications

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface NotifOps {
    fun cancel(key: String): Boolean
    fun snooze(key: String): Boolean

    /** Re-reads the system's state because cancel/snooze can silently no-op. */
    fun refresh()
}

const val DISMISS_VERIFY_DELAY_MS = 400L

@Singleton
class NotificationRepository @Inject constructor(
    private val ops: NotifOps,
    private val scheduler: Scheduler,
) {
    private val _items = MutableStateFlow<List<NotificationItem>>(emptyList())
    val items: StateFlow<List<NotificationItem>> = _items.asStateFlow()

    private val _snapshotAvailable = MutableStateFlow(true)
    val snapshotAvailable: StateFlow<Boolean> = _snapshotAvailable.asStateFlow()

    private val coordinator = DismissCoordinator(scheduler, ::performExpiredDismiss)
    private val _pendingDismissals = MutableStateFlow<Set<String>>(emptySet())
    val pendingDismissals: StateFlow<Set<String>> = _pendingDismissals.asStateFlow()

    /** Publishes one authoritative snapshot while retaining genuinely removed undo rows. */
    fun replaceAll(raw: List<NotificationItem>) {
        val active = raw.filter { shouldShow(it.flags) }
        // A missing original stays visible for undo during its bounded timeout. A same-key
        // replacement is not merged with the old instance and is never hidden by its undo state.
        val originals = active.map { it.key }.toSet()
        val removedPending = _items.value.filter { old ->
            old.key !in originals && coordinator.instanceForKey(old.key)?.postTime == old.postTime
        }
        _items.value = active + removedPending
        _snapshotAvailable.value = true
        publishPending()
    }

    /** The system list is unavailable, not authoritatively empty. Never leave stale actionable rows. */
    fun markSnapshotUnavailable() {
        _snapshotAvailable.value = false
        _items.value = emptyList()
    }

    fun dismiss(key: String) {
        val item = itemForKey(key) ?: return
        coordinator.dismiss(NotificationInstance(key, item.postTime))
        publishPending()
    }

    fun undoDismiss(key: String) {
        coordinator.undo(key)
        publishPending()
    }

    /** Keys, rather than render indices, cross the activation/dismissal boundary. */
    fun itemForKey(key: String): NotificationItem? = _items.value.find { it.key == key }

    private fun publishPending() {
        _pendingDismissals.value = _items.value.mapNotNull { item ->
            item.key.takeIf {
                coordinator.instanceForKey(item.key)?.postTime == item.postTime
            }
        }.toSet()
    }

    private fun performExpiredDismiss(instance: NotificationInstance) {
        val item = itemForKey(instance.key)
            ?.takeIf { it.postTime == instance.postTime } ?: return
        val key = instance.key
        val succeeded = if (needsSnoozeFirst(item.flags)) {
            ops.snooze(key) || ops.cancel(key)
        } else {
            ops.cancel(key) || ops.snooze(key)
        }
        if (succeeded) {
            _items.value = _items.value.filterNot {
                it.key == key && it.postTime == instance.postTime
            }
            // The system APIs are void and may silently no-op; verify against reality.
            scheduler.schedule(DISMISS_VERIFY_DELAY_MS, "verify-$key") { ops.refresh() }
        }
        publishPending()
        // Both failed: the item stays (and pending is already cleared) — the row snaps back.
    }
}
