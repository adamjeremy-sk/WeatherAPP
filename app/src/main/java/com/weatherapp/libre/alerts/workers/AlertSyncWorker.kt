package com.weatherapp.libre.alerts.workers

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.providers.AlertProvider
import com.weatherapp.libre.alerts.routing.AlertProviderRouter
import com.weatherapp.libre.alerts.utils.CountryCodeResolver
import java.util.concurrent.TimeUnit

class AlertSyncWorker(
    private val appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    /**
     * Test-only injection point for a fake [AlertProvider]. When null (the production
     * default), the provider is resolved through [AlertProviderRouter] exactly as before.
     * The primary (Context, WorkerParameters) constructor is preserved so WorkManager
     * reflection and TestListenableWorkerBuilder continue to work unchanged; tests set
     * this property after building the worker.
     */
    var providerOverride: AlertProvider? = null

    companion object {
        private const val TAG = "AlertSyncWorker"
        const val WORK_NAME = "GlobalAlertSyncWorker"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<AlertSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
            Log.d(TAG, "Scheduled background global alert sync worker.")
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Log.d(TAG, "Cancelled background global alert sync worker.")
        }

        fun runImmediateSync(context: Context) {
            val request = androidx.work.OneTimeWorkRequestBuilder<AlertSyncWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "GlobalAlertImmediateSyncWork",
                androidx.work.ExistingWorkPolicy.REPLACE,
                request
            )
            Log.d(TAG, "Enqueued immediate global alert sync worker.")
        }
    }

    override suspend fun doWork(): Result {
        val prefs = LocationPreferences(appContext)
        if (prefs.getAlertConsentState() != LocationPreferences.ALERT_CONSENT_OPT_IN) {
            Log.d(TAG, "Alerts disabled in preferences. Cancelling GlobalAlertSyncWorker.")
            cancel(appContext)
            return Result.success()
        }

        var totalAttempts = 0
        var failedAttempts = 0

        val tabCount = prefs.getTabCount()
        for (i in 0 until tabCount) {
            val loc = prefs.getTabLocation(i)
            // Expired alerts leave the cache and the notification shade whatever the fetch below returns (N-12).
            for (expired in GlobalAlertCache.removeExpiredForLocation(appContext, loc)) {
                com.weatherapp.libre.alerts.AlertNotificationHelper.cancelChainNotification(
                    appContext,
                    GlobalAlertCache.chainKeyOf(expired),
                    loc
                )
            }
            val countryCode = CountryCodeResolver.resolveAndCacheCountryCode(appContext, loc, prefs)
                ?: loc.countryCode

            val provider = providerOverride ?: AlertProviderRouter.getProviderForCountryCode(countryCode)
            if (provider != null) {
                totalAttempts++
                val previousAlerts = GlobalAlertCache.readAlertsForLocation(appContext, loc)
                val previousIds = previousAlerts.map { it.id }.toSet()
                val previousByKey = previousAlerts.associateBy { GlobalAlertCache.chainKeyOf(it) }

                when (val result = provider.fetchAlertsForLocation(loc)) {
                    is AlertFetchResult.Success -> {
                        GlobalAlertCache.writeAlertsForLocation(appContext, loc, result.alerts)

                        // Reconciled cache is the source of truth
                        val currentAlerts = GlobalAlertCache.readAlertsForLocation(appContext, loc)
                        val currentChainKeys = currentAlerts.map { GlobalAlertCache.chainKeyOf(it) }.toSet()

                        val newAlerts = currentAlerts.filter { !previousIds.contains(it.id) }
                        for (c in newAlerts) {
                            val chainKey = GlobalAlertCache.chainKeyOf(c)
                            val prev = previousByKey[chainKey]

                            val isEscalation = prev != null && c.severity.ordinal > prev.severity.ordinal
                            val isNewChain = prev == null

                            if (isNewChain || isEscalation) {
                                com.weatherapp.libre.alerts.AlertNotificationHelper.postUnifiedAlertNotification(
                                    context = appContext,
                                    alert = c,
                                    location = loc,
                                    silent = false
                                )

                                val alertTimestamp = c.sent?.let { sentStr ->
                                    try {
                                        java.time.Instant.parse(sentStr).toEpochMilli()
                                    } catch (e: Exception) {
                                        Log.w(TAG, "Failed to parse alert sent timestamp string: $sentStr", e)
                                        System.currentTimeMillis()
                                    }
                                } ?: System.currentTimeMillis()

                                com.weatherapp.libre.alerts.AlertLogRepository.saveEntry(
                                    appContext,
                                    com.weatherapp.libre.alerts.AlertLogEntry(
                                        id = System.currentTimeMillis(),
                                        timestampUtc = alertTimestamp,
                                        locationName = loc.displayName,
                                        alertEvent = c.eventNative,
                                        severity = c.severity.name,
                                        isTest = c.isTest
                                    )
                                )
                            } else {
                                com.weatherapp.libre.alerts.AlertNotificationHelper.postUnifiedAlertNotification(
                                    context = appContext,
                                    alert = c,
                                    location = loc,
                                    silent = true
                                )
                            }
                        }

                        // The same message with another expiry: re-post it silently, so that its timeout follows the new expiry.
                        val previousById = previousAlerts.associateBy { it.id }
                        for (c in currentAlerts) {
                            val prev = previousById[c.id] ?: continue
                            if (c.expires != prev.expires) {
                                com.weatherapp.libre.alerts.AlertNotificationHelper.postUnifiedAlertNotification(
                                    context = appContext,
                                    alert = c,
                                    location = loc,
                                    silent = true
                                )
                            }
                        }

                        for (key in previousByKey.keys) {
                            if (!currentChainKeys.contains(key)) {
                                com.weatherapp.libre.alerts.AlertNotificationHelper.cancelChainNotification(
                                    appContext,
                                    key,
                                    loc
                                )
                            }
                        }
                    }
                    is AlertFetchResult.Failure -> {
                        failedAttempts++
                        Log.w(TAG, "Alert sync failed for ${loc.name}", result.cause)
                        // DO NOT write to GlobalAlertCache
                        // DO NOT clear existing alerts
                        // DO NOT trigger notifications
                    }
                }
            }
        }

        GlobalAlertCache.clearExpiredAlerts(appContext)

        // One early retry only: WorkManager lengthens the wait after each one, up to 5 hours, while success
        // brings the next regular run after 15 minutes.
        if (totalAttempts > 0 && totalAttempts == failedAttempts && runAttemptCount == 0) {
            return Result.retry()
        }
        return Result.success()
    }
}
