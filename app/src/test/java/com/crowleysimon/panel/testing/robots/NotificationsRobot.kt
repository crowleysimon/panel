package com.crowleysimon.panel.testing.robots

import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.crowleysimon.panel.R

/**
 * Layer-4 robot for the Notifications page (including notification rows and the
 * Now Playing media row), composing [PanelActivityRobot].
 */
class NotificationsRobot(private val panel: PanelActivityRobot) {

    /**
     * Listener access is a secure setting, not a runtime permission. Triggers a
     * pause/resume so `PanelActivity` observes the grant and refreshes.
     */
    fun grantListenerAccess() {
        val context = panel.context
        Settings.Secure.putString(
            context.contentResolver,
            ENABLED_NOTIFICATION_LISTENERS,
            "${context.packageName}/$INTERCEPTOR_CLASS",
        )
        panel.interruptAndResume()
    }

    fun revokeListenerAccessAndResume() {
        Settings.Secure.putString(
            panel.context.contentResolver,
            ENABLED_NOTIFICATION_LISTENERS,
            null,
        )
        panel.interruptAndResume()
    }

    fun awaitNotificationFocus(key: String) = panel.awaitListFocus("notif_$key")

    fun awaitAccessRowFocus() = panel.awaitListFocus("notifications_access_row")

    fun awaitNowPlayingFocus() = panel.awaitListFocus("now_playing_row")

    fun awaitEmptyState() {
        panel.composeRule.waitUntilAtLeastOneExists(
            hasText(panel.string(R.string.notifications_empty)),
            timeoutMillis = 5_000,
        )
    }

    fun awaitNowPlayingArrival() {
        panel.composeRule.waitUntilAtLeastOneExists(
            hasText(panel.string(R.string.now_playing_label)),
            timeoutMillis = 5_000,
        )
    }

    fun awaitNowPlayingRemoval() {
        val label = panel.string(R.string.now_playing_label)
        panel.composeRule.waitUntil(5_000) {
            panel.composeRule.onAllNodesWithText(label).fetchSemanticsNodes().isEmpty()
        }
    }

    fun awaitPlayHint() {
        panel.composeRule.waitUntilAtLeastOneExists(
            hasText(panel.string(R.string.now_playing_play)),
            timeoutMillis = 5_000,
        )
    }

    fun selectNext() = panel.pressKey(KeyEvent.KEYCODE_DPAD_DOWN)

    fun selectPrevious() = panel.pressKey(KeyEvent.KEYCODE_DPAD_UP)

    fun selectDigit(digit: Int) {
        require(digit in 0..9) { "Notification shortcuts are decimal digits" }
        panel.pressKey(KeyEvent.KEYCODE_0 + digit)
    }

    fun holdDigit(digit: Int, repeats: Int) {
        require(digit in 0..9) { "Notification shortcuts are decimal digits" }
        panel.holdKey(KeyEvent.KEYCODE_0 + digit, repeats)
    }

    fun confirmFocused() = panel.pressKey(KeyEvent.KEYCODE_DPAD_CENTER)

    fun holdConfirmFocused(repeats: Int) = panel.holdKey(KeyEvent.KEYCODE_DPAD_CENTER, repeats)

    fun dismissFocused() = panel.pressKey(KeyEvent.KEYCODE_DPAD_LEFT)

    fun undoFocused() = panel.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun tapNotification(key: String) {
        panel.composeRule.onNodeWithTag("notif_$key").performTouchInput { click() }
    }

    fun longPressNotification(key: String) {
        panel.composeRule.onNodeWithTag("notif_$key").performTouchInput { longClick() }
    }

    fun swipeNotificationLeft(key: String) {
        panel.composeRule.onNodeWithTag("notif_$key").performTouchInput { swipeLeft() }
    }

    fun clickBackTransport() = panel.composeRule.onNodeWithTag("now_playing_back").performClick()

    fun clickPlayPauseTransport() =
        panel.composeRule.onNodeWithTag("now_playing_play_pause").performClick()

    fun clickForwardTransport() =
        panel.composeRule.onNodeWithTag("now_playing_forward").performClick()

    fun clickOpenPlayer() = panel.composeRule.onNodeWithTag("now_playing_open").performClick()

    fun clickDismissHint() = panel.composeRule.onNodeWithText("←").performClick()

    fun clickUndoHint() = panel.composeRule.onNodeWithTag("undo-strip").performClick()

    fun clickCallHint() =
        panel.composeRule.onNodeWithText(panel.string(R.string.key_call)).performClick()

    fun clickHashHint() = panel.composeRule.onNodeWithText("#").performClick()

