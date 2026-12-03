package com.disconnected.launcher.enforcement

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.disconnected.launcher.R
import com.disconnected.launcher.graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Fallback enforcement strategy for users who decline the accessibility service.
 *
 * Polls UsageStatsManager for the last "activity resumed" event. Weaker than accessibility:
 * - up to [POLL_MS] detection delay (the restricted app is visible briefly);
 * - needs "display over other apps" to start the block screen from the background (Android 10+);
 * - a persistent notification is mandatory for a foreground service;
 * - aggressive OEM battery managers may kill it.
 * Its measured latency is recorded in the enforcement log so the two strategies can be compared.
 */
class UsageWatcherService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastQueryAt = 0L
    private var foreground: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            },
        )
        lastQueryAt = System.currentTimeMillis() - 10_000
        scope.launch {
            while (isActive) {
                if (graph.accessibilityRunning.value || !Protection.hasUsageAccess(this@UsageWatcherService)) {
                    stopSelf()
                    break
                }
                tick()
                delay(POLL_MS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private fun tick() {
        var latency: Long? = null
        latestResumedPackage()?.let { (pkg, at) ->
            if (graph.engine.isTrackable(pkg)) {
                foreground = pkg
                // Detection latency = OS event timestamp -> this poll.
                latency = (System.currentTimeMillis() - at).coerceAtLeast(0)
            }
        }
        val pkg = foreground ?: return
        // Re-evaluated every tick, so session expiry is enforced without a separate timer.
        val decision = graph.engine.evaluate(pkg, Strategy.USAGE_STATS, latency) ?: return
        if (decision.verdict == Verdict.BLOCK) {
            if (Protection.canDrawOverlays(this)) {
                Blocker.show(this, pkg)
            }
            // Without the overlay permission Android 10+ silently refuses background activity
            // starts. The log still shows the detection, which is the point of the PoC.
        }
    }

    @Suppress("DEPRECATION")
    private fun latestResumedPackage(): Pair<String, Long>? {
        val usm = getSystemService(UsageStatsManager::class.java) ?: return null
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(lastQueryAt, now)
        lastQueryAt = now
        val resumedType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            UsageEvents.Event.ACTIVITY_RESUMED
        } else {
            UsageEvents.Event.MOVE_TO_FOREGROUND
        }
        var latest: Pair<String, Long>? = null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == resumedType) latest = event.packageName to event.timeStamp
        }
        return latest
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.fallback_channel), NotificationManager.IMPORTANCE_MIN),
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.fallback_notification))
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "protection"
        private const val NOTIFICATION_ID = 1
        private const val POLL_MS = 700L

        /** Starts the fallback only when it is needed and possible. Call from a foreground UI. */
        fun startIfNeeded(context: Context) {
            if (Protection.isAccessibilityEnabled(context)) return
            if (!Protection.hasUsageAccess(context)) return
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, UsageWatcherService::class.java))
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, UsageWatcherService::class.java))
        }
    }
}
