# Disconnected: technical proof of concept

A minimalist Android launcher that makes the phone a **functional device by default**: essential
apps are always available, and entertainment apps open only during a limited number of fixed-length
daily unlock sessions.

- Scope and how the brief was interpreted: [PROTOTYPE_PLAN.md](PROTOTYPE_PLAN.md)
- Feasibility and Google Play policy analysis: [docs/FEASIBILITY.md](docs/FEASIBILITY.md)

## Build

Requirements: Android Studio (Ladybug or newer), JDK 17, Android SDK 35.

1. Open this folder in Android Studio. It downloads Gradle 8.9 (from `gradle-wrapper.properties`) and
   the dependencies, and generates the wrapper.
2. Run the `app` configuration on a device or emulator (Android 8.0+, API 26).
3. Unit tests (unlock rules + classification): `./gradlew test`, or right-click `app/src/test` → Run.

> The repository has no `gradlew` scripts or `gradle-wrapper.jar`, because no Gradle install was
> available when it was written. Android Studio handles this. From a terminal with Gradle installed,
> run `gradle wrapper --gradle-version 8.9` once.

## Demo script (about 5 minutes)

1. **Onboarding**: choose 3 unlocks × 5 min → *Set as home screen* → read the disclosure →
   *Agree and turn on* → enable "Disconnected app guard" (sideloaded on Android 13+: App info → ⋮ →
   *Allow restricted settings* first) → whitelist an unclassified app.
2. **Screen 1 (Essentials)**: clock, unlock status, text list of essential apps. Phone, Messages,
   Camera, Maps and others are detected automatically, whatever the brand.
3. **Swipe → Screen 2 (Entertainment)**: apps are dimmed. Tap one → "Use an unlock?" dialog.
4. **Bypass attempt**: open YouTube from a notification, Recents or the Play Store "Open" button →
   block screen.
5. **Unlock**: 5-minute countdown. At 4:00 a "1 minute left" toast appears. At 5:00 you are removed
   from the app.
6. **Auto-detection**: install a game from Play → the home screen shows "New app detected: … →
   Entertainment · …".
7. **Anti-impulse rule**: Settings → raise unlocks → "Applies from tomorrow". Lower them → applies now.
8. **Evidence**: Settings → Enforcement log shows every detection with strategy and latency in ms.
9. **Fallback**: turn off the accessibility guard, grant Usage access + Display over apps → blocking
   still works, slower. Compare the latencies in the log.

## Architecture

```
domain/       pure Kotlin rules (unit-tested): AppClassifier, UnlockManager
data/         bundled app database, core-role detection, installed apps (live), persistence
enforcement/  EnforcementEngine (single decision point), AccessibilityService (primary),
              UsageStats service (fallback), BlockActivity, permission diagnostics
ui/           Compose: two-screen launcher, settings + diagnostics + log, onboarding
```

Key decisions:
- **Classification order:** user restriction → core phone role → bundled database → developer
  metadata → whitelist → unclassified (restricted). Every verdict shows its source.
- **Offline by construction:** no `INTERNET` permission. The database ships in the APK.
- **Policy-minimal footprint:** the accessibility service reads package names only. No
  `QUERY_ALL_PACKAGES` and no battery-exemption request.

## Known limitations (planned for the MVP)
Work profile apps, clock-forward tamper detection, protection-disabled warnings, OEM-specific
battery guides, final visual design from the client's UI concepts, localization.
