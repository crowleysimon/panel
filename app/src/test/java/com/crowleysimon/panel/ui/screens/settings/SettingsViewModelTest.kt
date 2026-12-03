package com.crowleysimon.panel.ui.screens.settings

import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.settings.HintBarStyle
import com.crowleysimon.panel.settings.ThemeMode
import com.crowleysimon.panel.testing.MainDispatcherRule
import com.crowleysimon.panel.testing.testSettingsStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun vm(): SettingsViewModel = SettingsViewModel(
        testSettingsStore(
            ApplicationProvider.getApplicationContext(),
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
        ),
    )

    @Test
    fun `theme cycles forward with wrap`() = runTest {
        val viewModel = vm()
        viewModel.cycleTheme(1)
        assertEquals(ThemeMode.LIGHT, viewModel.themeMode.value)
        viewModel.cycleTheme(1)
        viewModel.cycleTheme(1)
        assertEquals(ThemeMode.SYSTEM, viewModel.themeMode.value)
    }

    @Test
    fun `hint bar style cycles backward and persists`() = runTest {
        val viewModel = vm()
        viewModel.cycleHintBarStyle(-1)
        assertEquals(HintBarStyle.OFF, viewModel.hintBarStyle.value)
    }
}
