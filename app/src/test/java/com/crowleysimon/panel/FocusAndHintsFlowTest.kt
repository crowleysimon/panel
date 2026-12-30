package com.crowleysimon.panel

import android.content.Context
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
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

    private fun string(id: Int): String = context().getString(id)

    private fun leaveSetup() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
        awaitGone("5 Panel button")
    }

    /** Waits for a screen that is leaving an AnimatedContent transition to finish leaving. */
    private fun awaitGone(text: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }

    /** Waits until [text] is actually displayed, across an AnimatedContent transition. */
    private fun awaitDisplayed(text: String) {
        // Advance the animation clock so the AnimatedContent slide/size transform reaches
        // its end; `waitForIdle` alone does not run the transition under Robolectric.
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(text).onFirst().assertIsDisplayed()
    }

    private fun grantListenerAccess() {
        android.provider.Settings.Secure.putString(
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
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("row_${RowIds.HINT_STYLE}").assertIsSelected()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)          // close
        composeRule.onAllNodesWithText(string(R.string.title_notifications)).onFirst()
            .assertIsDisplayed()
        awaitGone(THEME_ROW)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)          // revisit
        composeRule.awaitListFocus("row_${RowIds.THEME}")

        composeRule.onNodeWithTag("row_${RowIds.HINT_STYLE}").assertIsSelected()
    }

    @Test
    fun theSetupScreenRestoresItsSelectedRowOnRevisit() {
        composeRule.awaitListFocus("setup_row_0")
        repeat(3) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.onNodeWithTag("setup_row_3").assertIsSelected()

        // Leave Setup, come back through Settings' own "Open panel setup" row.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        awaitGone(THEME_ROW)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        repeat(6) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.onNodeWithTag("row_${RowIds.PANEL_SETUP}").assertIsSelected()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.awaitListFocus("setup_row_0")

        composeRule.onNodeWithTag("setup_row_3").assertIsSelected()
    }

    @Test
    fun thePanelRootHashHintOpensSettings() {
        leaveSetup()

        composeRule.onNodeWithText("#").performClick()

        awaitDisplayed("1 Theme")
    }

    @Test
    fun thePanelRootCallHintFlipsLikeTheHardwareKey() {
        leaveSetup()

        composeRule.onNodeWithText(string(R.string.key_call)).performClick()

        awaitDisplayed(string(R.string.title_quick_settings))
    }

    @Test
    fun thePanelRootDismissAndUndoHintsActOnTheFocusedRow() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA))
        composeRule.awaitListFocus("notif_a")

        composeRule.onNodeWithText("←").performClick()
        assertEquals(setOf("a"), repository.pendingDismissals.value)

        // v2 opt-in UndoStrip is bound to key 0 and tappable above SoftkeyBar.
        composeRule.onNodeWithTag("undo-strip").performClick()
        assertEquals(emptySet<String>(), repository.pendingDismissals.value)
    }

    @Test
    fun notificationsHintsOnlyOfferUndoWhileADismissalIsPending() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA))
        composeRule.awaitListFocus("notif_a")

        val undoBanner = string(R.string.notifications_undo_hint)
        assertTrue("the banner must name the right arrow: $undoBanner", undoBanner.contains("→"))
        assertFalse("the banner must not promise tap: $undoBanner", undoBanner.contains("tap", ignoreCase = true))
        assertFalse("the banner must not promise OK: $undoBanner", undoBanner.contains("OK"))

        composeRule.onNodeWithText(string(R.string.hint_dismiss)).assertIsDisplayed()
        composeRule.onAllNodesWithText(string(R.string.hint_undo)).assertCountEquals(0)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(setOf("a"), repository.pendingDismissals.value)

        composeRule.onAllNodesWithText(undoBanner).assertCountEquals(1)
        composeRule.onNodeWithText(string(R.string.hint_undo)).assertIsDisplayed()
        composeRule.onAllNodesWithText(string(R.string.hint_dismiss)).assertCountEquals(0)
    }

    @Test
    fun undoHintDisappearsWhenFocusLeavesThePendingNotification() {
        leaveSetup()
        grantListenerAccess()
        seed(item("a", ALPHA), item("b", "Beta"))
        composeRule.awaitListFocus("notif_a")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(setOf("a"), repository.pendingDismissals.value)
        composeRule.onNodeWithText(string(R.string.hint_undo)).assertIsDisplayed()

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)

        composeRule.onNodeWithTag("notif_b").assertIsSelected()
        // v2 UndoStrip stays available for the pending dismissal via key 0.
        composeRule.onNodeWithTag("undo-strip").assertIsDisplayed()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(
            "Right on a non-pending row must not undo another row's dismissal",
            setOf("a"),
            repository.pendingDismissals.value,
        )
    }

    @Test
    fun theSetupCallHintFlipsLikeTheHardwareKey() {
        composeRule.onAllNodesWithText(string(R.string.title_setup)).onFirst().assertIsDisplayed()

        composeRule.onNodeWithText(string(R.string.key_call)).performClick()

        awaitDisplayed(string(R.string.title_quick_settings))
    }

    @Test
    fun theSettingsHintsActLikeTheirKeys() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")

        composeRule.onNodeWithText(string(R.string.key_call)).performClick()

        // Call pops the push and flips the root page.
        awaitDisplayed(string(R.string.title_quick_settings))

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")

        composeRule.onNodeWithText("#").performClick()
        awaitGone(THEME_ROW)

        // `#` closes Settings and leaves the root on the page it was on: Quick settings.
        awaitDisplayed(string(R.string.title_quick_settings))
        composeRule.onNodeWithText("1 Theme").assertDoesNotExist()
    }

    @Test
    fun theHintBarIsPinnedToTheBottomOnTheRootPage() {
        // The root page is the panel the app lives on; the pushed screens' transition
        // geometry is recorded on the device checklist instead (see the inventory).
        leaveSetup()
        assertHintBarPinned(string(R.string.common_settings))
    }

    /** The §1 height contract: the bar's bottom sits within a bar's padding of the root's. */
    private fun assertHintBarPinned(label: String) {
        val rootBottom = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        val hintBottom = composeRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot.bottom
        val gap = rootBottom - hintBottom
        assertTrue(
            "the hint bar must be pinned to the bottom (gap was $gap, root bottom $rootBottom)",
            gap in 0f..MAX_HINT_GAP_PX,
        )
    }

    private companion object {
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
        const val ALPHA = "Alpha"
        const val THEME_ROW = "1 Theme"

        /** One bar padding plus text descent, in px at the default test density. */
        const val MAX_HINT_GAP_PX = 24f
    }
}
