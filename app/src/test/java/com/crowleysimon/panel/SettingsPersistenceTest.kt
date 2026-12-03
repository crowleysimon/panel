package com.crowleysimon.panel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.settings.HintBarStyle
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.ThemeMode
import com.crowleysimon.panel.settings.createSettingsDataStore
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Durability: the settings outlive the process that wrote them.
 *
 * The flow tests all read settings back through the *same* `SettingsStore`
 * instance the panel writes through, which cannot tell a value that was
 * persisted from one that only ever lived in that instance. Here the store is
 * built, written to, and then **abandoned** — its scope cancelled, the object
 * dropped — before a brand-new `DataStore` is opened over the same file. That is
 * the JVM's stand-in for process death, and it is the only way to be sure the
 * value is on disk rather than in a flow.
 *
 * A second Hilt graph cannot be built inside one Robolectric test, so this is
 * deliberately not driven through the panel; what it proves is the layer the
 * panel's writes land in.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsPersistenceTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun storeOver(name: String, scope: CoroutineScope) = SettingsStore(
        createSettingsDataStore(context(), scope, name),
    )

    @Test
    fun `the theme survives the process that set it`() {
        val name = "persist-${UUID.randomUUID()}"
        val first = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        runBlocking { storeOver(name, first).setThemeMode(ThemeMode.DARK) }
        // Process death: the scope goes, the store with it. The file does not.
        first.cancel()

        val second = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            assertEquals(ThemeMode.DARK, runBlocking { storeOver(name, second).themeMode.first() })
        } finally {
            second.cancel()
        }
    }

    @Test
    fun `the hint bar style survives the process that set it`() {
        val name = "persist-${UUID.randomUUID()}"
        val first = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        runBlocking { storeOver(name, first).setHintBarStyle(HintBarStyle.OFF) }
        first.cancel()

        val second = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            assertEquals(HintBarStyle.OFF, runBlocking { storeOver(name, second).hintBarStyle.first() })
        } finally {
            second.cancel()
        }
    }

    @Test
    fun `the learned panel key survives the process that captured it`() {
        val name = "persist-${UUID.randomUUID()}"
        val first = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        runBlocking { storeOver(name, first).setConfiguredKeyCode(android.view.KeyEvent.KEYCODE_MENU) }
        first.cancel()

        val second = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            assertEquals(
                android.view.KeyEvent.KEYCODE_MENU,
                runBlocking { storeOver(name, second).configuredKeyCode.first() },
            )
        } finally {
            second.cancel()
        }
    }

    @Test
    fun `a store that never wrote anything reads the defaults, not another run's values`() {
        val name = "persist-${UUID.randomUUID()}"
        val first = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        runBlocking { storeOver(name, first).setThemeMode(ThemeMode.LIGHT) }
        first.cancel()

        val other = "persist-${UUID.randomUUID()}"
        val second = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            assertEquals(ThemeMode.SYSTEM, runBlocking { storeOver(other, second).themeMode.first() })
        } finally {
            second.cancel()
        }
    }
}
