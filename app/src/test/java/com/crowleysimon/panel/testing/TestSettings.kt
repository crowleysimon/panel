package com.crowleysimon.panel.testing

import android.content.Context
import com.crowleysimon.panel.settings.SettingsStore
import com.crowleysimon.panel.settings.createSettingsDataStore
import java.util.UUID
import kotlinx.coroutines.CoroutineScope

/** A [SettingsStore] on a uniquely named file, isolated from every other test. */
fun testSettingsStore(context: Context, scope: CoroutineScope): SettingsStore =
    SettingsStore(createSettingsDataStore(context, scope, "settings-test-${UUID.randomUUID()}"))
