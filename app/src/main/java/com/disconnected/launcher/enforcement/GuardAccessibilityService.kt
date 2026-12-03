package com.disconnected.launcher.enforcement

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import com.disconnected.launcher.graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Primary enforcement strategy.
 *
 * Listens ONLY to TYPE_WINDOW_STATE_CHANGED (configured in accessibility_service_config.xml)
 * and only reads the package name of the window in front. It never reads screen content.
 *
 * Covers every entry point (launcher, notifications, recents, deep links, split screen,
 * another launcher, Play Store "Open") because it observes the result, not the path.
 */
class GuardAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var expiryJob: Job? = null

    /** Last launchable app (or ourselves) seen in front; ignores keyboards, system UI, dialogs. */
    private var foregroundPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        graph.accessibilityRunning.value = true
        UsageWatcherService.stop(this) // the stronger strategy takes over

        scope.launch {
            graph.unlocks.state
                .map { it.sessionEndsAt }
                .distinctUntilChanged()
                .collect { endsAt -> onSessionChanged(endsAt) }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val engine = graph.engine
        if (!engine.isTrackable(pkg)) return
        foregroundPackage = pkg
        val latency = SystemClock.uptimeMillis() - event.eventTime
        check(pkg, latency)
    }

    private fun check(pkg: String, latencyMs: Long? = null) {
        val decision = graph.engine.evaluate(pkg, Strategy.ACCESSIBILITY, latencyMs) ?: return
        if (decision.verdict == Verdict.BLOCK) Blocker.show(this, pkg)
    }

    /**
     * A session started, ended early, or expired. When it is over, whatever restricted app is
     * in front must go: the user does not get to keep scrolling past the timer.
     */
    private fun onSessionChanged(endsAt: Long?) {
        expiryJob?.cancel()
        if (endsAt == null) {
            foregroundPackage?.let { check(it) }
            return
        }
        expiryJob = scope.launch {
            val warnAt = endsAt - WARNING_MS
            if (warnAt > System.currentTimeMillis()) {
                delay(warnAt - System.currentTimeMillis())
                Toast.makeText(this@GuardAccessibilityService, "1 minute left in your unlock", Toast.LENGTH_LONG).show()
            }
            delay((endsAt - System.currentTimeMillis()).coerceAtLeast(0) + 250)
            // Expires the session; the state change re-enters onSessionChanged(null) -> check().
            graph.unlocks.refresh()
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        graph.accessibilityRunning.value = false
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val WARNING_MS = 60_000L
    }
}
