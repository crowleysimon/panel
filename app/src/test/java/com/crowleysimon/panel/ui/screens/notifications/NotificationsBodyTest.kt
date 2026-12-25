package com.crowleysimon.panel.ui.screens.notifications

import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.testing.robots.notifications.NotificationsBodyRobot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationsBodyTest {

    @get:Rule
    val screen = ScreenTestHarness()

    private val notifications = NotificationsBodyRobot(screen)

    @Test
    fun emptyStateShowsMessageAndNextStepHint() {
        notifications.show(items = emptyList())
        notifications.assertEmptyState()
    }

    @Test
    fun missingAccessShowsGrantRowInsteadOfList() {
        var requested = false
        notifications.show(
            items = listOf(notifications.item("a", "Alpha")),
            accessGranted = false,
            onRequestAccess = { requested = true },
        )
        notifications.assertAccessRow()
        notifications.requestAccess()
        assertEquals(true, requested)
    }

    @Test
    fun numberedTitleAndTapRouteToOpen() {
        var opened: NotificationItem? = null
        notifications.show(
            items = listOf(notifications.item("a", "Alpha")),
            onOpen = { opened = it },
        )
        notifications.assertTitle("1 Alpha")
        notifications.clickNotification("a")
        assertEquals("a", opened?.key)
    }

    @Test
    fun longPressDismisses() {
        var dismissed: NotificationItem? = null
        notifications.show(
            items = listOf(notifications.item("a", "Alpha")),
            onDismiss = { dismissed = it },
        )
        notifications.longPressNotification("a")
        assertEquals("a", dismissed?.key)
    }

    @Test
    fun swipeDismisses() {
        var dismissed: NotificationItem? = null
        notifications.show(
            items = listOf(notifications.item("a", "Alpha")),
            onDismiss = { dismissed = it },
        )
        notifications.swipeNotificationLeft("a")
        assertEquals("a", dismissed?.key)
    }

    @Test
    fun pendingRowShowsHintAndTapUndoesInsteadOfOpening() {
        var undone: NotificationItem? = null
        var opened: NotificationItem? = null
        notifications.show(
            items = listOf(notifications.item("a", "Alpha")),
            pendingKeys = setOf("a"),
            onUndo = { undone = it },
            onOpen = { opened = it },
        )
        notifications.assertPendingUndoHint()
        notifications.clickNotification("a")
        assertEquals("a", undone?.key)
        assertEquals(null, opened)
    }

    @Test
    fun shrinkClampsSelectionBackIntoRange() {
        var clampedTo = -1
        notifications.showShrinkable(
            items = listOf(notifications.item("a", "Alpha"), notifications.item("b", "Beta")),
            selectedIndex = 1,
            onSelectedIndexChange = { clampedTo = it },
        )
        notifications.assertTitle("1 Alpha")
        notifications.removeItemAt(1) // list shrinks under the selection
        assertEquals(0, clampedTo)
    }

    @Test
    fun leftKeyDismissesTheFocusedRow() {
        var dismissed: NotificationItem? = null
        notifications.show(
            items = listOf(notifications.item("a", "Alpha")),
            onDismiss = { dismissed = it },
        )
        notifications.pressLeft()
        assertEquals("a", dismissed?.key)
    }

    @Test
    fun leftKeyOnAPendingRowDoesNotDismissAgain() {
        var dismissed: NotificationItem? = null
        notifications.show(
            items = listOf(notifications.item("a", "Alpha")),
            pendingKeys = setOf("a"),
            onDismiss = { dismissed = it },
        )
        notifications.pressLeft()
        assertEquals(null, dismissed)
    }

    @Test
    fun rightKeyUndoesThePendingRow() {
        var undone: NotificationItem? = null
        notifications.show(
            items = listOf(notifications.item("a", "Alpha")),
            pendingKeys = setOf("a"),
            onUndo = { undone = it },
        )
        notifications.pressRight()
        assertEquals("a", undone?.key)
    }

    @Test
    fun centerKeyOpensTheFocusedRow() {
        var opened: NotificationItem? = null
        notifications.show(
            items = listOf(notifications.item("a", "Alpha")),
            onOpen = { opened = it },
        )
        notifications.pressCenter()
        assertEquals("a", opened?.key)
    }

    @Test
    fun centerKeyOnAPendingRowUndoesInsteadOfOpening() {
        var undone: NotificationItem? = null
        var opened: NotificationItem? = null
        notifications.show(
            items = listOf(notifications.item("a", "Alpha")),
            pendingKeys = setOf("a"),
            onUndo = { undone = it },
            onOpen = { opened = it },
        )
        notifications.pressCenter()
        assertEquals("a", undone?.key)
        assertEquals(null, opened)
    }
}
