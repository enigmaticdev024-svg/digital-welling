package com.disconnected.launcher.data

import android.content.Context
import com.disconnected.launcher.domain.AppCategory
import org.json.JSONObject

/**
 * The predefined app database, bundled in the APK so it works offline.
 * In the MVP it is versioned and updated with app releases (no network needed).
 */
data class AppCatalog(val version: Int, val updated: String, val entries: Map<String, AppCategory>) {

    companion object {
        private const val FILE = "app_catalog.json"

        fun load(context: Context): AppCatalog = runCatching {
            val text = context.assets.open(FILE).bufferedReader().use { it.readText() }
            parse(text)
        }.getOrElse { AppCatalog(version = 0, updated = "unavailable", entries = emptyMap()) }

        fun parse(json: String): AppCatalog {
            val root = JSONObject(json)
            val apps = root.getJSONObject("apps")
            val entries = buildMap {
                for (key in apps.keys()) {
                    when (apps.getString(key).lowercase()) {
                        "entertainment" -> put(key, AppCategory.ENTERTAINMENT)
                        "essential" -> put(key, AppCategory.ESSENTIAL)
                    }
                }
            }
            return AppCatalog(root.optInt("version", 0), root.optString("updated", "?"), entries)
        }
    }
}
