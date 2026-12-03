package com.crowleysimon.panel

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.holdHardwareKey
import com.crowleysimon.panel.testing.nextAppStartedIntent
import com.crowleysimon.panel.testing.pressHardwareKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Clock
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The notifications list at tier 4: empty state (B2), pending-row keys (B10), the
 * screen's digit path (B15), the shrink clamp (B16) and the touch gestures
 * (B17), all on the real activity with the real repository.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class NotificationInteractionFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var clock: Clock

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int, vararg args: Any): String =
        if (args.isEmpty()) context().getString(id) else context().getString(id, *args)

    private fun leaveSetup() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
    }

    private fun grantListenerAccess() {
        Settings.Secure.putString(
            context().contentResolver,
            "enabled_notification_listeners",
            "${context().packageName}/$INTERCEPTOR_CLASS",
        )
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    private fun seed(vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        composeRule.waitForIdle()
    }

    private fun item(
        key: String,
        title: String,
        contentIntent: PendingIntent? = null,
    ) = NotificationItem(
        key = key,
        appName = APP_NAME,
        icon = null,
        title = title,
        body = "body of $title",
        postTime = clock.millis(),
        contentIntent = contentIntent,
    )

    private fun intentFor(title: String): PendingIntent = PendingIntent.getActivity(
        context(),
        title.hashCode(),
        Intent("com.crowleysimon.panel.PROBE", Uri.parse("panel-probe://$title")),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun nextActivityIntent(): Intent? {
        var started: Intent? = null
        composeRule.runOnUiThread { started = nextAppStartedIntent() }
        return started
    }

    @Test
    fun anEmptyRepositoryShowsTheEmptyStateOnTheRealScreen() {
        leaveSetup()
        grantListenerAccess()

        composeRule.onNodeWithText(string(R.string.notifications_empty)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.notifications_empty_hint)).assertIsDisplayed()
    }

    @Test
    fun okOnAPendingRowUndoesInsteadOfOpening() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))
        composeRule.awaitListFocus("notif_a")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(setOf("a"), repository.pendingDismissals.value)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(emptySet<String>(), repository.pendingDismissals.value)
        composeRule.onNodeWithText(string(R.string.notifications_undo_hint)).assertDoesNotExist()
        composeRule.onNodeWithText("1 $ALPHA").assertIsDisplayed()
        assertNull("undo must not open the notification", nextActivityIntent())

        // LEFT on a pending row is inert; the coordinator is idempotent, so the
        // observable is that the pending set does not change on a second LEFT.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(setOf("a"), repository.pendingDismissals.value)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(setOf("a"), repository.pendingDismissals.value)
    }

    @Test
    fun aDigitSelectsAndOpensTheNthNotification() {
        leaveSetup()
        grantListenerAccess()
        seed(
            item("a", ALPHA, contentIntent = intentFor(ALPHA)),
            item("b", BETA, contentIntent = intentFor(BETA)),
        )
        composeRule.awaitListFocus("notif_a")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_2)

        composeRule.onNodeWithTag("notif_b").assertIsSelected()
        assertEquals(uriFor(BETA), nextActivityIntent()?.data)
        assertNull(nextActivityIntent())
    }

    @Test
    fun aHeldDigitOpensTheNotificationOnce() {
        leaveSetup()
        grantListenerAccess()
        seed(
            item("a", ALPHA, contentIntent = intentFor(ALPHA)),
            item("b", BETA, contentIntent = intentFor(BETA)),
        )
        composeRule.awaitListFocus("notif_a")

        composeRule.holdHardwareKey(KeyEvent.KEYCODE_2, repeats = 3)

        assertEquals(uriFor(BETA), nextActivityIntent()?.data)
        assertNull("a held digit must not re-open the row", nextActivityIntent())
    }

    @Test
    fun aShrinkingListClampsTheSelectionToTheLastRow() {
        leaveSetup()
        grantListenerAccess()
        seed(
            item("a", ALPHA, contentIntent = intentFor(ALPHA)),
            item("b", BETA, contentIntent = intentFor(BETA)),
        )
        composeRule.awaitListFocus("notif_a")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("notif_b").assertIsSelected()

        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))

        composeRule.onNodeWithTag("notif_a").assertIsSelected()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("the clamped selection must still open row one", uriFor(ALPHA), nextActivityIntent()?.data)
    }

    @Test
    fun anInsertionAtTheTopKeepsTheFocusedNotification() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA), item("b", BETA))
        composeRule.awaitListFocus("notif_a")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("notif_b").assertIsSelected()

        // A live arrival lands at the top and pushes both rows down. The ring
        // must stay on the notification it was on, not slide with the index.
        seed(item("c", GAMMA), item("a", ALPHA), item("b", BETA))

        composeRule.onNodeWithTag("notif_c").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_b").assertIsSelected()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(
            "LEFT must dismiss the focused row, not the new one",
            setOf("b"),
            repository.pendingDismissals.value,
        )
    }

    @Test
    fun tappingARowOpensIt() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))
        composeRule.awaitListFocus("notif_a")

        composeRule.onNodeWithTag("notif_a").performTouchInput { click() }

        assertEquals(uriFor(ALPHA), nextActivityIntent()?.data)
    }

    @Test
    fun longPressingARowDismissesIt() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA))
        composeRule.awaitListFocus("notif_a")

        composeRule.onNodeWithTag("notif_a").performTouchInput { longClick() }

        assertEquals(setOf("a"), repository.pendingDismissals.value)
    }

    @Test
    fun swipingARowLeftDismissesIt() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA))
        composeRule.awaitListFocus("notif_a")

        composeRule.onNodeWithTag("notif_a").performTouchInput { swipeLeft() }

        assertEquals(setOf("a"), repository.pendingDismissals.value)
    }

    @Test
    fun tappingAPendingRowUndoesIt() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))
        composeRule.awaitListFocus("notif_a")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(setOf("a"), repository.pendingDismissals.value)

        composeRule.onNodeWithTag("notif_a").performTouchInput { click() }

        assertEquals(emptySet<String>(), repository.pendingDismissals.value)
        assertNull(nextActivityIntent())
    }

    private fun uriFor(title: String) = Uri.parse("panel-probe://$title")

    private companion object {
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
        const val APP_NAME = "ProbeApp"
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val GAMMA = "Gamma"
    }
}
