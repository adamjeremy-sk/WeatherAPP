package com.weatherapp.libre

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import androidx.annotation.PluralsRes
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.alerts.AlertTime
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.models.isEmergency
import com.weatherapp.libre.alerts.providers.EcccFolderMemo
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import com.weatherapp.libre.alerts.workers.KnownAlert
import com.weatherapp.libre.charts.ChartStore
import java.time.Instant

@Keep
data class InspectedCacheEntry(
    val source: String,
    val key: String,
    val snippet: String,
    val sizeBytes: Long
)

object CacheInspector {

    fun inspectAll(context: Context): List<InspectedCacheEntry> {
        val entries = mutableListOf<InspectedCacheEntry>()
        val fileSourceStr = context.getString(R.string.cache_source_file)
        val prefsSourceStr = context.getString(R.string.cache_source_prefs)

        // 1. Files in context.cacheDir
        val cacheFiles = try { context.cacheDir?.listFiles() } catch (e: Throwable) { null } ?: emptyArray()
        for (file in cacheFiles) {
            if (file.name == ForecastCacheStore.FOLDER_NAME) continue // the forecasts in it are listed below
            if (file.name == ChartStore.FOLDER_NAME) continue // as are the files of the charts
            val size = file.length()
            val snippet = try {
                if (file.isFile && file.canRead() && size > 0) {
                    file.readText().take(60)
                } else {
                    bytesText(context, R.plurals.cache_file_size_bytes, size)
                }
            } catch (e: Throwable) {
                bytesText(context, R.plurals.cache_binary_file_bytes, size)
            }
            entries.add(
                InspectedCacheEntry(
                    source = fileSourceStr,
                    key = file.name,
                    snippet = snippet.take(60),
                    sizeBytes = size
                )
            )
        }

        for (file in ChartStore(context).files()) {
            val key = "${ChartStore.FOLDER_NAME}/${file.name}"
            val snippet = ChartStore(context).read(file.name).orEmpty().take(60)
            entries.add(InspectedCacheEntry(source = fileSourceStr, key = key, snippet = snippet, sizeBytes = file.length()))
        }

        // 2. Weather-specific SharedPreferences entries
        // a) Alert cache ("global_alert_cache_prefs")
        try {
            val alertPrefs = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)
            for ((key, value) in alertPrefs.all) {
                if (!key.startsWith(GlobalAlertCache.ENTRY_PREFIX)) continue
                val valStr = value?.toString() ?: ""
                entries.add(
                    InspectedCacheEntry(
                        source = prefsSourceStr,
                        key = key,
                        snippet = valStr.take(60),
                        sizeBytes = valStr.length.toLong()
                    )
                )
            }
        } catch (e: Throwable) {
            Log.w("CacheInspector", "Cached alerts not listed (${e.javaClass.simpleName})")
        }

        // b) Weather forecasts: a row for the JSON and one for its time, named as when they were kept in "weather_location_prefs"
        for (forecast in ForecastCacheStore(context).forecasts()) {
            fun add(key: String, value: String) =
                entries.add(InspectedCacheEntry(source = fileSourceStr, key = key, snippet = value.take(60), sizeBytes = value.length.toLong()))
            add(ForecastCacheStore.JSON_KEY_PREFIX + forecast.cacheKey, forecast.json)
            if (forecast.timeMillis != 0L) add(ForecastCacheStore.TIME_KEY_PREFIX + forecast.cacheKey, forecast.timeMillis.toString())
        }

        return entries
    }

    private fun bytesText(context: Context, @PluralsRes text: Int, size: Long): String =
        context.resources.getQuantityString(text, size.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), size)

    fun readFullContent(context: Context, entry: InspectedCacheEntry): String {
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
            Log.w("CacheInspector", "Cache file not read (${e.javaClass.simpleName})")
        }

        // 2. Try global_alert_cache_prefs
        try {
            val alertPrefs = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)
            if (alertPrefs != null && alertPrefs.contains(entry.key)) {
                return alertPrefs.all[entry.key]?.toString() ?: ""
            }
        } catch (e: Throwable) {
            Log.w("CacheInspector", "Cached alert entry not read (${e.javaClass.simpleName})")
        }

        // 3. Try the stored forecasts; the row of a time shows it whole already
        val json = entry.key.takeIf { it.startsWith(ForecastCacheStore.JSON_KEY_PREFIX) }
            ?.let { ForecastCacheStore(context).json(it.removePrefix(ForecastCacheStore.JSON_KEY_PREFIX)) }

        return json ?: entry.snippet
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
            Log.w("CacheInspector", "Cache folder not cleared (${e.javaClass.simpleName})")
        }
        // Its file went with cacheDir; what it holds in memory would be used, and written, again
        EcccFolderMemo.shared.clear()

        // 2. Clear global_alert_cache_prefs, and cancel the notifications of its alerts: the sync below posts again,
        // silently, those that are still in effect (N-8)
        val knownAlerts = mutableMapOf<String, Map<String, KnownAlert>>()
        try {
            GlobalAlertCache.clearAll(context) { key, alerts ->
                // An expired alert is not known, nor one that was never announced: a later message of its chain is news to the user.
                val active = alerts.filter { !it.isQuiet && GlobalAlertCache.isAlertActive(it.expires, Instant.now()) }
                if (active.isNotEmpty()) knownAlerts[key] = knownById(active)
                cancelNotifications(context, key, alerts)
            }
        } catch (e: Throwable) {
            Log.w("CacheInspector", "Cached alerts not cleared (${e.javaClass.simpleName})")
        }

        // 3. Clear the stored forecasts, and those that an older version left in weather_location_prefs
        locationPreferences?.clearPersistentCache()

        // 4. Fetch alerts again at once, or active warnings stay out of the banner until the next background sync
        if (locationPreferences?.getAlertConsentState() == LocationPreferences.ALERT_CONSENT_OPT_IN) {
            syncAlerts(context, knownAlerts)
        }
    }

    /**
     * The id, chain key and references of each of [alerts]. One that occurs more than once gets the highest severity and,
     * at that severity, the latest expiry; what is left out can only make an alert sound again. So it counts as an
     * emergency only when all of that severity are: two warnings may name the same one, and the other can still rise.
     */
    private fun knownById(alerts: List<UnifiedAlert>): Map<String, KnownAlert> {
        fun known(alert: UnifiedAlert) =
            KnownAlert(alert.severity, AlertTime.parseOrNull(alert.expires)?.epochSecond, alert.isEmergency)
        // References last: they are the first to be dropped when there are too many for the sync's input.
        val pairs = alerts.map { it.id to known(it) } +
            alerts.map { GlobalAlertCache.chainKeyOf(it) to known(it) } +
            alerts.flatMap { alert -> alert.references.map { it to known(alert) } }
        return pairs.groupBy({ it.first }, { it.second })
            .mapValues { (_, same) -> same.maxWith(compareBy({ it.severity }, { !it.isEmergency }, { it.expiresAt ?: Long.MAX_VALUE })) }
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
