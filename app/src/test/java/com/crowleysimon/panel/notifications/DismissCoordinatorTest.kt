package com.crowleysimon.panel.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Timer boundary: identity-bearing callbacks are safe when a key is reused. */
class DismissCoordinatorTest {
    private class FakeScheduler : Scheduler {
        val delays = mutableMapOf<String, Long>()
        private val actions = mutableMapOf<String, () -> Unit>()
        override fun schedule(delayMs: Long, token: String, action: () -> Unit) {
            delays[token] = delayMs
            actions[token] = action
        }
        override fun cancel(token: String) {
            delays.remove(token)
            actions.remove(token)
        }
        fun fire(token: String) { actions.remove(token)?.invoke() }
        fun isScheduled(token: String) = token in actions
    }

    private fun fixture() = Triple(
        FakeScheduler(),
        mutableListOf<NotificationInstance>(),
        { scheduler: FakeScheduler, expired: MutableList<NotificationInstance> ->
            DismissCoordinator(scheduler, { expired += it })
        },
    )

    @Test
    fun `dismiss adds pending with the spec delay`() {
        val (scheduler, expired, make) = fixture()
        val coordinator = make(scheduler, expired)
        coordinator.dismiss(NotificationInstance("key1", 1))
        assertEquals(setOf("key1"), coordinator.pending.value)
        assertEquals(5000L, scheduler.delays["key1"])
    }

    @Test
    fun `undo cancels the pending expire`() {
        val (scheduler, expired, make) = fixture()
        val coordinator = make(scheduler, expired)
        coordinator.dismiss(NotificationInstance("key1", 1))
        coordinator.undo("key1")
        scheduler.fire("key1")
        assertTrue(coordinator.pending.value.isEmpty())
        assertTrue(expired.isEmpty())
    }

    @Test
    fun `expiry removes pending and fires original instance once`() {
        val (scheduler, expired, make) = fixture()
        val coordinator = make(scheduler, expired)
        val original = NotificationInstance("key1", 1)
        coordinator.dismiss(original)
        scheduler.fire("key1")
        assertTrue(coordinator.pending.value.isEmpty())
        assertEquals(listOf(original), expired)
    }

    @Test
    fun `double dismiss is idempotent for the original instance`() {
        val (scheduler, expired, make) = fixture()
        val coordinator = make(scheduler, expired)
        coordinator.dismiss(NotificationInstance("key1", 1))
        coordinator.dismiss(NotificationInstance("key1", 1))
        assertEquals(1, scheduler.delays.size)
        assertEquals(setOf("key1"), coordinator.pending.value)
    }

    @Test
    fun `undo of unknown key is a no-op`() {
        val (scheduler, expired, make) = fixture()
        val coordinator = make(scheduler, expired)
        coordinator.undo("never-dismissed")
        assertTrue(coordinator.pending.value.isEmpty())
        assertTrue(scheduler.delays.isEmpty())
    }
}
