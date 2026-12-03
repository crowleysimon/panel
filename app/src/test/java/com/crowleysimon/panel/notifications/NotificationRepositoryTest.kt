package com.crowleysimon.panel.notifications

import android.app.Notification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationRepositoryTest {

    private class FakeScheduler : Scheduler {
        private val actions = mutableMapOf<String, () -> Unit>()
        override fun schedule(delayMs: Long, token: String, action: () -> Unit) {
            actions[token] = action
        }
        override fun cancel(token: String) { actions.remove(token) }
        fun fire(token: String) { actions.remove(token)?.invoke() }
    }

    private class FakeOps(
        var cancelResult: Boolean = true,
        var snoozeResult: Boolean = true,
    ) : NotifOps {
        val cancelled = mutableListOf<String>()
        val snoozed = mutableListOf<String>()
        var refreshCalled = false
        override fun cancel(key: String): Boolean { cancelled += key; return cancelResult }
        override fun snooze(key: String): Boolean { snoozed += key; return snoozeResult }
        override fun refresh() { refreshCalled = true }
    }

    private fun item(key: String, flags: Int = 0) = NotificationItem(
        key = key,
        appName = "app",
        icon = null,
        title = "title-$key",
        body = "body",
        postTime = 1_000L,
        flags = flags,
        contentIntent = null,
    )

    @Test
    fun `replaceAll filters group summaries`() {
        val repo = NotificationRepository(FakeOps(), FakeScheduler())

        repo.replaceAll(listOf(item("a"), item("b", Notification.FLAG_GROUP_SUMMARY), item("c")))

        assertEquals(listOf("a", "c"), repo.items.value.map { it.key })
    }

    @Test
    fun `pending rows stay listed, are indexable, and undo clears the pending state`() {
        val scheduler = FakeScheduler()
        val repo = NotificationRepository(FakeOps(), scheduler)

        repo.replaceAll(listOf(item("a"), item("b")))
        repo.dismiss("a")

        // Spec §5.2: pending rows stay in the list (dimmed in the UI), not hidden.
        assertEquals(listOf("a", "b"), repo.items.value.map { it.key })
        assertEquals(setOf("a"), repo.pendingDismissals.value)
        assertEquals("title-a", repo.itemForKey("a")?.title)
        assertEquals("title-b", repo.itemForKey("b")?.title)

        repo.undoDismiss("a")
        assertTrue(repo.pendingDismissals.value.isEmpty())
        scheduler.fire("a")                     // nothing scheduled anymore
        assertEquals(listOf("a", "b"), repo.items.value.map { it.key })
    }

    @Test
    fun `itemForKey resolves the right item after the list is reordered`() {
        val scheduler = FakeScheduler()
        val repo = NotificationRepository(FakeOps(), scheduler)

        repo.replaceAll(listOf(item("a"), item("b")))
        // The listener rewrites the list between render and activation — the deferred
        // minor: an index resolved now would point at the wrong notification.
        repo.replaceAll(listOf(item("b"), item("a")))

        assertEquals("title-a", repo.itemForKey("a")?.title)
        assertEquals("title-b", repo.itemForKey("b")?.title)
        assertNull(repo.itemForKey("missing"))
    }

    @Test
    fun `successful cancel after expiry removes the item`() {
        val scheduler = FakeScheduler()
        val ops = FakeOps()
        val repo = NotificationRepository(ops, scheduler)

        repo.replaceAll(listOf(item("a")))
        repo.dismiss("a")
        scheduler.fire("a")                     // undo window expired

        assertEquals(listOf("a"), ops.cancelled)
        assertTrue(ops.snoozed.isEmpty())
        assertTrue(repo.items.value.isEmpty())
    }

    @Test
    fun `cancel failure falls back to snooze`() {
        val scheduler = FakeScheduler()
        val ops = FakeOps(cancelResult = false)
        val repo = NotificationRepository(ops, scheduler)

        repo.replaceAll(listOf(item("a")))
        repo.dismiss("a")
        scheduler.fire("a")

        assertEquals(listOf("a"), ops.cancelled)
        assertEquals(listOf("a"), ops.snoozed)
        assertTrue(repo.items.value.isEmpty())
    }

    @Test
    fun `ongoing notifications try snooze first`() {
        val scheduler = FakeScheduler()
        val ops = FakeOps()
        val repo = NotificationRepository(ops, scheduler)

        repo.replaceAll(listOf(item("call", Notification.FLAG_ONGOING_EVENT)))
        repo.dismiss("call")
        scheduler.fire("call")

        assertEquals(listOf("call"), ops.snoozed)
        assertTrue(ops.cancelled.isEmpty())
        assertTrue(repo.items.value.isEmpty())
    }

    @Test
    fun `both dismissal strategies failing snaps the row back`() {
        val scheduler = FakeScheduler()
        val ops = FakeOps(cancelResult = false, snoozeResult = false)
        val repo = NotificationRepository(ops, scheduler)

        repo.replaceAll(listOf(item("sticky")))
        repo.dismiss("sticky")
        scheduler.fire("sticky")

        assertEquals(listOf("sticky"), ops.cancelled)
        assertEquals(listOf("sticky"), ops.snoozed)
        assertTrue(repo.pendingDismissals.value.isEmpty())
        assertEquals(listOf("sticky"), repo.items.value.map { it.key })   // snaps back to listed/normal
    }

    @Test
    fun `successful dismissal schedules a truth refresh of the system state`() {
        val scheduler = FakeScheduler()
        val ops = FakeOps()
        val repo = NotificationRepository(ops, scheduler)

        repo.replaceAll(listOf(item("a")))
        repo.dismiss("a")
        scheduler.fire("a")                     // undo window expired, cancel reported success
        assertFalse(ops.refreshCalled)          // verification is deferred, not immediate

        scheduler.fire("verify-a")              // the deferred truth check runs
        assertTrue(ops.refreshCalled)
    }

    @Test
    fun `snooze-fallback dismissal also schedules a truth refresh`() {
        val scheduler = FakeScheduler()
        val ops = FakeOps(cancelResult = false)
        val repo = NotificationRepository(ops, scheduler)

        repo.replaceAll(listOf(item("a")))
        repo.dismiss("a")
        scheduler.fire("a")
        scheduler.fire("verify-a")
        assertTrue(ops.refreshCalled)
    }

    @Test
    fun `fully failed dismissal schedules no truth refresh`() {
        val scheduler = FakeScheduler()
        val ops = FakeOps(cancelResult = false, snoozeResult = false)
        val repo = NotificationRepository(ops, scheduler)

        repo.replaceAll(listOf(item("sticky")))
        repo.dismiss("sticky")
        scheduler.fire("sticky")
        scheduler.fire("verify-sticky")         // never scheduled
        assertFalse(ops.refreshCalled)
    }
}
