# Feasibility: restricting apps on Android, within Google Play policy

**Conclusion:** feasible, with one real risk: **Google Play's review of the Accessibility API
declaration**. The architecture limits that risk with a second, lower-risk enforcement strategy
behind the same engine.

## 1. How can a third-party app restrict other apps?

| Approach | Covers all entry points? | Latency | User setup | Play policy risk | Verdict |
|---|---|---|---|---|---|
| **Launcher-only gating** (hide/lock in our home screen) | ❌ Bypassed via notifications, recents, Play Store "Open", links, assistant, widgets | — | Set as Home | None | Necessary but **not sufficient**. Kept as defense in depth. |
| **AccessibilityService** (window-state events) | ✅ Observes the result, not the path | Expected well under 1 s (to be measured with the in-app log) | 1 toggle (+ "restricted settings" if sideloaded on 13+) | **Medium**: needs Permissions Declaration + prominent disclosure | **Primary strategy** |
| **UsageStatsManager polling** + overlay | ✅ (after the fact) | 0.5–1 s; app is briefly visible | 2 special permissions | Low (Usage Access is not policy-restricted; FGS `specialUse` needs a declaration) | **Fallback strategy** |
| Device Owner / `DevicePolicyManager.setPackagesSuspended` | ✅ True OS-level suspension | 0 | Factory reset + QR/ADB provisioning | Low, but not consumer-friendly | Not viable for a consumer launcher |
| `PackageManager.setPackagesSuspended` | ✅ | 0 | — | — | System/privileged apps only. Not available |
| Local VPN (network blocking) | ❌ Offline content still works | — | VPN consent | `VpnService` policy is strict | Wrong tool |

Every strategy calls one `EnforcementEngine.decide()`, so behaviour is identical whichever one runs.

## 2. Google Play policy checklist

| Topic | Requirement | How the prototype complies |
|---|---|---|
| **AccessibilityService API** | Apps that are not accessibility tools must set `isAccessibilityTool="false"`, complete the Permissions Declaration Form in Play Console, show a **prominent in-app disclosure** and get **affirmative consent** before directing the user to enable it. The usage must be part of core functionality. | `accessibility_service_config.xml` sets `isAccessibilityTool="false"`, listens to `typeWindowStateChanged` only and sets `canRetrieveWindowContent="false"`. The onboarding "Turn on the app guard" screen is the disclosure plus an "Agree and turn on" button. |
| Data handling | Disclose what data is collected/shared (Data safety form). | Only package names, in memory, never transmitted. **No `INTERNET` permission**, so this can be shown, not just claimed. |
| `QUERY_ALL_PACKAGES` | Restricted; needs justification. | **Not used.** `<queries>` for `MAIN/LAUNCHER` plus role intents is enough for a launcher. |
| Foreground service types (Android 14+) | `specialUse` requires a subtype property + Play Console declaration. | Declared with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`. Only the fallback uses it. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Restricted to specific use cases. | **Not used.** We link to the battery optimization *list* settings screen instead. |
| `SYSTEM_ALERT_WINDOW` | Allowed, user-granted. | Fallback only, for the background-activity-start exemption. |
| Device Admin to prevent uninstall | Discouraged / scrutinized. | Not used. |

**Action before the MVP:** re-read the current *Use of the AccessibilityService API* policy and
submit the declaration on an internal/closed testing track **early**, so the PoC tests the review
itself, not just the code. Policy text changes; the review outcome is the one thing code cannot
prove.

## 3. Bypass matrix (accessibility strategy)

| Bypass attempt | Result |
|---|---|
| Open from notification / recents / deep link / Play Store / split-screen | Blocked: window-state event fires regardless of entry point |
| Stay inside the app when the session expires | Expiry timer re-checks the foreground app and shows the block screen; 1-minute warning toast |
| Change system clock backwards to extend a session | Session ends (`clockWentBack` rule) |
| Change system clock forward to get a new day | **Possible.** MVP: use `elapsedRealtime` + boot count to detect jumps, or penalise them |
| Raise the budget in a weak moment | Looser budgets only apply from tomorrow |
| Whitelist Instagram | Not possible: only *unclassified* apps can be whitelisted |
| Install a different launcher | The guard still blocks. Changing launcher is a deliberate act |
| Disable the accessibility service | **Possible** (Android guarantees users this). MVP: detect it, show a persistent home-screen warning, optionally a cooldown screen before it can be done |
| Uninstall Disconnected | **Possible.** Out of scope by design (no Device Admin) |
| Web version in a browser | **Possible** if browsers are essential. Open product question |

## 4. Platform and OEM risks

- **Android 13+ "restricted settings"**: sideloaded APKs cannot enable Accessibility until the user
  allows it in App info. Play-installed apps are not affected. Onboarding explains this.
- **OEM battery killers** (Xiaomi, Huawei, OnePlus, Samsung "deep sleep"): accessibility services are
  rarely killed, but the fallback FGS can be. Diagnostics show the battery status. MVP: per-OEM guide
  (dontkillmyapp.com patterns).
- **Android 15 edge-to-edge** (target 35): handled with `safeDrawing` insets.
- **Work profile / private space apps**: not enumerated in the PoC (`myUserHandle()` only). MVP item.

## 5. What the PoC measures on real devices

Open Settings → **Enforcement log** after using the phone. Every entry shows app, verdict, strategy
and **detection latency (ms)**. Recommended matrix: Pixel (stock 14/15), Samsung One UI, Xiaomi
HyperOS, each with accessibility on, then with accessibility off and the usage fallback.
