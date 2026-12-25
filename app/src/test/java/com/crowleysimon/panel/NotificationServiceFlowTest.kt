package com.crowleysimon.panel

import android.app.Notification
import com.crowleysimon.panel.di.TestNotifOps
import com.crowleysimon.panel.notifications.ListenerNotifOps
import com.crowleysimon.panel.notifications.NotifOps
import com.crowleysimon.panel.notifications.NotificationListener
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.testing.robots.notifications.NotificationServiceRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNotificationListenerService

/**
 * Layer 5: the `NotificationListener` service, on the real graph, with the panel
 * reading what it publishes.
 *
 * `PanelKeyFlowTest` drives the panel with rows the test put into the
 * repository itself, so the whole question the service answers — *which*
 * notifications exist, and what a dismissal actually asks the system to do — was
 * untested. Here the notifications are real `StatusBarNotification`s on a real
 * bound service, the rows on screen are the ones the service converted, and the
 * undo window runs on the real `HandlerScheduler` over the real main looper.
 *
 * The graph binds the **real** [ListenerNotifOps] (`useListener = true`), so a
 * dismissal runs the production `cancel`/`snooze`/`refresh` bodies against the
 * bound service rather than a fake — that is the join this class exists to
 * prove. What Robolectric cannot tell us is whether the system *honoured* a
 * dismissal: its shadow accepts `cancelNotification` and only drops the key from
 * its own model. So "the dismissal reached the listener's seam" is what is
 * asserted here, and "a dismissed notification really leaves the shade" is on
 * the device checklist.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class NotificationServiceFlowTest {

    // Dagger resolves the NotifOps binding when the robot launches the activity,
    // which is before @Before, so the real ops must be selected here.
    init {
        TestNotifOps.useListener = true
    }

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val notifications = NotificationServiceRobot()

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var notifOps: NotifOps

    @Before
    fun setUp() {
        hiltRule.inject()
        notifications.attach(repository)
    }

    @After
    fun tearDown() {
        notifications.closeListener()
        TestNotifOps.useListener = false
    }

    @Test
    fun `connecting the listener publishes what is already on screen`() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        // The notification is up before the panel is allowed to see it.
        notifications.addActive(ALPHA)
        assertTrue("nothing may be shown before the service publishes", repository.items.value.isEmpty())

        notifications.connectListener()

        notifications.awaitPublication { repository.items.value.isNotEmpty() }
        notifications.assertFirstTextDisplayed(ALPHA, substring = true)
    }

    @Test
    fun `a post republishes the whole list, not just the new notification`() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.connectListener()

        notifications.post(ALPHA)
        notifications.post(BETA)

        notifications.awaitPublication { repository.items.value.size == 2 }
        notifications.assertFirstTextDisplayed(ALPHA, substring = true)
        notifications.assertFirstTextDisplayed(BETA, substring = true)
    }

    @Test
    fun `a group summary is dropped and its children are not`() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.connectListener()

        notifications.post(ALPHA)
        notifications.post(BETA)
        notifications.post(SUMMARY, flags = Notification.FLAG_GROUP_SUMMARY)

        notifications.awaitPublication { repository.items.value.size == 2 }
        // The summary would be a second, duplicate row for the same notification.
        notifications.assertTextCount(SUMMARY, 0)
        notifications.assertFirstTextDisplayed(ALPHA, substring = true)
    }

    @Test
    fun `a notification row resolves its posting app's registered label and icon`() {
        val calendar = "com.google.android.calendar"
        notifications.installApp(calendar, label = "Calendar")
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.connectListener()

        notifications.post(
            ALPHA,
            pkg = calendar,
            smallIcon = notifications.createSmallIcon(),
        )

        notifications.awaitPublication { repository.items.value.isNotEmpty() }
        val item = repository.items.value.single()
        assertEquals(
            "the source-app line must name the posting app, not its package id",
            "Calendar",
            item.appName,
        )
        assertNotNull(
            "the prepared row must carry the bounded posting app icon",
            item.bitmap,
        )
        notifications.assertFirstTextDisplayed("Calendar")
    }

    @Test
    fun `a notification removed by the system is republished without it`() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.connectListener()
        val alpha = notifications.post(ALPHA)
        notifications.post(BETA)
        notifications.awaitPublication { repository.items.value.size == 2 }

        // What the system does before it tells the service: the notification is
        // gone from the active list, then onNotificationRemoved arrives.
        notifications.systemCancelAndRemove(alpha)
        notifications.awaitPublication { repository.items.value.size == 1 }

        assertEquals(1, repository.items.value.size)
        assertFalse(repository.items.value.any { it.key == alpha.key })
        notifications.assertTextCount(ALPHA, 0)
        notifications.assertFirstTextDisplayed(BETA, substring = true)
    }

    @Test
    fun `resuming with the listener grant rebinds the production component`() {
        val before = ShadowNotificationListenerService.getRebindRequestCount()
        notifications.leaveSetup()

        notifications.grantListenerAccess()

        assertEquals(
            "the grant must issue a rebind for the component the manifest binds",
            before + 1,
            ShadowNotificationListenerService.getRebindRequestCount(),
        )

        // Without the grant, resuming must not ask for a rebind.
        notifications.revokeListenerAccessAndResume()
        assertEquals(before + 1, ShadowNotificationListenerService.getRebindRequestCount())
    }

    @Test
    fun `the production ops reaches the bound listener for cancel, snooze and refresh`() {
        val service = notifications.listener()

        // Before a listener is connected the production ops reports failure; the
        // fake would report success here, so this pins the real binding too.
        assertFalse("cancel without a listener must fail", notifOps.cancel("missing"))
        assertFalse("snooze without a listener must fail", notifOps.snooze("missing"))

        notifications.connectListener()
        // Held by the system but never posted, so only a refresh can show it.
        val held = notifications.addActive(ALPHA)

        // refresh: the production ops re-reads the listener's list into the repository.
        notifOps.refresh()
        notifications.awaitPublication { repository.items.value.any { it.key == held.key } }
        assertTrue(
            "refresh must re-read the listener's list",
            repository.items.value.any { it.key == held.key },
        )

        // cancel: the production ops reaches NotificationListener.cancelNotification,
        // which Robolectric's shadow applies to its own model.
        assertTrue("cancel must reach the listener", notifOps.cancel(held.key))
        assertTrue(
            "the listener's cancel must drop the key from the system's model",
            service.activeNotifications.none { it.key == held.key },
        )

        // snooze: the production body runs against the bound listener. Robolectric
        // has no shadow for snoozeNotification, so the system effect is unobservable
        // here; that half is on the device checklist.
        assertTrue("snooze must reach the listener", notifOps.snooze("missing"))
    }

    @Test
    fun `a dismissed row is cancelled by the platform and then re-read`() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.connectListener()
        notifications.post(ALPHA)
        val key = repository.items.value.single().key
        notifications.awaitNotificationFocus(key)

        // A notification the system holds but has not told the listener about:
        // only the post-dismiss truth check can bring it on screen, so its
        // appearance is the observable that the refresh ran.
        notifications.addActive(BETA)

        notifications.dismissFocusedNotification()
        notifications.assertUndoHintCount(1)

        notifications.expireUndoWindow()

        // Cancelled only once the window closed without an undo, and the truth
        // check afterwards re-reads the system (spec §5.2). Robolectric's shadow
        // removes the cancelled key from its model, so the cancel reached the
        // bound service; whether the real system honoured it is not observable.
        assertTrue(
            "the dismissal must reach the listener's cancel",
            !notifications.isActive(key),
        )
        notifications.assertFirstTextDisplayed(BETA, substring = true)
        notifications.assertTextCount(ALPHA, 0)
    }

    @Test
    fun `an ongoing notification is snoozed before it is ever cancelled`() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.connectListener()
        notifications.post(ONGOING, flags = Notification.FLAG_ONGOING_EVENT)
        notifications.awaitPublication { repository.items.value.any { it.title == ONGOING } }
        val key = repository.items.value.first { it.title == ONGOING }.key
        notifications.awaitNotificationFocus(key)

        notifications.dismissFocusedNotification()
        // Precondition: the press really started a dismissal. Without this the test
        // passes if LEFT does nothing at all (the shadow's list is unchanged and
        // the row is still displayed either way). The guard is the same shape as
        // the sibling cancel test above.
        notifications.assertUndoHintCount(1)
        notifications.expireUndoWindow()

        // Snooze-first means cancel is never reached, so the system's copy is still
        // there — and the truth check brings the row back, because reality still has
        // it. (Robolectric has no shadow for snoozeNotification, so "snoozed" versus
        // "no-op" is genuinely unobservable here; that half is on the device
        // checklist.)
        assertTrue(
            "an ongoing row must be snoozed, not cancelled",
            notifications.isActive(key),
        )
        notifications.assertFirstTextDisplayed(ONGOING, substring = true)
    }

    @Test
    fun `undoing inside the window means the platform is never asked`() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.connectListener()
        notifications.post(ALPHA)
        val key = repository.items.value.single().key
        notifications.awaitNotificationFocus(key)

        notifications.dismissFocusedNotification()
        notifications.undoFocusedNotification()
        notifications.expireUndoWindow()

        assertTrue(
            "an undone row must never reach the system",
            notifications.isActive(key),
        )
        notifications.assertFirstTextDisplayed(ALPHA, substring = true)
    }

    @Test
    fun disconnectClearsThePublishedRows() {
        notifications.leaveSetup()
        notifications.grantListenerAccess()
        notifications.connectListener()
        notifications.post(ALPHA)
        notifications.post(BETA)
        notifications.awaitPublication { repository.items.value.size == 2 }

        // The listener unbinds (service killed, access toggled off): the system
        // can no longer be read through it, so the live rows are unverifiable.
        notifications.disconnectListener()
        notifications.waitForIdle()

        // The rows were the service's reading of the system; keeping them up
        // would claim an access the panel no longer has.
        assertTrue(
            "a disconnect must clear the rows it can no longer read back",
            repository.items.value.isEmpty(),
        )
        notifications.assertUnavailableWithout(ALPHA, BETA)
    }

    @Test
    fun `the listener is the one ops reaches, and only while it is connected`() {
        assertNull("no listener before one is bound", NotificationListener.instance)

        val service = notifications.listener()
        notifications.connectListener()
        assertEquals("the connect must publish the instance", service, NotificationListener.instance)

        // The claim in the name: the ops the graph binds must be the production
        // type, or the instance above is only what the fake pretends to reach.
        assertTrue("the graph must bind the production ops", notifOps is ListenerNotifOps)

        notifications.disconnectListener()
        assertNull("a disconnect must drop the instance", NotificationListener.instance)
    }

    private companion object {
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val SUMMARY = "2 new messages"
        const val ONGOING = "Ongoing"
    }
}
