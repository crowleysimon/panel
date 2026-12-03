package com.crowleysimon.panel.di

import android.content.Context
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
import com.crowleysimon.panel.testing.FakeAudioOps
import com.crowleysimon.panel.testing.FakeDndOps
import com.crowleysimon.panel.testing.FakeMediaSessionSource
import com.crowleysimon.panel.testing.FakeNotifOps
import com.crowleysimon.panel.testing.FakeSystemSettingsOps
import com.crowleysimon.panel.testing.FakeTorchOps
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton

/**
 * Which [NotifOps] the graph gets. `useListener` swaps the fake for the real
 * [ListenerNotifOps], which reaches the bound `NotificationListener` at call
 * time — the only way to test what a dismissal does while the system service is
 * (or is not) connected. Set it in an instance initialiser: Dagger resolves the
 * binding when the compose rule launches the activity, which is before `@Before`.
 */
object TestNotifOps {
    var useListener: Boolean = false
}

/**
 * Which platform ops the graph gets. `useProduction` binds the production
 * `Android*Ops` (over Robolectric shadows) instead of the fakes, so a test can
 * assert the *platform* write rather than the fake's field — the move the
 * coverage pass exists for. Set it in an instance initialiser, for the same
 * reason as [TestNotifOps]; tests that turn it on must turn it off in `@After`
 * so the next class can rely on the fake default.
 */
object TestOpsBinding {
    var useProduction: Boolean = false
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [OpsBindings::class])
object TestOpsModule {
    @Provides
    @Singleton
    fun provideAudio(@ApplicationContext context: Context): AudioOps =
        if (TestOpsBinding.useProduction) AndroidAudioOps(context) else FakeAudioOps()

    @Provides
    @Singleton
    fun provideSystem(@ApplicationContext context: Context): SystemSettingsOps =
        if (TestOpsBinding.useProduction) {
            AndroidSystemSettingsOps(context)
        } else {
            FakeSystemSettingsOps()
        }

    @Provides
    @Singleton
    fun provideTorch(@ApplicationContext context: Context): TorchOps =
        if (TestOpsBinding.useProduction) AndroidTorchOps(context) else FakeTorchOps()

    @Provides
    @Singleton
    fun provideDnd(@ApplicationContext context: Context): DndOps =
        if (TestOpsBinding.useProduction) AndroidDndOps(context) else FakeDndOps()

    @Provides
    @Singleton
    fun provideNotifOps(): NotifOps =
        if (TestNotifOps.useListener) {
            ListenerNotifOps()
        } else {
            FakeNotifOps()
        }

    /** Real jumps so the flow test can observe the started Intent via the shadow. */
    @Provides @Singleton fun provideJumps(@ApplicationContext context: Context): JumpOps =
        AndroidJumpOps(context)

    @Provides
    @Singleton
    fun provideMediaSessionSource(): MediaSessionSource = FakeMediaSessionSource()
}
