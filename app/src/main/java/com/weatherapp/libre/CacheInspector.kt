package com.weatherapp.libre

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.EcccFolderMemo
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import com.weatherapp.libre.alerts.workers.KnownAlert
import java.time.Instant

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
                if (!key.startsWith(GlobalAlertCache.ENTRY_PREFIX)) continue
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
        syncAlerts: (Context, Map<String, Map<String, KnownAlert>>) -> Unit = { syncContext, known -> AlertSyncWorker.runImmediateSync(syncContext, known) }
    ) {
        // 1. Clear cacheDir recursively
        try {
            context.cacheDir?.deleteRecursively()
        } catch (e: Throwable) {
            // Ignore failure
        }
        // Its file went with cacheDir; what it holds in memory would be used, and written, again
        EcccFolderMemo.shared.clear()

        // 2. Clear global_alert_cache_prefs, and cancel the notifications of its alerts: the sync below posts again,
        // silently, those that are still in effect (N-8)
        val knownAlerts = mutableMapOf<String, Map<String, KnownAlert>>()
        try {
            GlobalAlertCache.clearAll(context) { key, alerts ->
                // An expired alert is not known: a later message of its chain is news to the user.
                val active = alerts.filter { GlobalAlertCache.isAlertActive(it.expires, Instant.now()) }
                if (active.isNotEmpty()) knownAlerts[key] = knownById(active)
                cancelNotifications(context, key, alerts)
            }
        } catch (e: Throwable) {
            // Ignore failure
        }

        // 3. Clear weather forecast disk cache keys in weather_location_prefs
        locationPreferences?.clearPersistentCache()

        // 4. Fetch alerts again at once, or active warnings stay out of the banner until the next background sync
        if (locationPreferences?.getAlertConsentState() == LocationPreferences.ALERT_CONSENT_OPT_IN) {
            syncAlerts(context, knownAlerts)
        }
    }

    /**
     * The id, chain key and references of each of [alerts]. One that occurs more than once gets the highest severity and,
     * at that severity, the latest expiry; what is left out can only make an alert sound again.
     */
    private fun knownById(alerts: List<UnifiedAlert>): Map<String, KnownAlert> {
        fun known(alert: UnifiedAlert) =
            KnownAlert(alert.severity, AlertNotificationHelper.expiryInstantOf(alert.expires)?.epochSecond)
        // References last: they are the first to be dropped when there are too many for the sync's input.
        val pairs = alerts.map { it.id to known(it) } +
            alerts.map { GlobalAlertCache.chainKeyOf(it) to known(it) } +
            alerts.flatMap { alert -> alert.references.map { it to known(alert) } }
        return pairs.groupBy({ it.first }, { it.second })
            .mapValues { (_, same) -> same.maxWith(compareBy({ it.severity }, { it.expiresAt ?: Long.MAX_VALUE })) }
    }

    /** Cancels the notifications of the [alerts] cached under [cacheKey]; a failure is logged and does not stop the clear. */
    private fun cancelNotifications(context: Context, cacheKey: String, alerts: List<UnifiedAlert>) {
        try {
            for (alert in alerts) {
                AlertNotificationHelper.cancelChainNotification(context, GlobalAlertCache.chainKeyOf(alert), cacheKey)
            }
        } catch (e: Exception) {
            Log.w("CacheInspector", "Notifications of cleared alerts not cancelled (${e.javaClass.simpleName})")
        }
    }
}
