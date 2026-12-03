package com.crowleysimon.panel.di

import com.crowleysimon.panel.settings.AndroidFamilyPreferencesSnapshot
import com.crowleysimon.panel.settings.FamilyPreferencesSnapshot
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class FamilyPrefsModule {
    @Binds
    @Singleton
    abstract fun bindFamilyPreferencesSnapshot(
        impl: AndroidFamilyPreferencesSnapshot,
    ): FamilyPreferencesSnapshot
}
