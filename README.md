<div align="center">

# Panel

Notification & quick-settings drawer summoned by a hardware shortcut key.

[![CI](https://github.com/crowleysimon/panel/actions/workflows/ci.yml/badge.svg)](https://github.com/crowleysimon/panel/actions/workflows/ci.yml)
![Android 14+](https://img.shields.io/badge/Android-14%2B-3DDC84?logo=android&logoColor=white)
![Kotlin · Jetpack Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
[![License: Apache 2.0](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)

</div>

<p align="center"><img src="docs/screenshots/quick-settings-light.png" width="240" alt="Panel Quick settings in light theme" />&nbsp;&nbsp;<img src="docs/screenshots/quick-settings-dark.png" width="240" alt="Panel Quick settings in dark theme" /></p>

Panel gives compact Android keypad phones (such as the Doov R77 Pro and Qin F25) a clean two-page notification and quick-settings drawer bound to your phone's mapped shortcut button. Summon notifications on one press — with active **Now playing** media controls and `←` dismiss with a 5-second undo — and press again (or hit Call) for nine numbered quick-settings toggles and sliders. Touch and swipe still work whenever you want them, while every control is 100% usable with the physical keypad alone.

## Highlights

- **Notifications** — browse, open, and dismiss notifications (swipe, long-press, or `←`) with a 5-second in-row undo and truth-refresh against the system `NotificationManager`, plus active **Now playing** media session controls.
- **Quick settings** — nine numbered controls (brightness, auto-rotate, flashlight, ring/vibrate/silent profile, Do Not Disturb, and media/call/notification/alarm volume streams) with full D-pad and touch support.
- **Hardware shortcut & onboarding** — summon Panel with the phone's mapped shortcut button (notifications on one press, quick settings on the next), with first-run **Panel setup** for the four required grants and shortcut button learning.
- **Settings & shared family preferences** — theme mode (`System`, `Light`, `Dark`) and hint-bar style (`Full`, `Compact`, `Off`) stored locally and exposed read-only to sibling apps via `content://com.crowleysimon.panel.familyprefs/prefs`, alongside system settings jumps (Wi-Fi, Bluetooth, Airplane mode, Battery saver).

## Keypad controls

| Context | Key | Action |
|---|---|---|
| Global | `Call` | Flip between Notifications and Quick settings |
| Global | `#` | Open or close Settings |
| Global | `1`–`9` | Jump to numbered rows |
| Global | `*` | Unassigned |
| Notifications | `Up` / `Down` | Move between notifications (wraps) |
| Notifications | `OK` | Open focused notification (or undo pending dismissal) |
| Notifications | `←` | Dismiss focused notification (5-second in-row undo) |
| Quick settings & Settings | `Up` / `Down` | Move between rows (wraps) |
| Quick settings & Settings | `←` / `→` | Adjust brightness, volume streams, profile, or toggle switches |
| Quick settings & Settings | `OK` | Toggle switches or activate system settings jumps |

## Privacy & permissions

- **No accounts, no analytics, no tracking, and no outbound network requests of its own** (`android:usesCleartextTraffic="false"` and `android:allowBackup="false"` in `app/src/main/AndroidManifest.xml`).
- **Manifest permissions.** `app/src/main/AndroidManifest.xml` declares no `INTERNET` permission (`WRITE_SETTINGS`, `MODIFY_AUDIO_SETTINGS`, and `ACCESS_NOTIFICATION_POLICY` only, plus `<queries>` for launcher apps so notifications display app names and icons). `sentry-android` merges `INTERNET` into the final APK manifest for optional release crash reporting.
- **Four one-time system grants.** Walked through by the in-app **Panel setup** screen: Notification access, Do Not Disturb access, Modify system settings, and Accessibility (button capture).
- **Local-only access.** Notification access (`NotificationListener`) reads notifications and media sessions locally only; the accessibility service (`KeyInterceptor`) filters only the single configured hardware key and declares `canRetrieveWindowContent="false"` so it can never read screen content.
- **Optional release crash reporting.** Release builds support optional Sentry crash, ANR, and app-start reporting configured via gitignored `local.properties` (`sentry.dsn`), disabled by default when left empty (and skipped in debug builds; session tracking and bytecode tracing instrumentation are disabled).

## Building from source

Requires JDK 21 and Android SDK (`minSdk` 34, `compileSdk` 37.1, `targetSdk` 37).

Clone [`crowleysimon/family-ui`](https://github.com/crowleysimon/family-ui) next to this repository (`../family-ui`), or pass `-PfamilyUiDir=/path/to/family-ui` / set `FAMILY_UI_DIR`:

```sh
git clone https://github.com/crowleysimon/family-ui.git
git clone https://github.com/crowleysimon/panel.git
cd panel
```

Create a gitignored `local.properties` with `sdk.dir=/path/to/Android/Sdk` if `ANDROID_HOME` is not set. To enable release APK signing, copy `keystore.properties.example` to `keystore.properties` (gitignored) and point it at your keystore; without `keystore.properties`, release builds are left unsigned.

Run Android Lint and Robolectric unit tests as **separate** Gradle invocations (co-running K2 FIR lint analysis with test sources can intermittently crash):

```sh
./gradlew :app:lintDebug --console=plain
./gradlew :app:testDebugUnitTest --console=plain
./gradlew :app:assembleDebug --console=plain
./gradlew :benchmark:assemble --console=plain
```

Baseline and startup profiles are stored under `app/src/main/generated/baselineProfiles/` and exercised via `:benchmark`.

## Project layout

```text
app/src/main/java/com/crowleysimon/panel/
├── PanelApp.kt         Application entry point and release-only Sentry init
├── di/                 Hilt bindings (and Robolectric test replacements in src/test)
├── key/                KeyInterceptor accessibility service, key decision, learning state
├── media/              Active MediaSession reader and playback controls
├── notifications/      NotificationListener, repository, dismiss/undo coordinator
├── panel/              PanelActivity and per-screen key handling
├── settings/           DataStore store, platform ops, permission checker, FamilyPreferencesProvider
├── setup/              Onboarding/grant flow state and logic
├── state/              PanelStateMachine session reducer
└── ui/                 PanelRoot, navigation, Cool Graphite theme, and screen composables
benchmark/              Macrobenchmark and baseline profile generator
```

## Part of the keypad suite

Built for compact Android keypad phones (such as the Doov R77 Pro and Qin F25) — touch still works when you want it, but every screen is designed to be 100% usable with the physical keypad alone. All twelve apps share [`family-ui`](https://github.com/crowleysimon/family-ui):

- [Browser](https://github.com/crowleysimon/browser) — WebView browser with host ad-blocking & reader mode
- [Clock](https://github.com/crowleysimon/clock) — Alarms, timers, and stopwatch
- [Contacts](https://github.com/crowleysimon/contacts) — System address book with T9 search
- [Files](https://github.com/crowleysimon/files) — Local file manager and document picker
- [Gallery](https://github.com/crowleysimon/gallery) — Local photo and video gallery
- [Games](https://github.com/crowleysimon/games) — Offline keypad games shelf (Sudoku, 2048)
- [Launcher](https://github.com/crowleysimon/launcher) — 9-slot home screen launcher
- [Notes](https://github.com/crowleysimon/notes) — Voice-first local notes and checklists
- [Panel](https://github.com/crowleysimon/panel) — Notification & quick-settings panel
- [Podcasts](https://github.com/crowleysimon/podcasts) — Offline-capable podcast player
- [RSS](https://github.com/crowleysimon/rss) — Local RSS/Atom feed reader
- [Weather](https://github.com/crowleysimon/weather) — Local-first forecasts and radar

## License

Licensed under the [Apache License 2.0](LICENSE).

- [CONTRIBUTING.md](CONTRIBUTING.md)
- [SECURITY.md](SECURITY.md)
- [THIRD_PARTY.md](THIRD_PARTY.md)
