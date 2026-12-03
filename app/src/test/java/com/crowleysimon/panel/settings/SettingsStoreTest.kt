package com.crowleysimon.panel.settings

import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.testing.testSettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsStoreTest {

    private fun store(scope: kotlinx.coroutines.CoroutineScope) =
        testSettingsStore(ApplicationProvider.getApplicationContext(), scope)

    @Test
    fun `configured keycode defaults to unset`() = runTest {
        assertEquals(-1, store(this).configuredKeyCode.first())
    }

    @Test
    fun `configured keycode round trips through the store`() = runTest {
        val s = store(this)
        s.setConfiguredKeyCode(23)
        assertEquals(23, s.configuredKeyCode.first())
    }

    @Test
    fun `hint bar style defaults to DEFAULT and round trips`() = runTest {
        val s = store(this)
        assertEquals(HintBarStyle.DEFAULT, s.hintBarStyle.first())
        s.setHintBarStyle(HintBarStyle.OFF)
        assertEquals(HintBarStyle.OFF, s.hintBarStyle.first())
    }

    @Test
    fun `theme mode defaults to SYSTEM and round trips`() = runTest {
        val s = store(this)
        assertEquals(ThemeMode.SYSTEM, s.themeMode.first())
        s.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, s.themeMode.first())
    }
}
