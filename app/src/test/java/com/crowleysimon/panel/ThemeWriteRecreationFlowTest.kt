package com.crowleysimon.panel

import android.app.UiModeManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.di.FamilyPrefsModule
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.FamilyPreferencesSnapshot
import com.crowleysimon.panel.settings.HintBarStyle
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.ThemeMode
import com.crowleysimon.panel.ui.screens.settings.SettingsViewModel
import com.crowleysimon.panel.testing.RecordingUiModeManagerShadow
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A durable theme must not recreate away the result of the write that requested it. */
@HiltAndroidTest
@UninstallModules(FamilyPrefsModule::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    application = HiltTestApplication::class,
    sdk = [34],
    qualifiers = "w360dp-h800dp",
    shadows = [RecordingUiModeManagerShadow::class],
)
class ThemeWriteRecreationFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    private val mirrorProbe = BlockingMirror()

    @BindValue
    @JvmField
    internal val mirror: FamilyPreferencesSnapshot = mirrorProbe

    @Inject lateinit var settingsStore: SettingsStore
    private lateinit var settingsViewModel: SettingsViewModel

    private val main = Handler(Looper.getMainLooper())
    private var recreations = 0

    @Before
    fun setUp() {
        hiltRule.inject()
        RecordingUiModeManagerShadow.clear()
        // The recording list is per-test, but the framework's current mode is not.
        // Reset it without the old test's configuration-change callback attached.
        context().getSystemService(UiModeManager::class.java)
            .setApplicationNightMode(UiModeManager.MODE_NIGHT_AUTO)
        RecordingUiModeManagerShadow.clear()
        RecordingUiModeManagerShadow.onApplicationNightModeChanged = {
            main.post {
                composeRule.activityRule.scenario.onActivity {
                    if (!it.isDestroyed) {
                        recreations++
                        it.recreate()
                    }
                }
            }
        }
        composeRule.activityRule.scenario.onActivity {
            settingsViewModel = ViewModelProvider(it)[SettingsViewModel::class.java]
        }
    }

    @Test
    fun `mirror failure is not lost when the activity recreates`() {
        mirrorProbe.succeed = false
        assertEquals("a test must start at its default", ThemeMode.SYSTEM, runBlocking { settingsStore.themeMode.first() })
        openTheme()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue("the Activity must share the in-flight write", settingsViewModel.themeWritesPending.value)
        assertEquals(
            "pending must be the theme write, not the hint write",
            ThemeMode.LIGHT,
            settingsViewModel.themeMode.value,
        )
        awaitStoredLight()
        awaitMirror()
        assertEquals("no premature configuration change", 0, recreations)
        assertEquals("night mode must wait for the mirror outcome", 0, mirrorProbe.completed.get())
        assertFalse(RecordingUiModeManagerShadow.applied.contains(UiModeManager.MODE_NIGHT_NO))
        assertEquals("no premature configuration change", 0, recreations)

        mirrorProbe.release.countDown()
        awaitRecreation()

        composeRule.onAllNodesWithText(context().getString(R.string.msg_family_mirror_failed))
            .onFirst()
            .assertIsDisplayed()
    }

    @Test
    fun `successful theme applies after its mirror and recreates consistently`() {
        assertEquals("a test must start at its default", ThemeMode.SYSTEM, runBlocking { settingsStore.themeMode.first() })
        openTheme()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue("the Activity must share the theme write", settingsViewModel.themeWritesPending.value)
        awaitStoredLight()
        awaitMirror()
        assertFalse(RecordingUiModeManagerShadow.applied.contains(UiModeManager.MODE_NIGHT_NO))

        mirrorProbe.release.countDown()
        awaitRecreation()

        assertEquals(1, mirrorProbe.completed.get())
        assertEquals(
            UiModeManager.MODE_NIGHT_NO,
            shadowOf(context().getSystemService(UiModeManager::class.java)).applicationNightMode,
        )
        composeRule.onNodeWithTag("row_theme").assertIsDisplayed()
        composeRule.onAllNodesWithText(context().getString(R.string.theme_light))
            .onFirst()
            .assertIsDisplayed()
        assertEquals(1, recreations)
    }

    private fun openTheme() {
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_theme")
    }

    private fun awaitMirror() {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (System.nanoTime() < deadline) {
            // The write actor is main-dispatched until SettingsStore switches to IO.
            // Blocking this test thread must not block that actor's first launch.
            composeRule.waitForIdle()
            if (mirrorProbe.entered.await(1, TimeUnit.MILLISECONDS)) return
        }
        assertTrue(
            "mirror must start while the write is pending: " +
                "uiTheme=${settingsViewModel.themeMode.value}, " +
                "pending=${settingsViewModel.themeWritesPending.value}",
            false,
        )
    }

    private fun awaitStoredLight() {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (System.nanoTime() < deadline) {
            if (runBlocking { settingsStore.themeMode.first() } == ThemeMode.LIGHT) return
            composeRule.waitForIdle()
            Thread.sleep(25)
        }
        error("Light must reach DataStore before its mirror completes")
    }

    private fun awaitRecreation() {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (System.nanoTime() < deadline && recreations == 0) {
            composeRule.waitForIdle()
            Thread.sleep(10)
        }
        assertTrue("the completed write may recreate the activity", recreations > 0)
        composeRule.waitForIdle()
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    class BlockingMirror : FamilyPreferencesSnapshot {
        @Volatile var succeed = true
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val completed = AtomicInteger()

        override fun updateThemeMode(mode: ThemeMode): Boolean {
            entered.countDown()
            check(release.await(10, TimeUnit.SECONDS)) { "mirror release timed out" }
            completed.incrementAndGet()
            return succeed
        }

        override fun updateHintBarStyle(style: HintBarStyle) = true
        override fun sync(themeMode: ThemeMode, hintBarStyle: HintBarStyle) = true
    }
}
