package com.disconnected.launcher.enforcement

import com.disconnected.launcher.data.InstalledApp
import com.disconnected.launcher.data.InstalledAppsRepository
import com.disconnected.launcher.domain.UnlockManager

enum class Strategy(val label: String) {
    ACCESSIBILITY("accessibility"),
    USAGE_STATS("usage access"),
    LAUNCHER("launcher"),
}

enum class Verdict(val label: String) {
    ALLOW_ESSENTIAL("allowed · essential"),
    ALLOW_SESSION("allowed · unlock session"),
    BLOCK("blocked"),
}

data class Decision(val verdict: Verdict, val app: InstalledApp)

/**
 * The one place that decides whether an app may be in the foreground. Every strategy
 * (accessibility, usage stats, the launcher itself) asks this engine, so behaviour is identical
 * whichever detection mechanism is available on a given device.
 */
class EnforcementEngine(
    private val ownPackage: String,
    private val apps: InstalledAppsRepository,
    private val unlocks: UnlockManager,
    private val log: EnforcementLog,
) {
    /**
     * Returns null for packages we never police: ourselves, and anything that is not a
     * launchable app (system UI, keyboards, permission dialogs, ...). Blocking those would
     * break the phone.
     */
    fun decide(packageName: String): Decision? {
        if (packageName == ownPackage) return null
        val app = apps.find(packageName) ?: return null
        val verdict = when {
            !app.classification.isRestricted -> Verdict.ALLOW_ESSENTIAL
            unlocks.isSessionActive() -> Verdict.ALLOW_SESSION
            else -> Verdict.BLOCK
        }
        return Decision(verdict, app)
    }

    /** [decide] + record it in the PoC log. [latencyMs] = time from OS event to our decision. */
    fun evaluate(packageName: String, strategy: Strategy, latencyMs: Long? = null): Decision? {
        val decision = decide(packageName) ?: return null
        log.record(
            EnforcementLog.Entry(
                at = System.currentTimeMillis(),
                packageName = packageName,
                label = decision.app.label,
                verdict = decision.verdict,
                strategy = strategy,
                latencyMs = latencyMs,
            ),
        )
        return decision
    }

    /** Is this package something we track as "the app in front" (vs. an overlay/keyboard)? */
    fun isTrackable(packageName: String): Boolean =
        packageName == ownPackage || apps.find(packageName) != null
}
