package com.crowleysimon.panel

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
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
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.SettingsRobot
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
    val panelActivity = PanelActivityRobot()

    private val settings = SettingsRobot(panelActivity)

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

    private fun awaitObserverDelivery(predicate: () -> Boolean) {
        val deadline = System.nanoTime() + TIMEOUT_NANOS
        do {
            panelActivity.pumpMainLooper()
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
            panelActivity.pumpMainLooper()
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
        settings.openSettingsViaBackDispatcher()

        val initial = FamilyPreferencesClient.read(context())
        assertEquals(FamilyThemeMode.SYSTEM, initial?.themeMode)
        assertEquals(FamilyHintBarStyle.DEFAULT, initial?.hintBarStyle)

        settings.cycleChoiceForward()
        awaitFamilyPrefs("theme LIGHT") { it.themeMode == FamilyThemeMode.LIGHT }
        awaitObserverDelivery { notifiedUris.contains(FamilyPreferencesContract.CONTENT_URI) }
        assertTrue(
            "provider must notify observers on ${FamilyPreferencesContract.CONTENT_URI}",
            notifiedUris.contains(FamilyPreferencesContract.CONTENT_URI),
        )

        val notificationsAfterLight = notifiedUris.size
        settings.cycleChoiceForward()
        awaitFamilyPrefs("theme DARK") { it.themeMode == FamilyThemeMode.DARK }
        awaitObserverDelivery { notifiedUris.size > notificationsAfterLight }
        assertTrue(
            "second theme change must fire another ContentObserver notification",
            notifiedUris.size > notificationsAfterLight,
        )

        settings.cycleChoiceBackward()
        awaitFamilyPrefs("theme back to LIGHT") { it.themeMode == FamilyThemeMode.LIGHT }
    }

    @Test
    fun cyclingHintBarStyleInSettingsUpdatesProviderNotifiesObserversAndHidesHintBar() {
        settings.openSettingsViaBackDispatcher()
        settings.selectNextRow()
        settings.assertRowSelected(RowIds.HINT_STYLE)

        // Default -> Compact.
        settings.cycleChoiceForward()
        awaitFamilyPrefs("hint bar COMPACT") { it.hintBarStyle == FamilyHintBarStyle.COMPACT }
        awaitObserverDelivery { notifiedUris.contains(FamilyPreferencesContract.CONTENT_URI) }
        assertTrue(notifiedUris.contains(FamilyPreferencesContract.CONTENT_URI))

        // Compact -> Off: the provider publishes OFF and the in-app HintBar hides.
        settings.cycleChoiceForward()
        awaitFamilyPrefs("hint bar OFF") { it.hintBarStyle == FamilyHintBarStyle.OFF }
        settings.awaitHintLabelAbsent(R.string.common_close)
        settings.assertHintLabelAbsent(R.string.common_close)

        // Off -> Default: wraps around and restores the HintBar.
        settings.cycleChoiceForward()
        awaitFamilyPrefs("hint bar DEFAULT") { it.hintBarStyle == FamilyHintBarStyle.DEFAULT }
        settings.awaitHintLabelDisplayed(R.string.common_close)
        settings.assertHintLabelDisplayed(R.string.common_close)
    }

    @Test
    fun familyPreferencesRemainConsistentInProviderAcrossActivityRecreation() {
        settings.openSettingsViaBackDispatcher()

        // Theme -> DARK (two Rights from SYSTEM).
        settings.cycleChoiceForward()
        awaitFamilyPrefs("theme LIGHT") { it.themeMode == FamilyThemeMode.LIGHT }
        settings.cycleChoiceForward()
        awaitFamilyPrefs("theme DARK") { it.themeMode == FamilyThemeMode.DARK }

        // Hint bar -> COMPACT (one Down, one Right).
        settings.selectNextRow()
        settings.assertRowSelected(RowIds.HINT_STYLE)
        settings.cycleChoiceForward()
        awaitFamilyPrefs("hint bar COMPACT") { it.hintBarStyle == FamilyHintBarStyle.COMPACT }

        // Recreate the activity and confirm both the UI and ContentProvider stay in sync.
        panelActivity.recreate()
        settings.awaitSettingsFocus()

        val afterRecreate = FamilyPreferencesClient.read(context())
        assertEquals(FamilyThemeMode.DARK, afterRecreate?.themeMode)
        assertEquals(FamilyHintBarStyle.COMPACT, afterRecreate?.hintBarStyle)
        settings.assertThemeValueDisplayed(R.string.theme_dark)
        settings.assertHintBarStyleValueDisplayed(R.string.hint_style_compact)
    }

    private companion object {
        const val TIMEOUT_NANOS = 10_000_000_000L
    }
}
