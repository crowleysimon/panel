package com.crowleysimon.panel.ui.screens.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.FamilyPreferencesSnapshot
import com.crowleysimon.panel.settings.HintBarStyle
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.ThemeMode
import com.crowleysimon.panel.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsWriteOrderingTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    private class TransactionGate {
        val reached = CompletableDeferred<Unit>()
        val complete = CompletableDeferred<Unit>()
    }

    private class DelayedDataStore(
        private val failWrites: Set<Int> = emptySet(),
        private val publish: Boolean = true,
    ) : DataStore<Preferences> {
        private var stored = emptyPreferences()
        private val _data = MutableStateFlow(stored)
        // A fresh collector sees durable state even without publishing intermediate emissions.
        override val data: Flow<Preferences> = if (publish) _data else flow { emit(stored) }
        val gates = Channel<TransactionGate>(Channel.UNLIMITED)
        val savedValues = mutableListOf<String>()
        private var count = 0
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
            val gate = TransactionGate()
            gates.send(gate)
            gate.reached.complete(Unit)
            gate.complete.await()
            if (count++ in failWrites) throw IOException("injected write failure")
            val saved = transform(stored).also {
                stored = it
                if (publish) _data.value = it
            }
            saved.asMap()[THEME_KEY]?.let { savedValues += it as String }
            return saved
        }
    }

    private fun vm(store: DataStore<Preferences>): SettingsViewModel =
        SettingsViewModel(SettingsStore(store, FamilyPreferencesSnapshot.NoOp, Dispatchers.Unconfined))

    @Test
    fun `three rapid cycles complete the full round trip`() = runTest {
        val store = DelayedDataStore()
        val viewModel = vm(store)
        runCurrent()
        viewModel.cycleTheme(1)
        viewModel.cycleTheme(1)
        viewModel.cycleTheme(1)
        assertEquals(true, viewModel.themeWritesPending.value)
        assertEquals(ThemeMode.SYSTEM, viewModel.themeMode.value)
        runCurrent()
        repeat(3) {
            store.gates.receive().complete.complete(Unit)
            runCurrent()
        }
        advanceUntilIdle()
        assertEquals(ThemeMode.SYSTEM, viewModel.themeMode.value)
        assertEquals(false, viewModel.themeWritesPending.value)
        assertEquals(listOf("LIGHT", "DARK", "SYSTEM"), store.savedValues)
        assertEquals(null, viewModel.saveError.value)
    }

    @Test
    fun `duplicated delayed cycles reach dark instead of being lost at light`() = runTest {
        val store = DelayedDataStore()
        val viewModel = vm(store)
        runCurrent()
        viewModel.cycleTheme(1)
        viewModel.cycleTheme(1)
        assertEquals(ThemeMode.DARK, viewModel.themeMode.value)
        runCurrent()
        repeat(2) {
            store.gates.receive().complete.complete(Unit)
            runCurrent()
        }
        advanceUntilIdle()
        assertEquals(ThemeMode.DARK, viewModel.themeMode.value)
        assertEquals(listOf("LIGHT", "DARK"), store.savedValues)
    }

    @Test
    fun `a later failure rolls back to a successfully saved value without an emission`() = runTest {
        val store = DelayedDataStore(failWrites = setOf(1), publish = false)
        val viewModel = vm(store)
        runCurrent()
        viewModel.cycleTheme(1)
        viewModel.cycleTheme(1)
        assertEquals(ThemeMode.DARK, viewModel.themeMode.value)
        runCurrent()
        repeat(2) {
            store.gates.receive().complete.complete(Unit)
            runCurrent()
        }
        advanceUntilIdle()
        assertEquals(ThemeMode.LIGHT, viewModel.themeMode.value)
        assertEquals(listOf("LIGHT"), store.savedValues)
        assertEquals(R.string.msg_setting_save_failed, viewModel.saveError.value)
    }

    @Test
    fun `hint cycles are retained when theme save fails independently`() = runTest {
        val store = DelayedDataStore(failWrites = setOf(0))
        val viewModel = vm(store)
        runCurrent()
        viewModel.cycleTheme(1)
        viewModel.cycleHintBarStyle(1)
        viewModel.cycleHintBarStyle(1)
        assertEquals(HintBarStyle.OFF, viewModel.hintBarStyle.value)
        runCurrent()
        repeat(3) {
            store.gates.receive().complete.complete(Unit)
            runCurrent()
        }
        advanceUntilIdle()
        assertEquals(ThemeMode.SYSTEM, viewModel.themeMode.value)
        assertEquals(R.string.msg_setting_save_failed, viewModel.saveError.value)
        assertEquals(HintBarStyle.OFF, viewModel.hintBarStyle.value)
    }

    companion object {
        private val THEME_KEY = androidx.datastore.preferences.core.stringPreferencesKey("themeMode")
    }
}
