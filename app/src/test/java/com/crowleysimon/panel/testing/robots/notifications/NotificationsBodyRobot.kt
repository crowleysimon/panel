package com.crowleysimon.panel.testing.robots.notifications

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.testing.robots.ScreenRobot
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.ui.screens.notifications.NotificationsBody

/** Owns notification-body fixtures, exact row selectors, and user gestures. */
class NotificationsBodyRobot(harness: ScreenTestHarness) :
    ScreenRobot<ScreenTestHarness>(harness) {

    private var shrinkingItems: SnapshotStateList<NotificationItem>? = null

    fun item(key: String, title: String) = NotificationItem(
        key = key,
        appName = "TestApp",
        icon = null,
        title = title,
        body = "body-$key",
        postTime = System.currentTimeMillis(),
    )

    fun show(
        items: List<NotificationItem>,
        selectedIndex: Int = 0,
        pendingKeys: Set<String> = emptySet(),
        now: Long = System.currentTimeMillis(),
        accessGranted: Boolean = true,
        onSelectedIndexChange: (Int) -> Unit = {},
        onOpen: (NotificationItem) -> Unit = {},
        onDismiss: (NotificationItem) -> Unit = {},
        onUndo: (NotificationItem) -> Unit = {},
        onRequestAccess: () -> Unit = {},
    ) {
        driver.setContent {
            MaterialTheme {
                NotificationsBody(
                    items = items,
                    selectedIndex = selectedIndex,
                    pendingKeys = pendingKeys,
                    now = now,
                    accessGranted = accessGranted,
                    onSelectedIndexChange = onSelectedIndexChange,
                    onOpen = onOpen,
                    onDismiss = onDismiss,
                    onUndo = onUndo,
                    onRequestAccess = onRequestAccess,
                )
            }
        }
    }

    fun showShrinkable(
        items: List<NotificationItem>,
        selectedIndex: Int,
        onSelectedIndexChange: (Int) -> Unit,
    ) {
        val stateItems = mutableStateListOf<NotificationItem>()
        stateItems.addAll(items)
        shrinkingItems = stateItems
        driver.setContent {
            MaterialTheme {
                NotificationsBody(
                    items = stateItems,
                    selectedIndex = selectedIndex,
                    pendingKeys = emptySet(),
                    now = System.currentTimeMillis(),
                    accessGranted = true,
                    onSelectedIndexChange = onSelectedIndexChange,
                    onOpen = {},
                    onDismiss = {},
                    onUndo = {},
                    onRequestAccess = {},
                )
            }
        }
    }

    fun removeItemAt(index: Int) {
        checkNotNull(shrinkingItems) { "No shrinkable notification list is showing" }.removeAt(index)
        waitForIdle()
    }

    fun assertEmptyState() {
        assertTextDisplayed("No notifications")
        assertTextDisplayed("Press Call for Quick settings")
    }

    fun assertAccessRow() = assertTextDisplayed("1 Notification access")
    fun requestAccess() = clickTag("notifications_access_row")
    fun assertTitle(title: String) = assertTextDisplayed(title)
    fun assertPendingUndoHint() = assertTextDisplayed("Dismissed — press → to undo")
    fun clickNotification(key: String) = clickTag("notif_$key")

    fun longPressNotification(key: String) = driver.withCompose {
        onNodeWithTag("notif_$key").performTouchInput { longClick() }
    }

    fun swipeNotificationLeft(key: String) = driver.withCompose {
        onNodeWithTag("notif_$key").performTouchInput { swipeLeft() }
    }

    fun pressLeft() = pressedKey(Key.DirectionLeft)
    fun pressRight() = pressedKey(Key.DirectionRight)
    fun pressCenter() = pressedKey(Key.DirectionCenter)
}
