package com.crowleysimon.panel.di

import com.crowleysimon.panel.media.AndroidMediaSessionSource
import com.crowleysimon.panel.media.MediaSessionSource
import com.crowleysimon.panel.notifications.ListenerNotifOps
import com.crowleysimon.panel.notifications.NotifOps
import com.crowleysimon.panel.settings.AndroidAudioOps
import com.crowleysimon.panel.settings.AndroidDndOps
import com.crowleysimon.panel.settings.AndroidJumpOps
import com.crowleysimon.panel.settings.AndroidSystemSettingsOps
import com.crowleysimon.panel.settings.AndroidTorchOps
import com.crowleysimon.panel.settings.AudioOps
import com.crowleysimon.panel.settings.DndOps
import com.crowleysimon.panel.settings.JumpOps
import com.crowleysimon.panel.settings.SystemSettingsOps
import com.crowleysimon.panel.settings.TorchOps
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class OpsBindings {
    @Binds
    @Singleton
    abstract fun bindAudioOps(impl: AndroidAudioOps): AudioOps

    @Binds
    @Singleton
    abstract fun bindSystemSettingsOps(impl: AndroidSystemSettingsOps): SystemSettingsOps

    @Binds
    @Singleton
    abstract fun bindTorchOps(impl: AndroidTorchOps): TorchOps

    @Binds
    @Singleton
    abstract fun bindDndOps(impl: AndroidDndOps): DndOps

    @Binds
    @Singleton
    abstract fun bindJumpOps(impl: AndroidJumpOps): JumpOps

    @Binds
    @Singleton
    abstract fun bindNotifOps(impl: ListenerNotifOps): NotifOps

    @Binds
    @Singleton
    abstract fun bindMediaSessionSource(impl: AndroidMediaSessionSource): MediaSessionSource
}
