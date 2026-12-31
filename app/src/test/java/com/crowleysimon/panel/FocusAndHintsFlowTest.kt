package com.crowleysimon.panel

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.robots.NotificationsRobot
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.SettingsRobot
import com.crowleysimon.panel.testing.robots.SetupRobot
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

    private val setup = SetupRobot(panelActivity)
    private val notifications = NotificationsRobot(panelActivity)
    private val settings = SettingsRobot(panelActivity)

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

    private fun grantListenerAccess() = notifications.grantListenerAccess()

    private fun seed(vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        panelActivity.waitForIdle()
    }

    private fun awaitDisplayed(text: String) {
        // Advance the animation clock so the AnimatedContent slide/size transform reaches
        // its end; `waitForIdle` alone does not run the transition under Robolectric.
        panelActivity.composeRule.mainClock.advanceTimeBy(2_000)
        panelActivity.waitForIdle()
        panelActivity.composeRule.onAllNodesWithText(text).onFirst().assertIsDisplayed()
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
        settings.openSettings()
        settings.moveDown()
        settings.assertRowSelected(RowIds.HINT_STYLE)

        settings.closeSettings()                                        // close
        notifications.assertNotificationsTitleDisplayed()

        settings.openSettings()                                         // revisit

        settings.assertRowSelected(RowIds.HINT_STYLE)
    }

    @Test
    fun theSetupScreenRestoresItsSelectedRowOnRevisit() {
        setup.awaitSetupFocus()
        repeat(3) { panelActivity.pressKey(android.view.KeyEvent.KEYCODE_DPAD_DOWN) }
        setup.assertRowSelected(3)

        // Leave Setup, come back through Settings' own "Open panel setup" row.
        settings.openSettings()
        settings.closeSettings()
        settings.openSettings()
        settings.moveDown(6)
        settings.assertRowSelected(RowIds.PANEL_SETUP)
        settings.activateRow()
        setup.awaitSetupFocus()

        setup.assertRowSelected(3)
    }

    @Test
    fun thePanelRootHashHintOpensSettings() {
        setup.leaveSetup()

        notifications.clickHashHint()

        awaitDisplayed(THEME_ROW)
    }

    @Test
    fun thePanelRootCallHintFlipsLikeTheHardwareKey() {
        setup.leaveSetup()

        notifications.clickCallHint()

        awaitDisplayed(string(R.string.title_quick_settings))
    }

    @Test
    fun thePanelRootDismissAndUndoHintsActOnTheFocusedRow() {
        setup.leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA))
        notifications.awaitNotificationFocus("a")

        notifications.clickDismissHint()
        assertEquals(setOf("a"), repository.pendingDismissals.value)

        notifications.clickUndoHint()
        assertEquals(emptySet<String>(), repository.pendingDismissals.value)
    }

    @Test
    fun notificationsHintsOnlyOfferUndoWhileADismissalIsPending() {
        setup.leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA))
        notifications.awaitNotificationFocus("a")

        val undoBanner = string(R.string.notifications_undo_hint)
        assertTrue("the banner must name the right arrow: $undoBanner", undoBanner.contains("→"))
        assertFalse("the banner must not promise tap: $undoBanner", undoBanner.contains("tap", ignoreCase = true))
        assertFalse("the banner must not promise OK: $undoBanner", undoBanner.contains("OK"))

        notifications.assertDismissHintDisplayed()
        notifications.assertUndoHintLabelCount(0)

        notifications.dismissFocused()
        assertEquals(setOf("a"), repository.pendingDismissals.value)

        notifications.assertUndoHintCount(1)
        notifications.assertUndoHintLabelDisplayed()
        notifications.assertDismissHintCount(0)
    }

    @Test
    fun undoHintDisappearsWhenFocusLeavesThePendingNotification() {
        setup.leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA), item("b", "Beta"))
        notifications.awaitNotificationFocus("a")
        notifications.dismissFocused()
        assertEquals(setOf("a"), repository.pendingDismissals.value)
        notifications.assertUndoHintLabelDisplayed()

        notifications.selectNext()

        notifications.assertNotificationSelected("b")
        // v2 UndoStrip stays available for the pending dismissal via key 0.
        panelActivity.composeRule.onNodeWithTag("undo-strip").assertIsDisplayed()
        notifications.undoFocused()
        assertEquals(
            "Right on a non-pending row must not undo another row's dismissal",
            setOf("a"),
            repository.pendingDismissals.value,
        )
    }

    @Test
    fun theSetupCallHintFlipsLikeTheHardwareKey() {
        setup.assertSetupTitleDisplayed()

        setup.clickCallHint()

        awaitDisplayed(string(R.string.title_quick_settings))
    }

    @Test
    fun theSettingsHintsActLikeTheirKeys() {
        settings.openSettings()

        settings.clickCallHint()

        // Call pops the push and flips the root page.
        awaitDisplayed(string(R.string.title_quick_settings))

        settings.openSettings()

        settings.clickHashHint()
        settings.awaitSettingsGone()

        // `#` closes Settings and leaves the root on the page it was on: Quick settings.
        awaitDisplayed(string(R.string.title_quick_settings))
        settings.assertThemeRowAbsent()
    }

    @Test
    fun theHintBarIsPinnedToTheBottomOnTheRootPage() {
        // The root page is the panel the app lives on; the pushed screens' transition
        // geometry is recorded on the device checklist instead (see the inventory).
        setup.leaveSetup()
        val label = string(R.string.common_settings)
        val rootBottom = panelActivity.composeRule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        val hintBottom = panelActivity.composeRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot.bottom
        val gap = rootBottom - hintBottom
        assertTrue(
            "the hint bar must be pinned to the bottom (gap was $gap, root bottom $rootBottom)",
            gap in 0f..MAX_HINT_GAP_PX,
        )
    }

    private companion object {
        const val ALPHA = "Alpha"
        const val THEME_ROW = "1 Theme"

        /** One bar padding plus text descent, in px at the default test density. */
        const val MAX_HINT_GAP_PX = 24f
    }
}
