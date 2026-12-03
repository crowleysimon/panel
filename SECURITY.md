# Security policy

## Supported versions

Fixes are applied to the `main` branch. There are no maintained release branches.

## Reporting a vulnerability

Please report security issues privately through GitHub's
[security advisories](../../security/advisories/new) for this repository rather than
opening a public issue. Include the app version, device and Android version, and steps
to reproduce.

## Scope

Panel is local-first with no accounts, no analytics, and no outbound network requests of
its own (`android:allowBackup="false"`, `android:usesCleartextTraffic="false"`).
`app/src/main/AndroidManifest.xml` declares `WRITE_SETTINGS`, `MODIFY_AUDIO_SETTINGS`,
and `ACCESS_NOTIFICATION_POLICY` (plus `<queries>` for `MAIN`/`LAUNCHER` packages to
resolve notification app names and icons) and declares no `INTERNET` permission, though
`sentry-android` merges `INTERNET` into the final APK manifest.

Areas worth scrutinising include:

- **Notification listener (`NotificationListener`)**: holds
  `BIND_NOTIFICATION_LISTENER_SERVICE` to read active notifications and media sessions
  locally; nothing is transmitted or persisted externally.
- **Accessibility service (`KeyInterceptor`)**: holds `BIND_ACCESSIBILITY_SERVICE` to
  filter only the single configured shortcut key-code and declares
  `canRetrieveWindowContent="false"`, so it can never inspect screen content.
- **Configured shortcut key-code (DataStore)**: stored locally; an invalid or hijacked
  key-code could intercept an unintended hardware button.
- **Cross-app preferences provider (`FamilyPreferencesProvider`)**: exported read-only
  `ContentProvider` at `content://com.crowleysimon.panel.familyprefs/prefs` exposing
  only `theme_mode` and `hint_bar_style` (`insert`, `update`, and `delete` throw
  `UnsupportedOperationException`).
- **Notification taps & settings jumps**: forwarded through system `PendingIntent`
  objects or standard `android.provider.Settings` actions as the user.
- **Optional release crash reporting (`sentry-android-gradle`)**: release builds only
  (skipped when `FLAG_DEBUGGABLE` is set), crash/ANR/app-start timing only
  (`isEnableAutoSessionTracking = false`, bytecode tracing instrumentation disabled).
  `sentry.dsn` and mapping upload credentials (`sentry.org`, `sentry.authToken`) are
  read from gitignored `local.properties` or Gradle properties and never committed; an
  empty `sentry.dsn` leaves Sentry disabled.
