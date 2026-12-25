package com.crowleysimon.panel

import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.testing.robots.notifications.NotificationInteractionRobot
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
    val notifications = NotificationInteractionRobot()

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var clock: Clock

    @Before
    fun setUp() {
        hiltRule.inject()
        notifications.attach(repository, clock)
    }

    @Test
    fun anEmptyRepositoryShowsTheEmptyStateOnTheRealScreen() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()

        notifications.assertEmptyState()
    }

    @Test
    fun okOnAPendingRowUndoesInsteadOfOpening() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.seed(
            notifications.item("a", ALPHA, contentIntent = notifications.intentFor(ALPHA)),
        )
        notifications.awaitNotificationFocus("a")
        notifications.dismissFocusedNotification()
        assertEquals(setOf("a"), repository.pendingDismissals.value)

        notifications.confirmFocusedNotification()

        assertEquals(emptySet<String>(), repository.pendingDismissals.value)
        notifications.assertPendingRowRestored(ALPHA)
        assertNull("undo must not open the notification", notifications.nextActivityIntent())

        // LEFT on a pending row is inert; the coordinator is idempotent, so the
        // observable is that the pending set does not change on a second LEFT.
        notifications.dismissFocusedNotification()
        assertEquals(setOf("a"), repository.pendingDismissals.value)
        notifications.dismissFocusedNotification()
        assertEquals(setOf("a"), repository.pendingDismissals.value)
    }

    @Test
    fun aDigitSelectsAndOpensTheNthNotification() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.seed(
            notifications.item("a", ALPHA, contentIntent = notifications.intentFor(ALPHA)),
            notifications.item("b", BETA, contentIntent = notifications.intentFor(BETA)),
        )
        notifications.awaitNotificationFocus("a")

        notifications.selectDigit(2)

        notifications.assertNotificationSelected("b")
        assertEquals(notifications.uriFor(BETA), notifications.nextActivityIntent()?.data)
        assertNull(notifications.nextActivityIntent())
    }

    @Test
    fun aHeldDigitOpensTheNotificationOnce() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.seed(
            notifications.item("a", ALPHA, contentIntent = notifications.intentFor(ALPHA)),
            notifications.item("b", BETA, contentIntent = notifications.intentFor(BETA)),
        )
        notifications.awaitNotificationFocus("a")

        notifications.holdDigit(2, repeats = 3)

        assertEquals(notifications.uriFor(BETA), notifications.nextActivityIntent()?.data)
        assertNull("a held digit must not re-open the row", notifications.nextActivityIntent())
    }

    @Test
    fun aShrinkingListClampsTheSelectionToTheLastRow() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.seed(
            notifications.item("a", ALPHA, contentIntent = notifications.intentFor(ALPHA)),
            notifications.item("b", BETA, contentIntent = notifications.intentFor(BETA)),
        )
        notifications.awaitNotificationFocus("a")
        notifications.selectNextNotification()
        notifications.assertNotificationSelected("b")

        notifications.seed(
            notifications.item("a", ALPHA, contentIntent = notifications.intentFor(ALPHA)),
        )

        notifications.assertNotificationSelected("a")
        notifications.confirmFocusedNotification()
        assertEquals(
            "the clamped selection must still open row one",
            notifications.uriFor(ALPHA),
            notifications.nextActivityIntent()?.data,
        )
    }

    @Test
    fun anInsertionAtTheTopKeepsTheFocusedNotification() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.seed(notifications.item("a", ALPHA), notifications.item("b", BETA))
        notifications.awaitNotificationFocus("a")
        notifications.selectNextNotification()
        notifications.assertNotificationSelected("b")

        // A live arrival lands at the top and pushes both rows down. The ring
        // must stay on the notification it was on, not slide with the index.
        notifications.seed(
            notifications.item("c", GAMMA),
            notifications.item("a", ALPHA),
            notifications.item("b", BETA),
        )

        notifications.assertNotificationDisplayed("c")
        notifications.assertNotificationSelected("b")
        notifications.dismissFocusedNotification()
        assertEquals(
            "LEFT must dismiss the focused row, not the new one",
            setOf("b"),
            repository.pendingDismissals.value,
        )
    }

    @Test
    fun tappingARowOpensIt() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.seed(
            notifications.item("a", ALPHA, contentIntent = notifications.intentFor(ALPHA)),
        )
        notifications.awaitNotificationFocus("a")

        notifications.tapNotification("a")

        assertEquals(notifications.uriFor(ALPHA), notifications.nextActivityIntent()?.data)
    }

    @Test
    fun longPressingARowDismissesIt() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.seed(notifications.item("a", ALPHA))
        notifications.awaitNotificationFocus("a")

        notifications.longPressNotification("a")

        assertEquals(setOf("a"), repository.pendingDismissals.value)
    }

    @Test
    fun swipingARowLeftDismissesIt() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.seed(notifications.item("a", ALPHA))
        notifications.awaitNotificationFocus("a")

        notifications.swipeNotificationLeft("a")

        assertEquals(setOf("a"), repository.pendingDismissals.value)
    }

    @Test
    fun tappingAPendingRowUndoesIt() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.seed(
            notifications.item("a", ALPHA, contentIntent = notifications.intentFor(ALPHA)),
        )
        notifications.awaitNotificationFocus("a")
        notifications.dismissFocusedNotification()
        assertEquals(setOf("a"), repository.pendingDismissals.value)

        notifications.tapNotification("a")

        assertEquals(emptySet<String>(), repository.pendingDismissals.value)
        assertNull(notifications.nextActivityIntent())
    }

    private companion object {
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val GAMMA = "Gamma"
    }
}
