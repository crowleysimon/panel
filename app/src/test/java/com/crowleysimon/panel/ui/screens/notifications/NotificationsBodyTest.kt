package com.crowleysimon.panel.ui.screens.notifications

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.crowleysimon.panel.notifications.NotificationItem
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationsBodyTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun item(key: String, title: String) = NotificationItem(
        key = key,
        appName = "TestApp",
        icon = null,
        title = title,
        body = "body-$key",
        postTime = System.currentTimeMillis(),
    )

    private fun body(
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
        composeRule.setContent {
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

    @Test
    fun emptyStateShowsMessageAndNextStepHint() {
        body(items = emptyList())
        composeRule.onNodeWithText("No notifications").assertIsDisplayed()
        composeRule.onNodeWithText("Press Call for Quick settings").assertIsDisplayed()
    }

    @Test
    fun missingAccessShowsGrantRowInsteadOfList() {
        var requested = false
        body(
            items = listOf(item("a", "Alpha")),
            accessGranted = false,
            onRequestAccess = { requested = true },
        )
        composeRule.onNodeWithText("1 Notification access").assertIsDisplayed()
        composeRule.onNodeWithTag("notifications_access_row").performClick()
        assertEquals(true, requested)
    }

    @Test
    fun numberedTitleAndTapRouteToOpen() {
        var opened: NotificationItem? = null
        body(items = listOf(item("a", "Alpha")), onOpen = { opened = it })
        composeRule.onNodeWithText("1 Alpha").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_a").performClick()
        assertEquals("a", opened?.key)
    }

    @Test
    fun longPressDismisses() {
        var dismissed: NotificationItem? = null
        body(items = listOf(item("a", "Alpha")), onDismiss = { dismissed = it })
        composeRule.onNodeWithTag("notif_a").performTouchInput { longClick() }
        assertEquals("a", dismissed?.key)
    }

    @Test
    fun swipeDismisses() {
        var dismissed: NotificationItem? = null
        body(items = listOf(item("a", "Alpha")), onDismiss = { dismissed = it })
        composeRule.onNodeWithTag("notif_a").performTouchInput { swipeLeft() }
        assertEquals("a", dismissed?.key)
    }

    @Test
    fun pendingRowShowsHintAndTapUndoesInsteadOfOpening() {
        var undone: NotificationItem? = null
        var opened: NotificationItem? = null
        body(
            items = listOf(item("a", "Alpha")),
            pendingKeys = setOf("a"),
            onUndo = { undone = it },
            onOpen = { opened = it },
        )
        composeRule.onNodeWithText("Dismissed — press → to undo").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_a").performClick()
        assertEquals("a", undone?.key)
        assertEquals(null, opened)
    }

    @Test
    fun shrinkClampsSelectionBackIntoRange() {
        var clampedTo = -1
        val items = androidx.compose.runtime.mutableStateListOf<NotificationItem>()
        items.addAll(listOf(item("a", "Alpha"), item("b", "Beta")))
        composeRule.setContent {
            MaterialTheme {
                NotificationsBody(
                    items = items,
                    selectedIndex = 1,
                    pendingKeys = emptySet(),
                    now = System.currentTimeMillis(),
                    accessGranted = true,
                    onSelectedIndexChange = { clampedTo = it },
                    onOpen = {},
                    onDismiss = {},
                    onUndo = {},
                    onRequestAccess = {},
                )
            }
        }
        composeRule.onNodeWithText("1 Alpha").assertIsDisplayed()
        items.removeAt(1)                       // list shrinks under the selection
        composeRule.waitForIdle()
        assertEquals(0, clampedTo)
    }

    @Test
    fun leftKeyDismissesTheFocusedRow() {
        var dismissed: NotificationItem? = null
        body(items = listOf(item("a", "Alpha")), onDismiss = { dismissed = it })
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionLeft) }
        assertEquals("a", dismissed?.key)
    }

    @Test
    fun leftKeyOnAPendingRowDoesNotDismissAgain() {
        var dismissed: NotificationItem? = null
        body(
            items = listOf(item("a", "Alpha")),
            pendingKeys = setOf("a"),
            onDismiss = { dismissed = it },
        )
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionLeft) }
        assertEquals(null, dismissed)
    }

    @Test
    fun rightKeyUndoesThePendingRow() {
        var undone: NotificationItem? = null
        body(
            items = listOf(item("a", "Alpha")),
            pendingKeys = setOf("a"),
            onUndo = { undone = it },
        )
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        assertEquals("a", undone?.key)
    }

    @Test
    fun centerKeyOpensTheFocusedRow() {
        var opened: NotificationItem? = null
        body(items = listOf(item("a", "Alpha")), onOpen = { opened = it })
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        assertEquals("a", opened?.key)
    }

    @Test
    fun centerKeyOnAPendingRowUndoesInsteadOfOpening() {
        var undone: NotificationItem? = null
        var opened: NotificationItem? = null
        body(
            items = listOf(item("a", "Alpha")),
            pendingKeys = setOf("a"),
            onUndo = { undone = it },
            onOpen = { opened = it },
        )
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        assertEquals("a", undone?.key)
        assertEquals(null, opened)
    }
}
