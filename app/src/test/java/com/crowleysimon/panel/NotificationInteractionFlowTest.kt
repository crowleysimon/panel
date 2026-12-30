package com.crowleysimon.panel

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.testing.robots.NotificationsRobot
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.SetupRobot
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
    val panel = PanelActivityRobot()

    private val setup = SetupRobot(panel)
    private val notifications = NotificationsRobot(panel)

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var clock: Clock

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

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

    private fun seed(vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        panel.waitForIdle()
    }

    private fun uriFor(title: String): Uri = Uri.parse("panel-probe://$title")

    private fun intentFor(title: String): PendingIntent = PendingIntent.getActivity(
        context(),
        title.hashCode(),
        Intent("com.crowleysimon.panel.PROBE", uriFor(title)),
        PendingIntent.FLAG_IMMUTABLE,
    )

    @Test
    fun anEmptyRepositoryShowsTheEmptyStateOnTheRealScreen() {
        setup.leaveSetup()
        notifications.grantListenerAccess()

        notifications.assertEmptyStateDisplayed()
    }

    @Test
    fun okOnAPendingRowUndoesInsteadOfOpening() {
        setup.leaveSetup()
        notifications.grantListenerAccess()
        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))
        notifications.awaitNotificationFocus("a")
        notifications.dismissFocused()
        assertEquals(setOf("a"), repository.pendingDismissals.value)

        notifications.confirmFocused()

        assertEquals(emptySet<String>(), repository.pendingDismissals.value)
        notifications.assertPendingRowRestored(ALPHA)
        assertNull("undo must not open the notification", panel.nextAppIntent())

        // LEFT on a pending row is inert; the coordinator is idempotent, so the
        // observable is that the pending set does not change on a second LEFT.
        notifications.dismissFocused()
        assertEquals(setOf("a"), repository.pendingDismissals.value)
        notifications.dismissFocused()
        assertEquals(setOf("a"), repository.pendingDismissals.value)
    }

    @Test
    fun aDigitSelectsAndOpensTheNthNotification() {
        setup.leaveSetup()
        notifications.grantListenerAccess()
        seed(
            item("a", ALPHA, contentIntent = intentFor(ALPHA)),
            item("b", BETA, contentIntent = intentFor(BETA)),
        )
        notifications.awaitNotificationFocus("a")

        notifications.selectDigit(2)

        notifications.assertNotificationSelected("b")
        assertEquals(uriFor(BETA), panel.nextAppIntent()?.data)
        assertNull(panel.nextAppIntent())
    }

    @Test
    fun aHeldDigitOpensTheNotificationOnce() {
        setup.leaveSetup()
        notifications.grantListenerAccess()
        seed(
            item("a", ALPHA, contentIntent = intentFor(ALPHA)),
            item("b", BETA, contentIntent = intentFor(BETA)),
        )
        notifications.awaitNotificationFocus("a")

        notifications.holdDigit(2, repeats = 3)

        assertEquals(uriFor(BETA), panel.nextAppIntent()?.data)
        assertNull("a held digit must not re-open the row", panel.nextAppIntent())
    }

    @Test
    fun aShrinkingListClampsTheSelectionToTheLastRow() {
        setup.leaveSetup()
        notifications.grantListenerAccess()
        seed(
            item("a", ALPHA, contentIntent = intentFor(ALPHA)),
            item("b", BETA, contentIntent = intentFor(BETA)),
        )
        notifications.awaitNotificationFocus("a")
        notifications.selectNext()
        notifications.assertNotificationSelected("b")

        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))

        notifications.assertNotificationSelected("a")
        notifications.confirmFocused()
        assertEquals(
            "the clamped selection must still open row one",
            uriFor(ALPHA),
            panel.nextAppIntent()?.data,
        )
    }

    @Test
    fun anInsertionAtTheTopKeepsTheFocusedNotification() {
        setup.leaveSetup()
        notifications.grantListenerAccess()
        seed(item("a", ALPHA), item("b", BETA))
        notifications.awaitNotificationFocus("a")
        notifications.selectNext()
        notifications.assertNotificationSelected("b")

        // A live arrival lands at the top and pushes both rows down. The ring
        // must stay on the notification it was on, not slide with the index.
        seed(item("c", GAMMA), item("a", ALPHA), item("b", BETA))

        notifications.assertNotificationDisplayed("c")
        notifications.assertNotificationSelected("b")
        notifications.dismissFocused()
        assertEquals(
            "LEFT must dismiss the focused row, not the new one",
            setOf("b"),
            repository.pendingDismissals.value,
        )
    }

    @Test
    fun tappingARowOpensIt() {
        setup.leaveSetup()
        notifications.grantListenerAccess()
        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))
        notifications.awaitNotificationFocus("a")

        notifications.tapNotification("a")

        assertEquals(uriFor(ALPHA), panel.nextAppIntent()?.data)
    }

    @Test
    fun longPressingARowDismissesIt() {
        setup.leaveSetup()
        notifications.grantListenerAccess()
        seed(item("a", ALPHA))
        notifications.awaitNotificationFocus("a")

        notifications.longPressNotification("a")

        assertEquals(setOf("a"), repository.pendingDismissals.value)
    }

    @Test
    fun swipingARowLeftDismissesIt() {
        setup.leaveSetup()
        notifications.grantListenerAccess()
        seed(item("a", ALPHA))
        notifications.awaitNotificationFocus("a")

        notifications.swipeNotificationLeft("a")

        assertEquals(setOf("a"), repository.pendingDismissals.value)
    }

    @Test
    fun tappingAPendingRowUndoesIt() {
        setup.leaveSetup()
        notifications.grantListenerAccess()
        seed(item("a", ALPHA, contentIntent = intentFor(ALPHA)))
        notifications.awaitNotificationFocus("a")
        notifications.dismissFocused()
        assertEquals(setOf("a"), repository.pendingDismissals.value)

        notifications.tapNotification("a")

        assertEquals(emptySet<String>(), repository.pendingDismissals.value)
        assertNull(panel.nextAppIntent())
    }

    private companion object {
        const val APP_NAME = "ProbeApp"
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val GAMMA = "Gamma"
    }
}
