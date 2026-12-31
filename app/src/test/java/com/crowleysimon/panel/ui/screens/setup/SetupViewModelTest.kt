package com.crowleysimon.panel.ui.screens.setup

import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.key.UNSET_KEY_CODE
import com.crowleysimon.panel.settings.GrantStatus
import com.crowleysimon.panel.settings.PermissionChecker
import com.crowleysimon.panel.settings.FailingPreferencesDataStore
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.testing.testSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SetupViewModelTest {

    @After
    fun resetLearning() {
        KeyLearningState.startLearning()
        KeyLearningState.stopLearning()
    }

    private fun store(): SettingsStore =
        testSettingsStore(
            ApplicationProvider.getApplicationContext(),
            CoroutineScope(Dispatchers.Unconfined),
        )

    private fun vm() = SetupViewModel(
        store(),
        PermissionChecker(ApplicationProvider.getApplicationContext()),
    )

    @Test
    fun `configured key defaults to unset`() = runTest {
        assertEquals(UNSET_KEY_CODE, vm().configuredKeyCode.first())
    }

    @Test
    fun `learning session mirrors into the screen flows`() = runTest {
        val viewModel = vm()
        assertEquals(false, viewModel.learning.value)
        KeyLearningState.startLearning()
        KeyLearningState.record(23)
        assertEquals(true, viewModel.learning.value)
        assertEquals(23, viewModel.learnedKey.value)
        KeyLearningState.stopLearning()
        assertEquals(false, viewModel.learning.value)
    }

    @Test
    fun `refresh grants reads the permission checker`() {
        val viewModel = vm()
        // Robolectric binds no notification listener, DND grant or accessibility
        // service; its shadow grants WRITE_SETTINGS by default.
        assertEquals(GrantStatus(false, false, true, false), viewModel.grants.value)
    }

    @Test
    fun `failed key write leaves learning active and allows a successful retry`() = runTest {
        val failing = SetupViewModel(
            SettingsStore(FailingPreferencesDataStore),
            PermissionChecker(ApplicationProvider.getApplicationContext()),
        )
        KeyLearningState.startLearning()
        KeyLearningState.record(23)
        failing.saveLearning(23)
        advanceUntilIdle()
        assertEquals(true, KeyLearningState.learning.value)
        assertEquals(23, KeyLearningState.recorded.value)
        assertEquals(com.crowleysimon.panel.R.string.msg_key_save_failed, failing.saveError.value)
        assertEquals(false, failing.saving.value)

        val working = vm()
        working.saveLearning(23)
        assertEquals(false, KeyLearningState.learning.value)
        assertEquals(23, working.configuredKeyCode.first())
    }
}
