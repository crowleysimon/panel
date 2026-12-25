package com.crowleysimon.panel

import android.content.Context
import android.provider.Settings
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.di.TestAppModule
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.settings.DndOps
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.FakeDndOps
import com.crowleysimon.panel.testing.robots.activity.PanelLifecycleRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Clock
import javax.inject.Inject
import org.junit.Assert.assertEquals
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
    val panel = PanelLifecycleRobot()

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

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int): String = context().getString(id)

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

    private fun grantListenerAccess() {
        Settings.Secure.putString(
            context().contentResolver,
            "enabled_notification_listeners",
            "${context().packageName}/$INTERCEPTOR_CLASS",
        )
        panel.interruptAndResume()
    }

    @Test
    fun aCategoryLessCreateLandsOnNotificationsInsteadOfSetup() {
        panel.assertFirstTextDisplayed(string(R.string.title_notifications))
        panel.assertAbsent(string(R.string.title_setup))
    }

    @Test
    fun anInterruptionWhileQuickSettingsIsFlippedResetsThePage() {
        panel.pressCall()
        panel.assertFirstTextDisplayed(string(R.string.title_quick_settings))

        panel.interruptAndResume()

        panel.assertFirstTextDisplayed(string(R.string.title_notifications))
        panel.assertAbsent(string(R.string.title_quick_settings))
    }

    @Test
    fun anOwnJumpFromSettingsSurvivesAnInterruption() {
        panel.pressPound()
        panel.awaitListFocus("row_${RowIds.THEME}")
        panel.pressDown(2)
        panel.assertSelected("row_${RowIds.JUMP_WIFI}")

        panel.pressCenter()   // own jump

        panel.interruptAndResume()

        // The pushed Settings screen is still on the stack, not dropped to the root.
        panel.assertFirstTextDisplayed(THEME_ROW)
    }

    @Test
    fun anOwnJumpFromQuickSettingsPreservesThePage() {
        (dnd as FakeDndOps).access = false
        panel.interruptAndResume()                                        // rebuild rows without the grant

        panel.pressCall()
        panel.awaitListFocus("row_${RowIds.BRIGHTNESS}")
        panel.pressDown(FOUR_DOWNS)
        panel.assertSelected("row_${RowIds.DND}")

        panel.pressCenter()   // own jump to the grant

        panel.interruptAndResume()

        panel.assertFirstTextDisplayed(string(R.string.title_quick_settings))
    }

    @Test
    fun aNewIntentRelaunchFlipsTheVisiblePanelOnceAndDebouncesTheSecondPress() {
        panel.assertFirstTextDisplayed(string(R.string.title_notifications))

        panel.relaunchWithNewIntent()
        panel.assertFirstTextDisplayed(string(R.string.title_quick_settings))

        // The production 300 ms debounce against the fixed graph clock: the second
        // press at the same instant is swallowed.
        panel.relaunchWithNewIntent()
        panel.assertFirstTextDisplayed(string(R.string.title_quick_settings))
    }

    @Test
    fun aNewIntentRelaunchPopsSettingsSoThePageFlipIsVisible() {
        panel.pressPound()
        panel.assertFirstTextDisplayed(THEME_ROW)

        panel.relaunchWithNewIntent()

        panel.assertFirstTextDisplayed(string(R.string.title_quick_settings))
        panel.assertAbsent(THEME_ROW)
    }

    @Test
    fun aNewIntentRelaunchWhilePausedFlipsTheVisiblePanel() {
        panel.assertFirstTextDisplayed(string(R.string.title_notifications))

        // A singleTask relaunch of the resumed activity pauses it, delivers the new
        // intent and resumes it: onPause -> onNewIntent -> onResume (no onStop).
        // The pause must not reset the session, or the intent cannot flip it.
        panel.relaunchWhilePaused()

        panel.assertFirstTextDisplayed(string(R.string.title_quick_settings))
    }

    @Test
    fun aNewIntentWhileStoppedIsAFreshSummonNotAFlip() {
        panel.relaunchWithNewIntent()
        panel.assertFirstTextDisplayed(string(R.string.title_quick_settings))

        // Move past the 300 ms debounce so it cannot mask the visibility guard.
        TestAppModule.clock.advanceByMillis(400)
        panel.moveTo(Lifecycle.State.CREATED)
        panel.relaunchWithNewIntent()
        panel.moveTo(Lifecycle.State.RESUMED)
        panel.waitForIdle()

        panel.assertFirstTextDisplayed(string(R.string.title_notifications))
    }

    @Test
    fun eachRootPageKeepsItsSelectionAcrossAFlip() {
        grantListenerAccess()
        seed(item("a", ALPHA), item("b", BETA), item("c", GAMMA))
        panel.awaitListFocus("notif_a")
        panel.pressDown(2)
        panel.assertSelected("notif_c")

        TestAppModule.clock.advanceByMillis(400)
        panel.pressCall()          // flip to Quick settings
        panel.assertFirstTextDisplayed(string(R.string.title_quick_settings))

        TestAppModule.clock.advanceByMillis(400)
        panel.pressCall()          // flip back

        panel.assertSelected("notif_c")
    }

    private companion object {
        const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"
        const val THEME_ROW = "1 Theme"
        const val FOUR_DOWNS = 4
        const val ALPHA = "Alpha"
        const val BETA = "Beta"
        const val GAMMA = "Gamma"
    }
}
