package com.crowleysimon.panel

import android.content.Context
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.di.TestSettingsBinding
import com.crowleysimon.panel.key.KeyInterceptor
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.HintBarStyle
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.ThemeMode
import com.crowleysimon.panel.settings.createSettingsDataStore
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
import com.crowleysimon.panel.testing.setAccessibilityGranted
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * F12: settings written through the real activity survive process death.
 *
 * The JVM stand-in for process death is to take the bytes the activity wrote to
 * disk, copy them to a second file, and open a **fresh** `DataStore` over the copy
 * through the production factory. The running graph's own store cannot tell a
 * persisted value from one that only lives in memory; a fresh store over the
 * on-disk bytes can.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class SettingsDurabilityFlowTest {

    private lateinit var sourceFile: File

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val settingsFileRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val context = ApplicationProvider.getApplicationContext<Context>()
                val name = "settings-death-${UUID.randomUUID()}"
                sourceFile = context.preferencesDataStoreFile(name)
                TestSettingsBinding.fileName = name
                try {
                    base.evaluate()
                } finally {
                    TestSettingsBinding.fileName = null
                }
            }
        }
    }

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    @Inject
    lateinit var settingsStore: SettingsStore

    @Before
    fun setUp() {
        hiltRule.inject()
        resetLearning()
    }

    @After
    fun tearDown() {
        resetLearning()
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int, vararg args: Any): String =
        if (args.isEmpty()) context().getString(id) else context().getString(id, *args)

    private fun resetLearning() {
        KeyLearningState.startLearning()      // also clears the recorded key
        KeyLearningState.stopLearning()
    }

    @Test
    fun settingsWrittenThroughTheActivitySurviveInAFreshStoreOverTheSameFile() {
        // Theme -> DARK through the real Settings screen.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)          // leave Setup
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitTheme(ThemeMode.LIGHT)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitTheme(ThemeMode.DARK)

        // Hint bar -> OFF.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("row_${RowIds.HINT_STYLE}").assertExists()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitHintStyle(HintBarStyle.COMPACT)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitHintStyle(HintBarStyle.OFF)

        // Configured key through the real learning session, saved by the activity.
        repeat(5) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.onNodeWithTag("row_${RowIds.PANEL_SETUP}").assertExists()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.awaitListFocus("setup_row_0")
        setAccessibilityGranted(true)
        composeRule.activityRule.scenario.onActivity { it.recreate() }
        composeRule.waitForIdle()
        composeRule.awaitListFocus("setup_row_0")
        repeat(4) { composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)     // start learning
        assertTrue(KeyLearningState.learning.value)

        pressOnInterceptor(newInterceptor(), KeyEvent.KEYCODE_MENU)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(
                string(R.string.setup_key_found, "Menu"),
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_CENTER)     // save
        awaitStoredKey(KeyEvent.KEYCODE_MENU)

        // Process death: only the bytes on disk cross over.
        val copyName = "settings-death-copy-${UUID.randomUUID()}"
        val copyFile = context().preferencesDataStoreFile(copyName)
        sourceFile.copyTo(copyFile, overwrite = true)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val fresh = SettingsStore(createSettingsDataStore(context(), scope, copyName))
            assertEquals(ThemeMode.DARK, runBlocking { fresh.themeMode.first() })
            assertEquals(HintBarStyle.OFF, runBlocking { fresh.hintBarStyle.first() })
            assertEquals(
                KeyEvent.KEYCODE_MENU,
                runBlocking { fresh.configuredKeyCode.first() },
            )
        } finally {
            scope.cancel()
        }
    }

    private fun newInterceptor(): KeyInterceptor =
        Robolectric.buildService(KeyInterceptor::class.java).create().get()

    /** `onKeyEvent` is protected; the framework is its only caller. */
    private fun pressOnInterceptor(interceptor: KeyInterceptor, keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        composeRule.runOnUiThread {
            ON_KEY_EVENT.invoke(
                interceptor,
                KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0),
            )
        }
        composeRule.waitForIdle()
    }

    /**
     * The write lands on the DataStore's own scope, so the read has to leave room
     * for it — and it must not sit inside `waitUntil`, whose loop starves the very
     * write it is polling for.
     */
    private fun <T> awaitStored(read: suspend () -> T, expected: T, what: String) {
        val deadline = System.nanoTime() + STORE_TIMEOUT_NANOS
        var seen: T? = null
        while (System.nanoTime() < deadline) {
            seen = runBlocking { read() }
            if (seen == expected) return
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals("$what must reach the real DataStore", expected, seen)
    }

    private fun awaitTheme(expected: ThemeMode) =
        awaitStored({ settingsStore.themeMode.first() }, expected, "the theme")

    private fun awaitHintStyle(expected: HintBarStyle) =
        awaitStored({ settingsStore.hintBarStyle.first() }, expected, "the hint bar style")

    private fun awaitStoredKey(expected: Int) =
        awaitStored({ settingsStore.configuredKeyCode.first() }, expected, "the configured key")

    private companion object {
        const val STORE_TIMEOUT_NANOS = 10_000_000_000L

        val ON_KEY_EVENT = KeyInterceptor::class.java
            .getDeclaredMethod("onKeyEvent", KeyEvent::class.java)
            .apply { isAccessible = true }
    }
}
