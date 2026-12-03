package com.crowleysimon.panel.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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

        fun fire(token: String) {
            actions.remove(token)?.invoke()
        }

        fun isScheduled(token: String) = token in actions
    }

    @Test
    fun `dismiss adds pending with the spec delay`() {
        val scheduler = FakeScheduler()
        val expired = mutableListOf<String>()
        val coordinator = DismissCoordinator(scheduler, { expired += it })

        coordinator.dismiss("key1")

        assertEquals(setOf("key1"), coordinator.pending.value)
        assertEquals(5000L, scheduler.delays["key1"])
    }

    @Test
    fun `undo cancels the pending expire`() {
        val scheduler = FakeScheduler()
        val expired = mutableListOf<String>()
        val coordinator = DismissCoordinator(scheduler, { expired += it })

        coordinator.dismiss("key1")
        coordinator.undo("key1")
        scheduler.fire("key1")              // even if something fires, action is gone

        assertTrue(coordinator.pending.value.isEmpty())
        assertTrue(expired.isEmpty())
    }

    @Test
    fun `expiry removes pending and fires exactly once`() {
        val scheduler = FakeScheduler()
        val expired = mutableListOf<String>()
        val coordinator = DismissCoordinator(scheduler, { expired += it })

        coordinator.dismiss("key1")
        scheduler.fire("key1")
        assertTrue(coordinator.pending.value.isEmpty())
        assertEquals(listOf("key1"), expired)
    }

    @Test
    fun `double dismiss is idempotent`() {
        val scheduler = FakeScheduler()
        val coordinator = DismissCoordinator(scheduler, { })

        coordinator.dismiss("key1")
        coordinator.dismiss("key1")

        assertEquals(1, scheduler.delays.size)
        assertEquals(setOf("key1"), coordinator.pending.value)
    }

    @Test
    fun `undo of unknown key is a no-op`() {
        val scheduler = FakeScheduler()
        val coordinator = DismissCoordinator(scheduler, { })

        coordinator.undo("never-dismissed")

        assertTrue(coordinator.pending.value.isEmpty())
        assertTrue(scheduler.delays.isEmpty())
    }
}
