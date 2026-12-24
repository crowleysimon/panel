package com.crowleysimon.panel.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsWriteOutcomeTest {
    @Test
    fun `every user setter returns failure when datastore edit throws`() = runTest {
        val store = SettingsStore(FailingPreferencesDataStore)
        assertEquals(SettingsWriteResult.Failed, store.setConfiguredKeyCode(123))
        assertEquals(SettingsWriteResult.Failed, store.setThemeMode(ThemeMode.DARK))
        assertEquals(SettingsWriteResult.Failed, store.setHintBarStyle(HintBarStyle.COMPACT))
    }

    @Test
    fun `mirror failure is distinct and the durable theme still reads back`() = runTest {
        val store = testStore(FailingMirror)
        assertEquals(SettingsWriteResult.SavedMirrorFailed, store.setThemeMode(ThemeMode.DARK))
        assertEquals(ThemeMode.DARK, store.themeMode.first())
        assertEquals(false, store.syncFamilySnapshot())
    }

    @Test
    fun `successful mirror write reports saved`() = runTest {
        val store = testStore(FamilyPreferencesSnapshot.NoOp)
        assertEquals(SettingsWriteResult.Saved, store.setHintBarStyle(HintBarStyle.COMPACT))
        assertEquals(HintBarStyle.COMPACT, store.hintBarStyle.first())
    }

    private fun testStore(mirror: FamilyPreferencesSnapshot): SettingsStore = SettingsStore(
        createSettingsDataStore(
            ApplicationProvider.getApplicationContext<Context>(),
            CoroutineScope(Dispatchers.Unconfined),
            "settings-result-${java.util.UUID.randomUUID()}",
        ),
        mirror,
    )
}

internal object FailingPreferencesDataStore : DataStore<Preferences> {
    override val data: Flow<Preferences> = flowOf(emptyPreferences())
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        throw IOException("injected disk failure")
}

internal object FailingMirror : FamilyPreferencesSnapshot {
    override fun updateThemeMode(mode: ThemeMode) = false
    override fun updateHintBarStyle(style: HintBarStyle) = false
    override fun sync(themeMode: ThemeMode, hintBarStyle: HintBarStyle) = false
}
