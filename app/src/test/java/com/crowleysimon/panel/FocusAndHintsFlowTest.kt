package com.crowleysimon.panel

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.robots.FocusAndHintsRobot
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Clock
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Focus memory on the pushed screens (F5), the panel-root/Setup/Settings hint
 * taps (F7/F8/F9) and the hint bar's bottom-pinned height contract (F10), all
 * through the real activity.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class FocusAndHintsFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val panelActivity = PanelActivityRobot()

    private val hints = FocusAndHintsRobot(panelActivity)

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var clock: Clock

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int): String = context().getString(id)

    private fun grantListenerAccess() {
        android.provider.Settings.Secure.putString(
            context().contentResolver,
            "enabled_notification_listeners",
            "${context().packageName}/$INTERCEPTOR_CLASS",
        )
        panelActivity.moveActivityTo(Lifecycle.State.CREATED)
        panelActivity.moveActivityTo(Lifecycle.State.RESUMED)
        panelActivity.waitForIdle()
    }

    private fun seed(vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        panelActivity.waitForIdle()
    }

    private fun item(key: String, title: String) = NotificationItem(
        key = key,
        appName = "ProbeApp",
        icon = null,
        title = title,
        body = "body of $title",
        postTime = clock.millis(),
    )

    @Test
    fun theSettingsScreenRestoresItsSelectedRowOnRevisit() {
        hints.openSettings()
        hints.moveDown()
        hints.assertTagSelected("row_${RowIds.HINT_STYLE}")

        hints.closeSettingsToRoot(string(R.string.title_notifications)) // close

        hints.openSettings()                                            // revisit

        hints.assertTagSelected("row_${RowIds.HINT_STYLE}")
    }

    @Test
    fun theSetupScreenRestoresItsSelectedRowOnRevisit() {
        hints.awaitSetup()
        hints.moveDown(3)
        hints.assertTagSelected("setup_row_3")

        // Leave Setup, come back through Settings' own "Open panel setup" row.
        hints.openSettings()
        hints.closeSettings()
        hints.openSettings()
        hints.moveDown(6)
        hints.assertTagSelected("row_${RowIds.PANEL_SETUP}")
        hints.pressOk()
        hints.awaitSetup()

        hints.assertTagSelected("setup_row_3")
    }

    @Test
    fun thePanelRootHashHintOpensSettings() {
        hints.leaveSetup(string(R.string.title_notifications))

        hints.clickText("#")

        hints.awaitDisplayed("1 Theme")
    }

    @Test
    fun thePanelRootCallHintFlipsLikeTheHardwareKey() {
        hints.leaveSetup(string(R.string.title_notifications))

        hints.clickText(string(R.string.key_call))

        hints.awaitDisplayed(string(R.string.title_quick_settings))
    }

    @Test
    fun thePanelRootDismissAndUndoHintsActOnTheFocusedRow() {
        hints.leaveSetup(string(R.string.title_notifications))
        grantListenerAccess()
        seed(item("a", ALPHA))
        hints.awaitNotificationFocus("a")

        hints.clickText("←")
        assertEquals(setOf("a"), repository.pendingDismissals.value)

        hints.clickText("→")
        assertEquals(emptySet<String>(), repository.pendingDismissals.value)
    }

    @Test
    fun notificationsHintsOnlyOfferUndoWhileADismissalIsPending() {
        hints.leaveSetup(string(R.string.title_notifications))
        grantListenerAccess()
        seed(item("a", ALPHA))
        hints.awaitNotificationFocus("a")

        val undoBanner = string(R.string.notifications_undo_hint)
        assertTrue("the banner must name the right arrow: $undoBanner", undoBanner.contains("→"))
        assertFalse("the banner must not promise tap: $undoBanner", undoBanner.contains("tap", ignoreCase = true))
        assertFalse("the banner must not promise OK: $undoBanner", undoBanner.contains("OK"))

        hints.assertTextDisplayed(string(R.string.hint_dismiss))
        hints.assertTextCount(string(R.string.hint_undo), 0)

        hints.dismissFocusedNotification()
        assertEquals(setOf("a"), repository.pendingDismissals.value)

        hints.assertTextCount(undoBanner, 1)
        hints.assertTextDisplayed(string(R.string.hint_undo))
        hints.assertTextCount(string(R.string.hint_dismiss), 0)
    }

    @Test
    fun undoHintDisappearsWhenFocusLeavesThePendingNotification() {
        hints.leaveSetup(string(R.string.title_notifications))
        grantListenerAccess()
        seed(item("a", ALPHA), item("b", "Beta"))
        hints.awaitNotificationFocus("a")
        hints.dismissFocusedNotification()
        assertEquals(setOf("a"), repository.pendingDismissals.value)
        hints.assertTextDisplayed(string(R.string.hint_undo))

        hints.moveDown()

        hints.assertTagSelected("notif_b")
        hints.assertTextCount(string(R.string.hint_undo), 0)
        hints.undoFocusedNotification()
        assertEquals(
            "Right on a non-pending row must not undo another row's dismissal",
            setOf("a"),
            repository.pendingDismissals.value,
        )
    }

    @Test
    fun theSetupCallHintFlipsLikeTheHardwareKey() {
        hints.assertSetupTitleDisplayed(string(R.string.title_setup))

        hints.clickText(string(R.string.key_call))

        hints.awaitDisplayed(string(R.string.title_quick_settings))
    }

    @Test
    fun theSettingsHintsActLikeTheirKeys() {
        hints.openSettings()

        hints.clickText(string(R.string.key_call))

        // Call pops the push and flips the root page.
        hints.awaitDisplayed(string(R.string.title_quick_settings))

        hints.openSettings()

        hints.clickText("#")
        hints.awaitGone(THEME_ROW)

        // `#` closes Settings and leaves the root on the page it was on: Quick settings.
        hints.awaitDisplayed(string(R.string.title_quick_settings))
        hints.assertTextAbsent("1 Theme")
    }

    @Test
    fun theHintBarIsPinnedToTheBottomOnTheRootPage() {
        // The root page is the panel the app lives on; the pushed screens' transition
        // geometry is recorded on the device checklist instead (see the inventory).
        hints.leaveSetup(string(R.string.title_notifications))
        hints.assertHintBarPinned(string(R.string.common_settings))
    }

    private companion object {
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
        const val ALPHA = "Alpha"
        const val THEME_ROW = "1 Theme"
    }
}
