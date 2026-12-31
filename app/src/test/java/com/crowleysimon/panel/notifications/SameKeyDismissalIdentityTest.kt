package com.crowleysimon.panel.notifications

import com.crowleysimon.panel.testing.FakeNotifOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SameKeyDismissalIdentityTest {
    private class TestScheduler : Scheduler {
        val actions = mutableMapOf<String, () -> Unit>()
        override fun schedule(delayMs: Long, token: String, action: () -> Unit) {
            actions[token] = action
        }
        override fun cancel(token: String) { actions.remove(token) }
        fun expire(key: String = "k") = actions.getValue(key).invoke()
    }

    @Test
    fun `same-key replacement survives the original instance expiry`() {
        val ops = FakeNotifOps()
        val scheduler = TestScheduler()
        val repository = NotificationRepository(ops, scheduler)
        val original = item(time = 100)
        repository.replaceAll(listOf(original))
        repository.dismiss("k")

        // The original remains pending for undo when its genuine removal is observed.
        repository.replaceAll(emptyList())
        assertEquals(setOf("k"), repository.pendingDismissals.value)
        val replacement = item(time = 200)
        repository.replaceAll(listOf(replacement))

        assertEquals(listOf(replacement), repository.items.value)
        assertTrue(repository.pendingDismissals.value.isEmpty())
        scheduler.expire()
        assertTrue(ops.cancelled.isEmpty())
        assertTrue(ops.snoozed.isEmpty())
        repository.replaceAll(listOf(replacement))
        assertEquals(listOf(replacement), repository.items.value)
    }

    @Test
    fun `genuinely missing original still expires normally`() {
        val ops = FakeNotifOps()
        val scheduler = TestScheduler()
        val repository = NotificationRepository(ops, scheduler)
        val original = item(time = 100)
        repository.replaceAll(listOf(original))
        repository.dismiss("k")
        repository.replaceAll(emptyList())
        scheduler.expire()

        assertEquals(listOf("k"), ops.cancelled)
        assertTrue(repository.items.value.isEmpty())
    }

    private fun item(time: Long) = NotificationItem(
        key = "k", appName = "app", icon = null, title = "title", body = "body", postTime = time,
    )
}
