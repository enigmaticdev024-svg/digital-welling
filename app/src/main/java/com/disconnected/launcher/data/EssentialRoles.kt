package com.disconnected.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager

/**
 * Finds the packages that make a phone a phone, whatever the brand: the user's default dialer and
 * SMS app, plus the preinstalled apps that handle camera, settings, clock, contacts, calendar,
 * email, maps, messaging and calculator. This keeps Samsung/Xiaomi/Pixel variants essential
 * without listing every OEM package in the catalog.
 */
object EssentialRoles {

    private val roleIntents: List<Intent>
        get() = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
            Intent(Settings.ACTION_SETTINGS),
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
        ) + listOf(
            Intent.CATEGORY_APP_CONTACTS,
            Intent.CATEGORY_APP_CALENDAR,
            Intent.CATEGORY_APP_EMAIL,
            Intent.CATEGORY_APP_MAPS,
            Intent.CATEGORY_APP_MESSAGING,
            Intent.CATEGORY_APP_CALCULATOR,
        ).map { Intent(Intent.ACTION_MAIN).addCategory(it) }

    fun resolve(context: Context): Set<String> {
        val pm = context.packageManager
        val result = mutableSetOf<String>()

        // User-chosen defaults.
        runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }
            .getOrNull()?.let(result::add)
        runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()?.let(result::add)

        for (intent in roleIntents) {
            // The default handler, if the user picked one ("android" = the chooser, ignore it).
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
                ?.takeIf { it != "android" }
                ?.let(result::add)
            // Preinstalled handlers only: a third-party app must not become essential just by
            // declaring an intent filter.
            pm.queryIntentActivities(intent, 0)
                .map { it.activityInfo.applicationInfo }
                .filter { it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 }
                .forEach { result += it.packageName }
        }
        return result
    }
}
