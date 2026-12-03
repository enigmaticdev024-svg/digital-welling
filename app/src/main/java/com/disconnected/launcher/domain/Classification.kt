package com.disconnected.launcher.domain

/** What Disconnected thinks an app is. Only [ESSENTIAL] apps are usable outside an unlock session. */
enum class AppCategory { ESSENTIAL, ENTERTAINMENT, UNCLASSIFIED }

/** Why an app got its category. Shown to the user so the decision is never a black box. */
enum class ClassificationSource(val label: String) {
    USER_RESTRICTED("Restricted by you"),
    SYSTEM_ROLE("Core phone function"),
    CATALOG("Disconnected app database"),
    METADATA("App category declared by developer"),
    USER_WHITELIST("Your whitelist"),
    NONE("Not classified"),
}

data class Classification(val category: AppCategory, val source: ClassificationSource) {
    /** Unclassified apps are restricted by default: the device is functional, not permissive. */
    val isRestricted: Boolean get() = category != AppCategory.ESSENTIAL
}

/** Platform-independent mirror of `ApplicationInfo.CATEGORY_*` (developer-declared metadata). */
enum class MetadataCategory { GAME, AUDIO, VIDEO, IMAGE, SOCIAL, NEWS, MAPS, PRODUCTIVITY, ACCESSIBILITY, UNDEFINED }

/** Everything the classifier needs to know about one installed app. */
data class AppSignals(
    val packageName: String,
    val metadataCategory: MetadataCategory,
    /** True if the app is the device's dialer, SMS app, camera, settings, clock, contacts, ... */
    val holdsEssentialRole: Boolean,
)

/**
 * Classification pipeline. The first rule that matches wins:
 *
 * 1. the user explicitly restricted the app (users may always be stricter);
 * 2. the app fulfils a core phone role (dialer, SMS, camera, ...);
 * 3. the bundled app database (exact package or `vendor.prefix.*`);
 * 4. developer-declared metadata (`android:appCategory`, games flag);
 * 5. the user's whitelist, which therefore only affects apps nothing above could classify;
 * 6. otherwise UNCLASSIFIED (restricted).
 */
class AppClassifier(catalog: Map<String, AppCategory>) {

    private val exact: Map<String, AppCategory> = catalog.filterKeys { !it.endsWith(".*") }

    /** Prefix rules, longest first so the most specific prefix wins. */
    private val prefixes: List<Pair<String, AppCategory>> = catalog
        .filterKeys { it.endsWith(".*") }
        .map { (key, value) -> key.removeSuffix("*") to value }
        .sortedByDescending { it.first.length }

    fun classify(
        signals: AppSignals,
        whitelist: Set<String> = emptySet(),
        userRestricted: Set<String> = emptySet(),
    ): Classification {
        val pkg = signals.packageName
        if (pkg in userRestricted) return Classification(AppCategory.ENTERTAINMENT, ClassificationSource.USER_RESTRICTED)
        if (signals.holdsEssentialRole) return Classification(AppCategory.ESSENTIAL, ClassificationSource.SYSTEM_ROLE)
        lookupCatalog(pkg)?.let { return Classification(it, ClassificationSource.CATALOG) }
        metadataVerdict(signals.metadataCategory)?.let { return Classification(it, ClassificationSource.METADATA) }
        if (pkg in whitelist) return Classification(AppCategory.ESSENTIAL, ClassificationSource.USER_WHITELIST)
        return Classification(AppCategory.UNCLASSIFIED, ClassificationSource.NONE)
    }

    fun lookupCatalog(pkg: String): AppCategory? =
        exact[pkg] ?: prefixes.firstOrNull { pkg.startsWith(it.first) }?.second

    companion object {
        /**
         * Metadata mapping. Deliberately conservative: IMAGE (photo editors, scanners) stays
         * unclassified. NEWS and AUDIO count as entertainment because they are endless feeds.
         */
        fun metadataVerdict(category: MetadataCategory): AppCategory? = when (category) {
            MetadataCategory.GAME,
            MetadataCategory.VIDEO,
            MetadataCategory.SOCIAL,
            MetadataCategory.AUDIO,
            MetadataCategory.NEWS -> AppCategory.ENTERTAINMENT

            MetadataCategory.MAPS,
            MetadataCategory.PRODUCTIVITY,
            MetadataCategory.ACCESSIBILITY -> AppCategory.ESSENTIAL

            MetadataCategory.IMAGE,
            MetadataCategory.UNDEFINED -> null
        }
    }
}
