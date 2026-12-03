package com.crowleysimon.panel

import android.app.Application
import android.content.pm.ApplicationInfo
import com.crowleysimon.panel.settings.SettingsStore
import dagger.hilt.android.HiltAndroidApp
import io.sentry.android.core.SentryAndroid
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class PanelApp : Application() {

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        // Ahead of super.onCreate(), which is where Hilt injects: if the DI
        // graph blows up at startup we still want that crash. Release builds
        // only, so day to day debugging never spends the error quota.
        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebuggable) {
            SentryAndroid.init(this) { options ->
                // App start is measured as a span on the first transaction, so
                // tracing has to be on for it. That is all it is here for: the
                // Gradle plugin's bytecode instrumentation is disabled, so no
                // database, file I/O, OkHttp or Compose spans come with it.
                options.tracesSampleRate = 1.0

                // Crash, ANR and app-start only - no session envelopes. Session
                // tracking is on by default and reports every launch as a session
                // (release health), which is quota and telemetry this app doesn't
                // need. Cost: Sentry's ANR rate card is derived from sessions.
                options.isEnableAutoSessionTracking = false
            }
        }
        super.onCreate()
        applicationScope.launch {
            settingsStore.syncFamilySnapshot()
        }
    }
}
