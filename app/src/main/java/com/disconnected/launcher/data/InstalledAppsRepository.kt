package com.disconnected.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import com.disconnected.launcher.domain.AppClassifier
import com.disconnected.launcher.domain.AppSignals
import com.disconnected.launcher.domain.Classification
import com.disconnected.launcher.domain.MetadataCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class InstalledApp(
    val packageName: String,
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    /** Effective verdict, including the user's whitelist / restrictions. */
    val classification: Classification,
    /** Verdict from the system alone; decides which user controls are offered. */
    val baseClassification: Classification,
)

/** A freshly installed app, surfaced once on the home screen. */
data class DetectedApp(val label: String, val classification: Classification)

/**
 * Single source of truth for "what is installed and what is it".
 * Uses [LauncherApps] (works with Android 11+ package visibility through a `<queries>` entry,
 * no QUERY_ALL_PACKAGES) and re-classifies instantly when apps are installed, removed or updated.
 */
class InstalledAppsRepository(
    private val context: Context,
    private val classifier: AppClassifier,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
) {
    private data class RawApp(
        val label: String,
        val component: ComponentName,
        val user: UserHandle,
        val signals: AppSignals,
    )

    private val launcherApps = context.getSystemService(LauncherApps::class.java)

    @Volatile
    private var raw: Map<String, RawApp> = emptyMap()

    @Volatile
    private var loaded = false

    private val rawFlow = MutableStateFlow<Map<String, RawApp>>(emptyMap())

    private val _apps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val apps: StateFlow<List<InstalledApp>> = _apps.asStateFlow()

    private val _lastDetected = MutableStateFlow<DetectedApp?>(null)
    val lastDetected: StateFlow<DetectedApp?> = _lastDetected.asStateFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = reload(newPackage = packageName)
        override fun onPackageRemoved(packageName: String, user: UserHandle) = reload()
        override fun onPackageChanged(packageName: String, user: UserHandle) = reload()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = reload()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = reload()
    }

    init {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        scope.launch {
            combine(rawFlow, settings.whitelist, settings.restricted) { rawApps, whitelist, restricted ->
                rawApps.values
                    .map { build(it, whitelist, restricted) }
                    .sortedBy { it.label.lowercase() }
            }.collect { _apps.value = it }
        }
        reload()
    }

    /** Synchronous lookup used by the enforcement path; always reflects the latest user settings. */
    fun find(packageName: String): InstalledApp? {
        ensureLoaded()
        val app = raw[packageName] ?: return null
        return build(app, settings.whitelist.value, settings.restricted.value)
    }

    fun launch(app: InstalledApp): Boolean = runCatching {
        launcherApps.startMainActivity(app.component, app.user, null, null)
    }.onFailure { reload() }.isSuccess

    fun dismissDetected() {
        _lastDetected.value = null
    }

    fun reload(newPackage: String? = null) {
        scope.launch {
            scanNow()
            if (newPackage != null) {
                find(newPackage)?.let { _lastDetected.value = DetectedApp(it.label, it.classification) }
            }
        }
    }

    private fun ensureLoaded() {
        if (!loaded) synchronized(this) { if (!loaded) scanNow() }
    }

    @Synchronized
    private fun scanNow() {
        val roles = EssentialRoles.resolve(context)
        val scanned = launcherApps.getActivityList(null, Process.myUserHandle())
            .asSequence()
            .filter { it.applicationInfo.packageName != context.packageName }
            .distinctBy { it.applicationInfo.packageName }
            .associate { info ->
                val pkg = info.applicationInfo.packageName
                pkg to RawApp(
                    label = info.label.toString(),
                    component = info.componentName,
                    user = info.user,
                    signals = AppSignals(pkg, metadataOf(info.applicationInfo), holdsEssentialRole = pkg in roles),
                )
            }
        raw = scanned
        loaded = true
        rawFlow.value = scanned
    }

    private fun build(app: RawApp, whitelist: Set<String>, restricted: Set<String>) = InstalledApp(
        packageName = app.signals.packageName,
        label = app.label,
        component = app.component,
        user = app.user,
        classification = classifier.classify(app.signals, whitelist, restricted),
        baseClassification = classifier.classify(app.signals),
    )

    @Suppress("DEPRECATION")
    private fun metadataOf(info: ApplicationInfo): MetadataCategory {
        if (info.flags and ApplicationInfo.FLAG_IS_GAME != 0) return MetadataCategory.GAME
        return when (info.category) {
            ApplicationInfo.CATEGORY_GAME -> MetadataCategory.GAME
            ApplicationInfo.CATEGORY_AUDIO -> MetadataCategory.AUDIO
            ApplicationInfo.CATEGORY_VIDEO -> MetadataCategory.VIDEO
            ApplicationInfo.CATEGORY_IMAGE -> MetadataCategory.IMAGE
            ApplicationInfo.CATEGORY_SOCIAL -> MetadataCategory.SOCIAL
            ApplicationInfo.CATEGORY_NEWS -> MetadataCategory.NEWS
            ApplicationInfo.CATEGORY_MAPS -> MetadataCategory.MAPS
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> MetadataCategory.PRODUCTIVITY
            ApplicationInfo.CATEGORY_ACCESSIBILITY -> MetadataCategory.ACCESSIBILITY
            else -> MetadataCategory.UNDEFINED
        }
    }
}
