package com.weatherapp.libre

import android.content.Context
import androidx.annotation.Keep
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.workers.AlertSyncWorker

@Keep
data class CacheEntry(
    val source: String,
    val key: String,
    val snippet: String,
    val sizeBytes: Long
)

object CacheInspector {

    fun inspectAll(context: Context): List<CacheEntry> {
        val entries = mutableListOf<CacheEntry>()
        val fileSourceStr = try { context.resources?.getString(R.string.cache_source_file) ?: "File Cache" } catch (e: Throwable) { "File Cache" }
        val prefsSourceStr = try { context.resources?.getString(R.string.cache_source_prefs) ?: "SharedPreferences" } catch (e: Throwable) { "SharedPreferences" }

        // 1. Files in context.cacheDir
        val cacheFiles = try { context.cacheDir?.listFiles() } catch (e: Throwable) { null } ?: emptyArray()
        for (file in cacheFiles) {
            val size = file.length()
            val snippet = try {
                if (file.isFile && file.canRead() && size > 0) {
                    file.readText().take(60)
                } else {
                    try { context.resources?.getString(R.string.cache_file_size_bytes, size) ?: "$size bytes" } catch (e: Throwable) { "$size bytes" }
                }
            } catch (e: Throwable) {
                try { context.resources?.getString(R.string.cache_binary_file_bytes, size) ?: "Binary file ($size bytes)" } catch (e: Throwable) { "Binary file ($size bytes)" }
            }
            entries.add(
                CacheEntry(
                    source = fileSourceStr,
                    key = file.name,
                    snippet = snippet.take(60),
                    sizeBytes = size
                )
            )
        }

        // 2. Weather-specific SharedPreferences entries
        // a) Alert cache ("global_alert_cache_prefs")
        try {
            val alertPrefs = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)
            for ((key, value) in alertPrefs.all) {
                val valStr = value?.toString() ?: ""
                entries.add(
                    CacheEntry(
                        source = prefsSourceStr,
                        key = key,
                        snippet = valStr.take(60),
                        sizeBytes = valStr.length.toLong()
                    )
                )
            }
        } catch (e: Throwable) {
            // Ignore
        }

        // b) Weather forecast cache entries in "weather_location_prefs"
        try {
            val weatherPrefs = context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
            for ((key, value) in weatherPrefs.all) {
                if (key.startsWith("disk_cache_")) {
                    val valStr = value?.toString() ?: ""
                    entries.add(
                        CacheEntry(
                            source = prefsSourceStr,
                            key = key,
                            snippet = valStr.take(60),
                            sizeBytes = valStr.length.toLong()
                        )
                    )
                }
            }
        } catch (e: Throwable) {
            // Ignore
        }

        return entries
    }

    fun readFullContent(context: Context, entry: CacheEntry): String {
        // 1. Try file in cacheDir
        try {
            val cacheDir = context.cacheDir
            if (cacheDir != null) {
                val file = java.io.File(cacheDir, entry.key)
                if (file.exists() && file.isFile && file.canRead()) {
                    return file.readText()
                }
            }
        } catch (e: Throwable) {
            // Ignore
        }

        // 2. Try global_alert_cache_prefs
        try {
            val alertPrefs = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)
            if (alertPrefs != null && alertPrefs.contains(entry.key)) {
                return alertPrefs.all[entry.key]?.toString() ?: ""
            }
        } catch (e: Throwable) {
            // Ignore
        }

        // 3. Try weather_location_prefs
        try {
            val weatherPrefs = context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
            if (weatherPrefs != null && weatherPrefs.contains(entry.key)) {
                return weatherPrefs.all[entry.key]?.toString() ?: ""
            }
        } catch (e: Throwable) {
            // Ignore
        }

        return entry.snippet
    }

    fun clearWeatherCache(
        context: Context,
        locationPreferences: LocationPreferences? = null,
        syncAlerts: (Context) -> Unit = { AlertSyncWorker.runImmediateSync(it) }
    ) {
        // 1. Clear cacheDir recursively
        try {
            context.cacheDir?.deleteRecursively()
        } catch (e: Throwable) {
            // Ignore failure
        }

        // 2. Clear global_alert_cache_prefs
        try {
            context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        } catch (e: Throwable) {
            // Ignore failure
        }

        // 3. Clear weather forecast disk cache keys in weather_location_prefs
        locationPreferences?.clearPersistentCache()

        // 4. Fetch alerts again at once, or active warnings stay out of the banner until the next background sync
        if (locationPreferences?.getAlertConsentState() == LocationPreferences.ALERT_CONSENT_OPT_IN) {
            syncAlerts(context)
        }
    }
}
