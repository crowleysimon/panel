package com.crowleysimon.panel

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Looper
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.core.content.pm.ApplicationInfoBuilder
import androidx.test.core.content.pm.PackageInfoBuilder
import com.crowleysimon.panel.di.TestNotifOps
import com.crowleysimon.panel.notifications.ListenerNotifOps
import com.crowleysimon.panel.notifications.NotifOps
import com.crowleysimon.panel.notifications.NotificationListener
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.android.controller.ServiceController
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

    // Dagger resolves the NotifOps binding when the compose rule launches the
    // activity, which is before `@Before`, so the real ops must be selected here.
    init {
        TestNotifOps.useListener = true
    }

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var notifOps: NotifOps

    private var controller: ServiceController<*>? = null

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        (controller?.get() as? NotificationListener)?.onListenerDisconnected()
        controller?.destroy()
        controller = null
        TestNotifOps.useListener = false
    }

    /** Resource preparation is intentionally off callback; pump the Robolectric looper too. */
    private fun awaitPublication(predicate: () -> Boolean) {
        val deadline = System.nanoTime() + PUBLICATION_TIMEOUT_NANOS
        do {
            composeRule.runOnUiThread {
                shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(10))
            }
            composeRule.waitForIdle()
            if (predicate()) return
            Thread.sleep(5)
        } while (System.nanoTime() < deadline)
        assertTrue(
            "snapshot must match active notifications; " +
                "active=${listener().activeNotifications.map { it.key }} " +
                "published=${repository.items.value.map { it.key }}",
            predicate(),
        )
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    /**
     * Registers [pkg] with a label, the way an installed app appears to the
     * package manager. Without this the manager has no entry for [pkg] and the
     * row can only fall back to the raw package string.
     */
    private fun installApp(pkg: String, label: String) {
        val app = ApplicationInfoBuilder.newBuilder().setPackageName(pkg).build()
        app.nonLocalizedLabel = label
        val info = PackageInfoBuilder.newBuilder()
            .setPackageName(pkg)
            .setApplicationInfo(app)
            .build()
        shadowOf(context().packageManager).installPackage(info)
    }

    private fun listener(): NotificationListener =
        controller?.get() as? NotificationListener
            ?: Robolectric.buildService(NotificationListener::class.java)
                .create()
                .also { controller = it }
                .get() as NotificationListener

    /** A real notification on the system, without telling the listener yet. */
    private fun addActive(
        title: String,
        body: String = "body of $title",
        flags: Int = 0,
        pkg: String = CHAT,
        smallIcon: Icon? = null,
    ): StatusBarNotification {
        val notification = if (smallIcon == null) {
            Notification()
        } else {
            Notification.Builder(context(), "notification-service-flow-test")
                .setSmallIcon(smallIcon)
                .build()
        }.apply {
            extras.putCharSequence(Notification.EXTRA_TITLE, title)
            extras.putCharSequence(Notification.EXTRA_TEXT, body)
            this.flags = flags
            contentIntent = PendingIntent.getActivity(
                context(),
                title.hashCode(),
                android.content.Intent("com.crowleysimon.panel.PROBE"),
                PendingIntent.FLAG_IMMUTABLE,
            )
        }
        shadowOf(listener()).addActiveNotification(pkg, notification.hashCode(), notification)
        return listener().activeNotifications.last()
    }

    /** The real system callback: a notification is now on screen. */
    private fun post(
        title: String,
        body: String = "body of $title",
        flags: Int = 0,
        pkg: String = CHAT,
        smallIcon: Icon? = null,
    ): StatusBarNotification = addActive(title, body, flags, pkg, smallIcon)
        .also {
            listener().onNotificationPosted(it)
            awaitPublication {
                val visible = listener().activeNotifications.count { notification ->
                    notification.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
                }
                repository.items.value.size == visible
            }
        }

    /** Waits out the undo window on the real main looper. */
    private fun expireUndoWindow() {
        composeRule.runOnUiThread {
            shadowOf(Looper.getMainLooper()).idleFor(
                java.time.Duration.ofMillis(UNDO_WINDOW_PLUS),
            )
        }
        composeRule.waitForIdle()
    }

    private fun leaveSetup() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
    }

    /**
     * The panel's gate is notification *listener* access, a `Settings.Secure`
     * value rather than a runtime permission, and it is re-read on resume - so
     * the grant has to be followed by a pause/resume, which is also the
     * production refresh trigger.
     */
    private fun grantListenerAccess() {
        Settings.Secure.putString(
            context().contentResolver,
            "enabled_notification_listeners",
            "${context().packageName}/$INTERCEPTOR_CLASS",
        )
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    private fun string(id: Int, vararg args: Any): String =
        if (args.isEmpty()) context().getString(id) else context().getString(id, *args)

    @Test
    fun `connecting the listener publishes what is already on screen`() {
        leaveSetup()
        grantListenerAccess()
        // The notification is up before the panel is allowed to see it.
        addActive(ALPHA)
        assertTrue("nothing may be shown before the service publishes", repository.items.value.isEmpty())

        listener().onListenerConnected()

        awaitPublication { repository.items.value.isNotEmpty() }
        composeRule.onAllNodesWithText(ALPHA, substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun `a post republishes the whole list, not just the new notification`() {
        leaveSetup()
        grantListenerAccess()
        listener().onListenerConnected()

        post(ALPHA)
        post(BETA)

        awaitPublication { repository.items.value.size == 2 }
        composeRule.onAllNodesWithText(ALPHA, substring = true).onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText(BETA, substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun `a group summary is dropped and its children are not`() {
        leaveSetup()
        grantListenerAccess()
        listener().onListenerConnected()

        post(ALPHA)
        post(BETA)
        post(SUMMARY, flags = Notification.FLAG_GROUP_SUMMARY)

        awaitPublication { repository.items.value.size == 2 }
        // The summary would be a second, duplicate row for the same notification.
        composeRule.onAllNodesWithText(SUMMARY).assertCountEquals(0)
        composeRule.onAllNodesWithText(ALPHA, substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun `a notification row resolves its posting app's registered label and icon`() {
        val calendar = "com.google.android.calendar"
        installApp(calendar, label = "Calendar")
        leaveSetup()
        grantListenerAccess()
        listener().onListenerConnected()

        post(
            ALPHA,
            pkg = calendar,
            smallIcon = Icon.createWithResource(context(), android.R.drawable.ic_dialog_info),
        )

        awaitPublication { repository.items.value.isNotEmpty() }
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
        composeRule.onAllNodesWithText("Calendar").onFirst().assertIsDisplayed()
    }

    @Test
    fun `a notification removed by the system is republished without it`() {
        leaveSetup()
        grantListenerAccess()
        listener().onListenerConnected()
        val alpha = post(ALPHA)
        post(BETA)
        awaitPublication { repository.items.value.size == 2 }

        // What the system does before it tells the service: the notification is
        // gone from the active list, then onNotificationRemoved arrives.
        listener().cancelNotification(alpha.key)
        listener().onNotificationRemoved(alpha)
        awaitPublication { repository.items.value.size == 1 }

        assertEquals(1, repository.items.value.size)
        assertFalse(repository.items.value.any { it.key == alpha.key })
        composeRule.onAllNodesWithText(ALPHA).assertCountEquals(0)
        composeRule.onAllNodesWithText(BETA, substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun `resuming with the listener grant rebinds the production component`() {
        val before = ShadowNotificationListenerService.getRebindRequestCount()
        leaveSetup()

        grantListenerAccess()

        assertEquals(
            "the grant must issue a rebind for the component the manifest binds",
            before + 1,
            ShadowNotificationListenerService.getRebindRequestCount(),
        )

        // Without the grant, resuming must not ask for a rebind.
        Settings.Secure.putString(
            context().contentResolver,
            "enabled_notification_listeners",
            null,
        )
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertEquals(before + 1, ShadowNotificationListenerService.getRebindRequestCount())
    }

    @Test
    fun `the production ops reaches the bound listener for cancel, snooze and refresh`() {
        val service = listener()

        // Before a listener is connected the production ops reports failure; the
        // fake would report success here, so this pins the real binding too.
        assertFalse("cancel without a listener must fail", notifOps.cancel("missing"))
        assertFalse("snooze without a listener must fail", notifOps.snooze("missing"))

        service.onListenerConnected()
        // Held by the system but never posted, so only a refresh can show it.
        val held = addActive(ALPHA)

        // refresh: the production ops re-reads the listener's list into the repository.
        notifOps.refresh()
        awaitPublication { repository.items.value.any { it.key == held.key } }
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
        leaveSetup()
        grantListenerAccess()
        listener().onListenerConnected()
        post(ALPHA)
        val key = repository.items.value.single().key
        composeRule.awaitListFocus("notif_$key")

        // A notification the system holds but has not told the listener about:
        // only the post-dismiss truth check can bring it on screen, so its
        // appearance is the observable that the refresh ran.
        addActive(BETA)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        composeRule.onAllNodesWithText(string(R.string.notifications_undo_hint)).assertCountEquals(1)

        expireUndoWindow()

        // Cancelled only once the window closed without an undo, and the truth
        // check afterwards re-reads the system (spec §5.2). Robolectric's shadow
        // removes the cancelled key from its model, so the cancel reached the
        // bound service; whether the real system honoured it is not observable.
        assertTrue(
            "the dismissal must reach the listener's cancel",
            listener().activeNotifications.none { it.key == key },
        )
        composeRule.onAllNodesWithText(BETA, substring = true).onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText(ALPHA).assertCountEquals(0)
    }

    @Test
    fun `an ongoing notification is snoozed before it is ever cancelled`() {
        leaveSetup()
        grantListenerAccess()
        listener().onListenerConnected()
        post(ONGOING, flags = Notification.FLAG_ONGOING_EVENT)
        awaitPublication { repository.items.value.any { it.title == ONGOING } }
        val key = repository.items.value.first { it.title == ONGOING }.key
        composeRule.awaitListFocus("notif_$key")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        // Precondition: the press really started a dismissal. Without this the test
        // passes if LEFT does nothing at all (the shadow's list is unchanged and
        // the row is still displayed either way). The guard is the same shape as
        // the sibling cancel test above.
        composeRule.onAllNodesWithText(string(R.string.notifications_undo_hint)).assertCountEquals(1)
        expireUndoWindow()

        // Snooze-first means cancel is never reached, so the system's copy is still
        // there — and the truth check brings the row back, because reality still has
        // it. (Robolectric has no shadow for snoozeNotification, so "snoozed" versus
        // "no-op" is genuinely unobservable here; that half is on the device
        // checklist.)
        assertTrue(
            "an ongoing row must be snoozed, not cancelled",
            listener().activeNotifications.any { it.key == key },
        )
        composeRule.onAllNodesWithText(ONGOING, substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun `undoing inside the window means the platform is never asked`() {
        leaveSetup()
        grantListenerAccess()
        listener().onListenerConnected()
        post(ALPHA)
        val key = repository.items.value.single().key
        composeRule.awaitListFocus("notif_$key")

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        expireUndoWindow()

        assertTrue(
            "an undone row must never reach the system",
            listener().activeNotifications.any { it.key == key },
        )
        composeRule.onAllNodesWithText(ALPHA, substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun disconnectClearsThePublishedRows() {
        leaveSetup()
        grantListenerAccess()
        listener().onListenerConnected()
        post(ALPHA)
        post(BETA)
        awaitPublication { repository.items.value.size == 2 }

        // The listener unbinds (service killed, access toggled off): the system
        // can no longer be read through it, so the live rows are unverifiable.
        listener().onListenerDisconnected()
        composeRule.waitForIdle()

        // The rows were the service's reading of the system; keeping them up
        // would claim an access the panel no longer has.
        assertTrue(
            "a disconnect must clear the rows it can no longer read back",
            repository.items.value.isEmpty(),
        )
        composeRule.onAllNodesWithText(ALPHA, substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText(BETA, substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText(string(R.string.notifications_unavailable)).assertCountEquals(1)
    }

    @Test
    fun `the listener is the one ops reaches, and only while it is connected`() {
        assertNull("no listener before one is bound", NotificationListener.instance)

        val service = listener()
        service.onListenerConnected()
        assertEquals("the connect must publish the instance", service, NotificationListener.instance)

        // The claim in the name: the ops the graph binds must be the production
        // type, or the instance above is only what the fake pretends to reach.
        assertTrue("the graph must bind the production ops", notifOps is ListenerNotifOps)

        service.onListenerDisconnected()
        assertNull("a disconnect must drop the instance", NotificationListener.instance)
    }

    private companion object {
        const val PUBLICATION_TIMEOUT_NANOS = 30_000_000_000L
        const val CHAT = "com.example.chat"
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"

        /** `MAX_PENDING_DISMISS_MS` plus a margin, in ms. */
        const val UNDO_WINDOW_PLUS = 5_500L

        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val SUMMARY = "2 new messages"
        const val ONGOING = "Ongoing"
    }
}