    fun assertNotificationsTitleDisplayed() = panel.assertNotificationsTitleDisplayed()

    fun assertNotificationsTitleAbsent() {
        panel.composeRule.onAllNodesWithText(panel.string(R.string.title_notifications))
            .onFirst()
            .assertDoesNotExist()
    }

    fun assertAccessPromptDisplayed() {
        panel.composeRule.onNodeWithText(panel.string(R.string.notifications_no_access))
            .assertIsDisplayed()
        panel.composeRule.onNodeWithText(panel.string(R.string.notifications_empty))
            .assertDoesNotExist()
    }

    fun assertAccessRowSelected() {
        panel.composeRule.onNodeWithTag("notifications_access_row").assertIsSelected()
    }

    fun assertEmptyStateDisplayed() {
        panel.composeRule.onNodeWithText(panel.string(R.string.notifications_empty))
            .assertIsDisplayed()
        panel.composeRule.onNodeWithText(panel.string(R.string.notifications_empty_hint))
            .assertIsDisplayed()
    }

    fun assertEmptyStateAbsent() {
        panel.composeRule.onNodeWithText(panel.string(R.string.notifications_empty))
            .assertDoesNotExist()
    }

    fun assertNotificationSelected(key: String) {
        panel.composeRule.onNodeWithTag("notif_$key").assertIsSelected()
    }

    fun assertNotificationDisplayed(key: String) {
        panel.composeRule.onNodeWithTag("notif_$key").assertIsDisplayed()
    }

    fun assertUndoHintOnRow(key: String) {
        val undoHint = panel.string(R.string.notifications_undo_hint)
        panel.composeRule.onNode(hasTestTag("notif_$key") and hasAnyDescendant(hasText(undoHint)))
            .assertIsDisplayed()
    }

    fun assertUndoHintCount(count: Int) {
        panel.composeRule.onAllNodesWithText(panel.string(R.string.notifications_undo_hint))
            .assertCountEquals(count)
    }

    fun assertPendingRowRestored(title: String) {
        panel.composeRule.onNodeWithText(panel.string(R.string.notifications_undo_hint))
            .assertDoesNotExist()
        panel.composeRule.onNodeWithText("1 $title").assertIsDisplayed()
    }

    fun assertNowPlayingSelected() {
        panel.composeRule.onNodeWithTag("now_playing_row").assertIsSelected()
    }

    fun assertNowPlayingDisplayed() {
        panel.composeRule.onNodeWithTag("now_playing_row").assertIsDisplayed()
    }

    fun assertNowPlayingDetails(title: String, subtitle: String) {
        panel.composeRule.onNodeWithText(panel.string(R.string.now_playing_label))
            .assertIsDisplayed()
        panel.composeRule.onNodeWithText("1 $title").assertIsDisplayed()
        panel.composeRule.onNodeWithText(subtitle).assertIsDisplayed()
    }

    fun assertPlayingHintsDisplayed() {
        panel.composeRule.onNodeWithText(panel.string(R.string.now_playing_pause))
            .assertIsDisplayed()
        panel.composeRule.onNodeWithText(panel.string(R.string.now_playing_skip_back))
            .assertIsDisplayed()
        panel.composeRule.onNodeWithText(panel.string(R.string.now_playing_skip_forward))
            .assertIsDisplayed()
        panel.composeRule.onNodeWithText(panel.string(R.string.hint_open)).assertIsDisplayed()
    }

    fun assertPlayHintDisplayed() {
        panel.composeRule.onNodeWithText(panel.string(R.string.now_playing_play))
            .assertIsDisplayed()
    }

    fun assertPlayHintAbsent() {
        panel.composeRule.onNodeWithText(panel.string(R.string.now_playing_play))
            .assertDoesNotExist()
    }

    fun assertDismissHintDisplayed() {
        panel.composeRule.onNodeWithText(panel.string(R.string.hint_dismiss)).assertIsDisplayed()
    }

    fun assertDismissHintCount(count: Int) {
        panel.composeRule.onAllNodesWithText(panel.string(R.string.hint_dismiss))
            .assertCountEquals(count)
    }

    fun assertUndoHintLabelDisplayed() {
        panel.composeRule.onNodeWithText(panel.string(R.string.hint_undo)).assertIsDisplayed()
    }

    fun assertUndoHintLabelCount(count: Int) {
        panel.composeRule.onAllNodesWithText(panel.string(R.string.hint_undo))
            .assertCountEquals(count)
    }

    private companion object {
        const val ENABLED_NOTIFICATION_LISTENERS = "enabled_notification_listeners"
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
    }
}
