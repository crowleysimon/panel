package com.crowleysimon.panel.notifications

import android.app.Notification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationCoreTest {

    @Test
    fun `group summaries are filtered out`() {
        assertTrue(shouldShow(flags = 0))
        assertFalse(shouldShow(flags = Notification.FLAG_GROUP_SUMMARY))
        assertFalse(shouldShow(flags = Notification.FLAG_GROUP_SUMMARY or 0x01))
    }

    @Test
    fun `ongoing notifications are dismissed snooze-first`() {
        assertTrue(needsSnoozeFirst(flags = Notification.FLAG_ONGOING_EVENT))
        assertTrue(needsSnoozeFirst(flags = Notification.FLAG_ONGOING_EVENT or Notification.FLAG_GROUP_SUMMARY))
        assertFalse(needsSnoozeFirst(flags = 0))
    }

    @Test
    fun `listener enabled parses colon separated grant list`() {
        assertTrue(listenerEnabled("com.crowleysimon.panel/.Main", "com.crowleysimon.panel"))
        assertTrue(
            listenerEnabled(
                "com.other/.Other:com.crowleysimon.panel/com.crowleysimon.panel.notifications.NotificationListener",
                "com.crowleysimon.panel",
            ),
        )
        assertFalse(listenerEnabled(null, "com.crowleysimon.panel"))
        assertFalse(listenerEnabled("", "com.crowleysimon.panel"))
        assertFalse(listenerEnabled("com.crowleysimon.panelx/.Main", "com.crowleysimon.panel"))
        assertFalse(listenerEnabled("com.other/.Other", "com.crowleysimon.panel"))
    }

    @Test
    fun `attemptOpen reports success and failure without throwing`() {
        assertEquals(OpenResult.Success, attemptOpen { })
        assertEquals(OpenResult.Failed, attemptOpen { throw IllegalStateException("boom") })
    }
}
