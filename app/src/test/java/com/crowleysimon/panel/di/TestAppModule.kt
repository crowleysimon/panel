package com.crowleysimon.panel.di

import com.crowleysimon.panel.notifications.HandlerScheduler
import com.crowleysimon.panel.notifications.Scheduler
import com.crowleysimon.panel.testing.MutableClock
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [AppModule::class])
object TestAppModule {
    /** The fixed assessment instant; the clock starts here on every graph build. */
    val BASE_INSTANT: Instant = Instant.parse("2026-01-01T12:00:00Z")

    /**
     * The graph's clock. It is mutable so a flow test can advance it for the
     * header's 30 s tick and for the panel's 300 ms flip debounce; [provideClock]
     * resets it to [BASE_INSTANT] on every graph build, so one test's advance
     * cannot leak into the next.
     */
    val clock = MutableClock(BASE_INSTANT, ZoneOffset.UTC)

    @Provides
    @Singleton
    fun provideClock(): Clock {
        clock.setTo(BASE_INSTANT)
        return clock
    }

    @Provides
    @Singleton
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun provideScheduler(): Scheduler = HandlerScheduler()
}
