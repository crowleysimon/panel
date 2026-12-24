package com.crowleysimon.panel

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.family.ui.components.FamilyHintBarStyle
import com.crowleysimon.family.ui.prefs.FamilyPreferences
import com.crowleysimon.family.ui.prefs.FamilyPreferencesClient
import com.crowleysimon.family.ui.prefs.FamilyPreferencesContract
import com.crowleysimon.family.ui.prefs.FamilyThemeMode
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.FAMILY_PREFS_SNAPSHOT_NAME
import com.crowleysimon.panel.settings.FamilyPreferencesProvider
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.testing.pressHardwareKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * End-to-end Family Preferences flow through the real Hilt graph:
 * hardware key changes on [PanelActivity]'s Settings screen -> SettingsViewModel ->
 * SettingsStore -> AndroidFamilyPreferencesSnapshot -> [FamilyPreferencesProvider]
 * + ContentResolver `notifyChange` -> [FamilyPreferencesClient.read].
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class FamilyPreferencesFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val providerRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val ctx = ApplicationProvider.getApplicationContext<Context>()
                ctx.getSharedPreferences(FAMILY_PREFS_SNAPSHOT_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .commit()
                Robolectric.setupContentProvider(
                    FamilyPreferencesProvider::class.java,
                    FamilyPreferencesContract.AUTHORITY,
                )
                base.evaluate()
            }
        }
    }

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<PanelActivity>()

    private val notifiedUris = CopyOnWriteArrayList<Uri>()
    private lateinit var observer: ContentObserver

    @Before
    fun setUp() {
        hiltRule.inject()
        notifiedUris.clear()
        observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                if (uri != null) notifiedUris += uri
            }
        }
        context().contentResolver.registerContentObserver(
            FamilyPreferencesContract.CONTENT_URI,
            true,
            observer,
        )
    }

    @After
    fun tearDown() {
        context().contentResolver.unregisterContentObserver(observer)
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun string(id: Int): String = context().getString(id)

    private fun openSettings() {
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_POUND)
        composeRule.awaitListFocus("row_${RowIds.THEME}")
    }

    private fun awaitObserverDelivery(predicate: () -> Boolean) {
        val deadline = System.nanoTime() + TIMEOUT_NANOS
        do {
            composeRule.runOnUiThread { shadowOf(Looper.getMainLooper()).idle() }
            composeRule.waitForIdle()
            if (predicate()) return
            Thread.sleep(20)
        } while (System.nanoTime() < deadline)
        assertTrue(
            "ContentObserver delivery must follow the published mirror; notifications=$notifiedUris",
            predicate(),
        )
    }

    private fun awaitFamilyPrefs(
        description: String,
        predicate: (FamilyPreferences) -> Boolean,
    ): FamilyPreferences {
        val deadline = System.nanoTime() + TIMEOUT_NANOS
        var last: FamilyPreferences? = null
        while (System.nanoTime() < deadline) {
            composeRule.runOnUiThread { shadowOf(Looper.getMainLooper()).idle() }
            composeRule.waitForIdle()
            last = FamilyPreferencesClient.read(context())
            if (last != null && predicate(last)) return last
            Thread.sleep(20)
        }
        assertNotNull("FamilyPreferencesClient.read returned null while waiting for $description", last)
        assertTrue("timed out waiting for $description; last=$last", predicate(last!!))
        return last
    }

    @Test
    fun cyclingThemeInSettingsUpdatesFamilyPreferencesProviderAndNotifiesObservers() {
        openSettings()

        val initial = FamilyPreferencesClient.read(context())
        assertEquals(FamilyThemeMode.SYSTEM, initial?.themeMode)
        assertEquals(FamilyHintBarStyle.DEFAULT, initial?.hintBarStyle)

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitFamilyPrefs("theme LIGHT") { it.themeMode == FamilyThemeMode.LIGHT }
        awaitObserverDelivery { notifiedUris.contains(FamilyPreferencesContract.CONTENT_URI) }
        assertTrue(
            "provider must notify observers on ${FamilyPreferencesContract.CONTENT_URI}",
            notifiedUris.contains(FamilyPreferencesContract.CONTENT_URI),
        )

        val notificationsAfterLight = notifiedUris.size
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitFamilyPrefs("theme DARK") { it.themeMode == FamilyThemeMode.DARK }
        awaitObserverDelivery { notifiedUris.size > notificationsAfterLight }
        assertTrue(
            "second theme change must fire another ContentObserver notification",
            notifiedUris.size > notificationsAfterLight,
        )

        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_LEFT)
        awaitFamilyPrefs("theme back to LIGHT") { it.themeMode == FamilyThemeMode.LIGHT }
    }

    @Test
    fun cyclingHintBarStyleInSettingsUpdatesProviderNotifiesObserversAndHidesHintBar() {
        openSettings()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("row_${RowIds.HINT_STYLE}").assertIsSelected()

        // Default -> Compact.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitFamilyPrefs("hint bar COMPACT") { it.hintBarStyle == FamilyHintBarStyle.COMPACT }
        awaitObserverDelivery { notifiedUris.contains(FamilyPreferencesContract.CONTENT_URI) }
        assertTrue(notifiedUris.contains(FamilyPreferencesContract.CONTENT_URI))

        // Compact -> Off: the provider publishes OFF and the in-app HintBar hides.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitFamilyPrefs("hint bar OFF") { it.hintBarStyle == FamilyHintBarStyle.OFF }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(string(R.string.common_close))
                .fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithText(string(R.string.common_close)).assertDoesNotExist()

        // Off -> Default: wraps around and restores the HintBar.
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitFamilyPrefs("hint bar DEFAULT") { it.hintBarStyle == FamilyHintBarStyle.DEFAULT }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(string(R.string.common_close))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(string(R.string.common_close)).assertIsDisplayed()
    }

    @Test
    fun familyPreferencesRemainConsistentInProviderAcrossActivityRecreation() {
        openSettings()

        // Theme -> DARK (two Rights from SYSTEM).
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitFamilyPrefs("theme LIGHT") { it.themeMode == FamilyThemeMode.LIGHT }
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitFamilyPrefs("theme DARK") { it.themeMode == FamilyThemeMode.DARK }

        // Hint bar -> COMPACT (one Down, one Right).
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        composeRule.onNodeWithTag("row_${RowIds.HINT_STYLE}").assertIsSelected()
        composeRule.pressHardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitFamilyPrefs("hint bar COMPACT") { it.hintBarStyle == FamilyHintBarStyle.COMPACT }

        // Recreate the activity and confirm both the UI and ContentProvider stay in sync.
        composeRule.activityRule.scenario.recreate()
        composeRule.awaitListFocus("row_${RowIds.THEME}")

        val afterRecreate = FamilyPreferencesClient.read(context())
        assertEquals(FamilyThemeMode.DARK, afterRecreate?.themeMode)
        assertEquals(FamilyHintBarStyle.COMPACT, afterRecreate?.hintBarStyle)
        composeRule.onNodeWithText(string(R.string.theme_dark)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.hint_style_compact)).assertIsDisplayed()
    }

    private companion object {
        const val TIMEOUT_NANOS = 10_000_000_000L
    }
}
