package com.crowleysimon.panel

import android.content.Context
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.di.TestSettingsBinding
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.HintBarStyle
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.ThemeMode
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * D14: a corrupt settings file loads defaults without a crash *and* the production
 * corruption handler replaces the corrupt data on disk.
 *
 * The file is prepared before the graph is created ([TestSettingsBinding]), so the
 * DataStore the activity starts with is the production factory reading this exact
 * file. `SettingsStore.safeData` catches `IOException` on read, so a handler-less
 * store still *renders* defaults; the handler's unique guarantee is that the file
 * is repaired and stays writable, which is what is asserted.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class SettingsCorruptionFlowTest {

    private lateinit var corruptFile: File

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val corruptSettingsRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val context = ApplicationProvider.getApplicationContext<Context>()
                val name = "settings-corrupt-${UUID.randomUUID()}"
                corruptFile = context.preferencesDataStoreFile(name).apply {
                    parentFile?.mkdirs()
                    writeBytes(CORRUPT_BYTES)
                }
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
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int): String = context().getString(id)

    @Test
    fun aCorruptSettingsFileLoadsDefaultsWithoutCrashingAndIsRepaired() {
        // The launch itself is pinned: the activity rendered from the corrupt file.
        composeRule.onAllNodesWithText(string(R.string.title_setup)).onFirst().assertIsDisplayed()

        // Defaults load through the running activity's real store.
        assertEquals(ThemeMode.SYSTEM, runBlocking { settingsStore.themeMode.first() })
        assertEquals(HintBarStyle.DEFAULT, runBlocking { settingsStore.hintBarStyle.first() })

        // The production handler replaces the corrupt bytes with defaults.
        val deadline = System.nanoTime() + 10_000_000_000L
        while (System.nanoTime() < deadline && corruptFile.readBytes().contentEquals(CORRUPT_BYTES)) {
            composeRule.waitForIdle()
            Thread.sleep(10)
        }
        assertFalse(
            "the production corruption handler must replace the corrupt file with defaults",
            corruptFile.readBytes().contentEquals(CORRUPT_BYTES),
        )

        // ...and the repaired store is writable through the real screen.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_BACK)
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitTheme(ThemeMode.LIGHT)
    }

    /**
     * The write lands on the DataStore's own scope, so the read has to leave room
     * for it — and it must not sit inside `waitUntil`, whose loop starves the very
     * write it is polling for.
     */
    private fun awaitTheme(expected: ThemeMode) {
        val deadline = System.nanoTime() + STORE_TIMEOUT_NANOS
        var seen: ThemeMode? = null
        while (System.nanoTime() < deadline) {
            seen = runBlocking { settingsStore.themeMode.first() }
            if (seen == expected) return
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals("the repaired store must be writable", expected, seen)
    }

    private companion object {
        const val STORE_TIMEOUT_NANOS = 10_000_000_000L

        /**
         * Bytes the preferences proto cannot decode. A text blob can parse as a valid
         * proto with unknown fields, which would never reach the handler, so this is
         * deliberately unparseable wire data.
         */
        val CORRUPT_BYTES = ByteArray(64) { 0xFF.toByte() }
    }
}
