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
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import com.weatherapp.libre.alerts.routing.AlertProviderRouter
import com.weatherapp.libre.alerts.utils.CountryCodeResolver
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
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

        /**
         * Asks for one sync as soon as there is a network, after any immediate sync already asked for. [knownAlerts]
         * holds what the user has already been told, by the place's [GlobalAlertCache.cacheKey]: an alert id, chain key or
         * reference, and its severity and expiry. At that place, an alert of such a chain comes back silently and is not
         * logged, unless it is more severe now or the known one has expired.
         */
        fun runImmediateSync(context: Context, knownAlerts: Map<String, Map<String, KnownAlert>> = emptyMap()) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = androidx.work.OneTimeWorkRequestBuilder<AlertSyncWorker>()
                .setConstraints(constraints)
                .setInputData(KnownAlerts.toInput(knownAlerts))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "GlobalAlertImmediateSyncWork",
                androidx.work.ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
            Log.d(TAG, "Enqueued immediate global alert sync worker.")
        }

        /** Lets one sync run at a time in this process: a second one waits, then sees what the first one cached. */
        private val syncMutex = Mutex()
    }

    override suspend fun doWork(): Result {
        val prefs = LocationPreferences(appContext)
        if (!hasConsentOrCancels(prefs)) return Result.success()

        // Consent is checked again when it is this sync's turn: the user may have opted out while it waited.
        return syncMutex.withLock { if (hasConsentOrCancels(prefs)) syncAllTabs(prefs) else Result.success() }
    }

    /** Whether the user opted in to alerts; when not, the regular sync is cancelled. */
    private fun hasConsentOrCancels(prefs: LocationPreferences): Boolean {
        if (prefs.getAlertConsentState() == LocationPreferences.ALERT_CONSENT_OPT_IN) return true
        Log.d(TAG, "Alerts disabled in preferences. Cancelling GlobalAlertSyncWorker.")
        cancel(appContext)
        return false
    }

    private suspend fun syncAllTabs(prefs: LocationPreferences): Result {
        // First, so that what the fetches bring (an escalation, a Cancel) comes on top of it.
        // Only inside the mutex: of two syncs at once, one could replace what the other has just posted with sound.
        RestartNotifications.run(appContext, prefs)
        val knownAlerts = KnownAlerts.fromInput(inputData)
        val fetchedPlaces = mutableSetOf<String>()
        val syncedAlerts = mutableMapOf<String, List<UnifiedAlert>>()
        val failedPlaces = mutableSetOf<String>()
        val expiredHere = mutableMapOf<String, Map<String, AlertSeverity>>()
        var totalAttempts = 0
        var failedAttempts = 0

        val tabCount = prefs.getTabCount()
        for (i in 0 until tabCount) {
            val loc = prefs.getTabLocation(i)
            // Expired alerts leave the cache and the notification shade whatever the fetch below returns (N-12).
            val place = GlobalAlertCache.cacheKey(loc)
            for (expired in GlobalAlertCache.removeExpiredForLocation(appContext, loc)) {
                expiredHere[place] = expiredHere[place].orEmpty() + (expired.id to expired.severity)
                com.weatherapp.libre.alerts.AlertNotificationHelper.cancelChainNotification(
                    appContext,
                    GlobalAlertCache.chainKeyOf(expired),
                    loc
                )
            }
            val countryCode = CountryCodeResolver.resolveAndCacheCountryCode(appContext, loc, prefs)
                ?: loc.countryCode

            val provider = providerOverride ?: AlertProviderRouter.getProviderForCountryCode(countryCode)
            // A place shown on several tabs is handled once; when its fetch fails, its next tab tries again.
            if (provider != null && fetchedPlaces.add(place)) {
                totalAttempts++
                // Like a cached alert, a known one that expired before the fetch no longer counts.
                val knownHere = knownAlerts[place].orEmpty().filterValues { it.isActive(Instant.now()) }
                val result = provider.fetchAlertsForLocation(loc)
                // The user may have opted out during the fetch: then nothing of it is kept, logged or shown.
                if (!hasConsentOrCancels(prefs)) return Result.success()
                when (result) {
                    is AlertFetchResult.Success -> {
                        // Reconciled cache is the source of truth. "Previous" is what the write found, not what was
                        // cached before the fetch: an alert cleared during the fetch lost its notification and is new.
                        val (previousAlerts, currentAlerts) = GlobalAlertCache.writeAlertsForLocation(appContext, loc, result.alerts)
                        syncedAlerts[place] = currentAlerts
                        val previousIds = previousAlerts.map { it.id }.toSet()
                        val previousByKey = previousAlerts.associateBy { GlobalAlertCache.chainKeyOf(it) }
                        val previousById = previousAlerts.associateBy { it.id }
                        val currentChainKeys = currentAlerts.map { GlobalAlertCache.chainKeyOf(it) }.toSet()

                        // The highest severity the user was told for the alert's chain at this place before the cache
                        // was cleared; null when not known (N-8).
                        fun knownSeverityOf(alert: UnifiedAlert): AlertSeverity? =
                            (alert.references + alert.id + GlobalAlertCache.chainKeyOf(alert)).mapNotNull { knownHere[it]?.severity }.maxOrNull()

                        // A known alert is posted even when a sync after the clear has cached it already: the clear
                        // cancelled its notification.
                        // So is one that took over the chain of another, with whose notification it would else be left.
                        fun takesOver(alert: UnifiedAlert): Boolean =
                            previousByKey[GlobalAlertCache.chainKeyOf(alert)]?.let { it.id != alert.id } ?: false
                        // And one that is more severe now than it was cached under the same id.
                        fun hasRisen(alert: UnifiedAlert): Boolean =
                            previousById[alert.id]?.let { alert.severity.ordinal > it.severity.ordinal } ?: false
                        val alertsToPost = currentAlerts.filter {
                            !previousIds.contains(it.id) || takesOver(it) || hasRisen(it) || knownSeverityOf(it) != null
                        }
                        for (c in alertsToPost) {
                            val chainKey = GlobalAlertCache.chainKeyOf(c)
                            val prev = previousByKey[chainKey]
                            val knownSeverity = knownSeverityOf(c)

                            // An alert that was cached itself has been announced at its own severity too.
                            val told = listOfNotNull(prev, previousById[c.id]).maxOfOrNull { it.severity.ordinal }
                            val isEscalation = (prev != null && told != null && c.severity.ordinal > told) ||
                                (knownSeverity != null && c.severity.ordinal > knownSeverity.ordinal)
                            val isNewChain = prev == null && knownSeverity == null
                            // Removed above in this sync: the same alert goes on, such as with a block of the message that lasts longer.
                            // So a second period of the same message comes without sound, unless it is more severe.
                            // In this sync only: when its fetch fails, or the clean-up at its end removes the alert, the next one posts with sound.
                            val wasToldBeforeExpiry = expiredHere[place]?.get(c.id)?.let { it.ordinal >= c.severity.ordinal } ?: false

                            if ((isNewChain || isEscalation) && !wasToldBeforeExpiry) {
                                com.weatherapp.libre.alerts.AlertNotificationHelper.postUnifiedAlertNotification(
                                    context = appContext,
                                    alert = c,
                                    location = loc,
                                    silent = false
                                )

                                val alertTimestamp = c.sent?.let { sentStr ->
                                    com.weatherapp.libre.alerts.AlertTime.parseOrNull(sentStr)?.toEpochMilli() ?: run {
                                        Log.w(TAG, "Failed to parse alert sent timestamp string: $sentStr")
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
                        for (c in currentAlerts) {
                            val prev = previousById[c.id] ?: continue
                            // A known alert was posted above, perhaps with sound: a silent post would replace that one.
                            if (c.expires != prev.expires && !takesOver(c) && !hasRisen(c) && knownSeverityOf(c) == null) {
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
                        fetchedPlaces.remove(place)
                        failedPlaces.add(place)
                        Log.w(TAG, "Alert sync failed for tab $i", result.cause)
                        // DO NOT write to GlobalAlertCache
                        // DO NOT clear existing alerts
                        // DO NOT trigger notifications
                    }
                }
            }
        }

        GlobalAlertCache.clearExpiredAlerts(appContext)
        if (hasConsentOrCancels(prefs)) StaleAlertCleanup.run(appContext, prefs, syncedAlerts, failedPlaces - syncedAlerts.keys)

        // One early retry only: WorkManager lengthens the wait after each one, up to 5 hours, while success
        // brings the next regular run after 15 minutes.
        if (totalAttempts > 0 && totalAttempts == failedAttempts && runAttemptCount == 0) {
            return Result.retry()
        }
        return Result.success()
    }
}
