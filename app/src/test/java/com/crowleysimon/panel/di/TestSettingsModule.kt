package com.crowleysimon.panel.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.crowleysimon.panel.settings.createSettingsDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.util.UUID
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

/**
 * Which settings file the graph gets. The default is a unique name per test, so
 * no two tests share a DataStore file (Robolectric shares the data directory).
 * A test that needs to seed or corrupt the file before the app opens it names
 * it in an instance initialiser — the compose rule launches the activity before
 * `@Before` — and clears it in `@After` so the next test gets a fresh file.
 */
object TestSettingsBinding {
    var fileName: String? = null
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [SettingsModule::class])
object TestSettingsModule {
    @Provides
    @Singleton
    fun provideSettingsDataStore(
        @ApplicationContext context: Context,
        scope: CoroutineScope,
    ): DataStore<Preferences> =
        createSettingsDataStore(
            context,
            scope,
            TestSettingsBinding.fileName ?: "settings-test-${UUID.randomUUID()}",
        )
}
