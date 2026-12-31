package com.crowleysimon.panel

import android.view.KeyEvent
import androidx.lifecycle.Lifecycle
import com.crowleysimon.panel.di.TestAppModule
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.settings.DndOps
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.FakeDndOps
import com.crowleysimon.panel.testing.robots.NotificationsRobot
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.QuickSettingsRobot
import com.crowleysimon.panel.testing.robots.SettingsRobot
import com.crowleysimon.panel.testing.robots.SetupRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Clock
import javax.inject.Inject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The panel activity's own lifecycle: a category-less create (A3), an
 * interruption resetting a flipped page (A7), own-jump preservation of the
 * pushed stack and the page (A8), the `onNewIntent` relaunch wiring (A9), and
 * the root's per-page selection memory (F4).
 *
 * It launches with an explicit component and **no CATEGORY_LAUNCHER** — the
 * create path every other flow test skips, since they all get the launcher
 * intent and start on Setup.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class PanelLifecycleFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val panel = PanelActivityRobot.withoutCategory()

    private val setup = SetupRobot(panel)
    private val notifications = NotificationsRobot(panel)
    private val quickSettings = QuickSettingsRobot(panel)
    private val settings = SettingsRobot(panel)

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var dnd: DndOps

    @Inject
    lateinit var clock: Clock

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun seed(vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        panel.waitForIdle()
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
    fun aCategoryLessCreateLandsOnNotificationsInsteadOfSetup() {
        notifications.assertNotificationsTitleDisplayed()
        setup.assertSetupTitleAbsent()
    }

    @Test
    fun anInterruptionWhileQuickSettingsIsFlippedResetsThePage() {
        panel.pressKey(KeyEvent.KEYCODE_CALL)
        quickSettings.assertQuickSettingsTitleDisplayed()

        panel.interruptAndResume()

        notifications.assertNotificationsTitleDisplayed()
        quickSettings.assertQuickSettingsTitleAbsent()
    }

    @Test
    fun anOwnJumpFromSettingsSurvivesAnInterruption() {
        settings.openSettings()
        settings.moveDown(2)
        settings.assertRowSelected(RowIds.JUMP_WIFI)

        settings.activateRow()   // own jump

        panel.interruptAndResume()

        // The pushed Settings screen is still on the stack, not dropped to the root.
        settings.assertThemeRowDisplayed()
    }

    @Test
    fun anOwnJumpFromQuickSettingsPreservesThePage() {
        (dnd as FakeDndOps).access = false
        panel.interruptAndResume()                                        // rebuild rows without the grant

        quickSettings.openQuickSettings()
        quickSettings.walkToRow(RowIds.DND)
        quickSettings.assertRowSelected(RowIds.DND)

        quickSettings.activateSelectedRow()   // own jump to the grant

        panel.interruptAndResume()

        quickSettings.assertQuickSettingsTitleDisplayed()
    }

    @Test
    fun aNewIntentRelaunchFlipsTheVisiblePanelOnceAndDebouncesTheSecondPress() {
        notifications.assertNotificationsTitleDisplayed()

        panel.relaunchWithNewIntent()
        quickSettings.assertQuickSettingsTitleDisplayed()

        // The production 300 ms debounce against the fixed graph clock: the second
        // press at the same instant is swallowed.
        panel.relaunchWithNewIntent()
        quickSettings.assertQuickSettingsTitleDisplayed()
    }

    @Test
    fun aNewIntentRelaunchPopsSettingsSoThePageFlipIsVisible() {
        panel.pressKey(KeyEvent.KEYCODE_POUND)
        settings.assertThemeRowDisplayed()

        panel.relaunchWithNewIntent()

        quickSettings.assertQuickSettingsTitleDisplayed()
        settings.assertThemeRowAbsent()
    }

    @Test
    fun aNewIntentRelaunchWhilePausedFlipsTheVisiblePanel() {
        notifications.assertNotificationsTitleDisplayed()

        // A singleTask relaunch of the resumed activity pauses it, delivers the new
        // intent and resumes it: onPause -> onNewIntent -> onResume (no onStop).
        // The pause must not reset the session, or the intent cannot flip it.
        panel.relaunchWhilePaused()

        quickSettings.assertQuickSettingsTitleDisplayed()
    }

    @Test
    fun aNewIntentWhileStoppedIsAFreshSummonNotAFlip() {
        panel.relaunchWithNewIntent()
        quickSettings.assertQuickSettingsTitleDisplayed()

        // Move past the 300 ms debounce so it cannot mask the visibility guard.
        TestAppModule.clock.advanceByMillis(400)
        panel.moveTo(Lifecycle.State.CREATED)
        panel.relaunchWithNewIntent()
        panel.moveTo(Lifecycle.State.RESUMED)
        panel.waitForIdle()

        notifications.assertNotificationsTitleDisplayed()
    }

    @Test
    fun eachRootPageKeepsItsSelectionAcrossAFlip() {
        notifications.grantListenerAccess()
        seed(item("a", ALPHA), item("b", BETA), item("c", GAMMA))
        notifications.awaitNotificationFocus("a")
        notifications.selectNext()
        notifications.selectNext()
        notifications.assertNotificationSelected("c")

        TestAppModule.clock.advanceByMillis(400)
        panel.pressKey(KeyEvent.KEYCODE_CALL)          // flip to Quick settings
        quickSettings.assertQuickSettingsTitleDisplayed()

        TestAppModule.clock.advanceByMillis(400)
        panel.pressKey(KeyEvent.KEYCODE_CALL)          // flip back

        notifications.assertNotificationSelected("c")
    }

    private companion object {
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val GAMMA = "Gamma"
    }
}
