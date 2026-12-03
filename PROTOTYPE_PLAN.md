# Disconnected — Prototype Plan

## 1. What the job description is really asking for

Read closely, the brief describes a **product** (minimalist launcher + unlock economy) but hires for a **risk**:

> "The first milestone will be a paid technical proof of concept to validate the feasibility
> of application restrictions within the Android operating system and Google Play policies."

So the prototype must prove three things, in this order of importance:

| # | Question the client is actually asking | How the prototype answers it |
|---|---|---|
| 1 | *Can a 3rd-party app reliably stop entertainment apps from being used?* | Two working enforcement strategies (Accessibility + Usage Access fallback), a block screen, session-expiry kick-out, and an on-device **enforcement log with detection latency**. |
| 2 | *Can that ship on Google Play?* | Policy-aware design: prominent disclosure, `isAccessibilityTool=false`, no `QUERY_ALL_PACKAGES`, **no `INTERNET` permission**, FGS `specialUse` declaration, plus a written feasibility analysis ([docs/FEASIBILITY.md](docs/FEASIBILITY.md)). |
| 3 | *Does the developer understand the product?* | The launcher, unlock economy, classification pipeline, whitelist and onboarding work end-to-end, with product rules that reflect the intent ("functional by default"). |

## 2. Requirements → interpretation

| Requirement (brief) | Interpretation / product rule implemented |
|---|---|
| Custom launcher, two primary screens | `HOME` activity. **Screen 1 "Essentials"**: clock, date, unlock status, text-only list of essential apps. **Screen 2 "Entertainment"**: unlock control + restricted apps (dimmed while locked). Swipe between them; Home button returns to screen 1. |
| Daily unlocks, fixed session duration | `N` unlocks/day, each opens **all** entertainment apps for a fixed `M` minutes. No pausing, no extending, ending early does not refund. Counter resets at local midnight. |
| Restriction outside sessions | Restricted app comes to foreground → block screen ("Use an unlock" / "Go home"). When a session expires while the user is inside an app, they are removed from it. |
| Automatic classification (DB + metadata) | Pipeline, first match wins: **user restriction → core phone role (dialer, SMS, camera, settings, clock, contacts, calendar, maps, email…) → bundled database → Android `ApplicationInfo.category` metadata → user whitelist → Unclassified**. The source of each verdict is shown to the user. |
| Personal whitelist for *unclassified* essential apps | Unclassified apps are **restricted by default** (otherwise the whitelist would be pointless). Only Unclassified apps can be whitelisted — an app the system classified as entertainment cannot be whitelisted, which closes the obvious loophole. Users may always make things *stricter* (restrict an essential app). |
| Automatic detection of installed apps | `LauncherApps.Callback` → install / uninstall / update re-classifies instantly; launcher shows "New app detected: X → Entertainment". |
| Minimalist UI + onboarding | Black/white, text-only, no icons, no badges. Onboarding: concept → budget → set as Home → prominent disclosure + enable guard → review unclassified apps. |
| Reliable offline | All logic and data are on-device; the app does not even request `INTERNET`. Session timing survives process death; clock-rollback detection ends a session. |

**Anti-self-sabotage rule (product insight):** changing the budget to be *stricter* applies immediately;
making it *looser* only applies from tomorrow. A wellbeing app whose limits can be raised in the
moment of temptation does not work.

## 3. Prototype scope

### In scope (built)
1. Launcher with 2 screens, Home-button handling, back-button handling.
2. Unlock engine (pure Kotlin, unit-tested): daily budget, fixed sessions, midnight reset, persisted, clock-rollback guard, deferred loosening.
3. Classification engine (pure Kotlin, unit-tested) + bundled catalog (`assets/app_catalog.json`, supports `com.vendor.*` prefixes) + metadata + system-role detection.
4. Installed-app repository with live install/uninstall detection.
5. Enforcement:
   - **Primary**: `AccessibilityService` listening to `TYPE_WINDOW_STATE_CHANGED` only (no screen content read).
   - **Fallback**: foreground service polling `UsageStatsManager` (needs Usage Access + "display over other apps").
   - **Defense in depth**: launcher itself refuses to open locked apps without an unlock.
   - Session-expiry timer that ejects the user from the current app, with a 1-minute warning.
6. Block screen.
7. Settings: budget, app classification list with whitelist / restrict controls, protection status diagnostics, **enforcement log** (app, verdict, strategy, detection latency in ms).
8. Onboarding incl. Google-Play-style prominent disclosure and Android 13+ "restricted settings" guidance.
9. Documentation: feasibility & Play policy analysis, bypass matrix, manual test script.

### Out of scope (MVP phase, intentionally)
Work profiles / multiple users, tablets & landscape polish, localization, catalog updates over the
network, analytics, backup/restore, uninstall protection (Device Admin), widgets, notification
filtering, final visual design from the client's UI concepts.

## 4. Architecture

```
app/src/main/java/com/disconnected/launcher/
├── DisconnectedApp.kt / AppGraph.kt   Application + manual DI graph
├── domain/        (pure Kotlin, JVM-unit-tested, no Android imports)
│   ├── Classification.kt   AppCategory, ClassificationSource, AppSignals, AppClassifier
│   └── Unlock.kt           UnlockConfig, UnlockState, UnlockManager, Clock, UnlockStore
├── data/
│   ├── AppCatalog.kt               bundled JSON database loader
│   ├── EssentialRoles.kt           detects dialer/SMS/camera/... packages via intents
│   ├── InstalledAppsRepository.kt  LauncherApps scan + live callback
│   ├── SettingsStore.kt            whitelist, restrictions, onboarding flag
│   └── PrefsUnlockStore.kt         persistence for the unlock engine
├── enforcement/
│   ├── EnforcementEngine.kt        package → verdict (single source of truth)
│   ├── EnforcementLog.kt           in-memory PoC log with latency
│   ├── GuardAccessibilityService.kt primary strategy + expiry timer
│   ├── UsageWatcherService.kt      fallback strategy
│   ├── Blocker.kt                  launches block screen (debounced)
│   ├── BlockActivity.kt
│   └── Protection.kt               permission/role status + settings intents
└── ui/  MainActivity, theme, launcher (2 screens), onboarding, settings
```

## 5. Implementation order
1. Gradle project skeleton (AGP 8.7, Kotlin 2.0, Compose, minSdk 26, target 35).
2. Domain: classifier + unlock engine + unit tests.
3. Data layer: catalog, roles, repository, stores.
4. Enforcement: engine, accessibility service, fallback service, block screen.
5. UI: launcher screens, settings/diagnostics, onboarding.
6. Docs: feasibility report, README with build + demo script.

## 6. Open questions for the client
1. **Browsers**: essential (default here) or restricted? A browser reaches YouTube/Instagram web.
2. **Music / podcasts**: entertainment (default here) or essential for commuting?
3. Can unlocks be used *per app* instead of *all apps* for the session? (Here: all apps.)
4. Unused unlocks: roll over or not? (Here: no.)
5. What happens on day 1 if the user skips the Accessibility step — soft mode (launcher-only gating) or hard stop?
6. Should disabling protection (Accessibility off / other launcher) have a cooldown or confirmation?
