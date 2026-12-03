package com.disconnected.launcher

import android.app.Application
import android.content.Context
import com.disconnected.launcher.data.AppCatalog
import com.disconnected.launcher.data.InstalledAppsRepository
import com.disconnected.launcher.data.PrefsUnlockStore
import com.disconnected.launcher.data.SettingsStore
import com.disconnected.launcher.data.SystemClockSource
import com.disconnected.launcher.domain.AppClassifier
import com.disconnected.launcher.domain.UnlockManager
import com.disconnected.launcher.enforcement.EnforcementEngine
import com.disconnected.launcher.enforcement.EnforcementLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/** Manual dependency graph: small enough for a PoC, trivially replaceable by Hilt in the MVP. */
class AppGraph(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val catalog = AppCatalog.load(context)
    val settings = SettingsStore(context)
    val unlocks = UnlockManager(PrefsUnlockStore(context), SystemClockSource)
    val apps = InstalledAppsRepository(context, AppClassifier(catalog.entries), settings, scope)
    val log = EnforcementLog()
    val engine = EnforcementEngine(context.packageName, apps, unlocks, log)

    /** True while the accessibility guard is bound and running (not just "enabled" in Settings). */
    val accessibilityRunning = MutableStateFlow(false)
}

class DisconnectedApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}

val Context.graph: AppGraph get() = (applicationContext as DisconnectedApp).graph
