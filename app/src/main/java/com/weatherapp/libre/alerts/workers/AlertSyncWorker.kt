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
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.errorName
import com.weatherapp.libre.alerts.models.AlertFetchResult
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

    /** By place, the alerts that this sync took out of the cache because they had expired. */
    private val expiredHere = mutableMapOf<String, List<UnifiedAlert>>()

    /** What the phone holds for [location] during this sync, with what expired since the last one: an update may follow that. */
    internal fun heldAlerts(location: LocationItem): List<UnifiedAlert> =
        GlobalAlertCache.readAlertsForLocation(appContext, location) + expiredHere[GlobalAlertCache.cacheKey(location)].orEmpty()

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

        /**
         * Asks for one sync now that notifications can be shown, for the warnings that an earlier one could not show. While
         * such a sync waits or runs, another one adds nothing: Android's answer and the return to the app come together.
         */
        fun runCatchUpSync(context: Context) {
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "GlobalAlertCatchUpSyncWork",
                androidx.work.ExistingWorkPolicy.KEEP,
                androidx.work.OneTimeWorkRequestBuilder<AlertSyncWorker>().setConstraints(constraints).build()
            )
            Log.d(TAG, "Enqueued catch-up global alert sync worker.")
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
        val canShow = MissedNotifications.canShowOrMarks(appContext)
        // Then the announcement at the end makes the only sound: this sync may be stopped before it, and the next one would
        // not know what has sounded.
        val isAnnouncedAtEnd = MissedNotifications.areMarked(appContext)

        fun post(alert: UnifiedAlert, loc: LocationItem, silent: Boolean) {
            if (canShow) AlertNotificationHelper.postUnifiedAlertNotification(appContext, alert, loc, silent = silent || isAnnouncedAtEnd)
        }
        val knownAlerts = KnownAlerts.fromInput(inputData)
        val fetchedPlaces = mutableSetOf<String>()
        val syncedAlerts = mutableMapOf<String, List<UnifiedAlert>>()
        val failedPlaces = mutableSetOf<String>()
        var totalAttempts = 0
        var failedAttempts = 0

        val tabCount = prefs.getTabCount()
        for (i in 0 until tabCount) {
            val loc = prefs.getTabLocation(i)
            // Expired alerts leave the cache and the notification shade whatever the fetch below returns (N-12).
            val place = GlobalAlertCache.cacheKey(loc)
            for (expired in GlobalAlertCache.removeExpiredForLocation(appContext, loc)) {
                expiredHere[place] = expiredHere[place].orEmpty() + expired
                AlertNotificationHelper.cancelChainNotification(
                    appContext,
                    GlobalAlertCache.chainKeyOf(expired),
                    loc
                )
            }
            val countryCode = CountryCodeResolver.resolveAndCacheCountryCode(appContext, loc, prefs)
                ?: loc.countryCode

            val provider = providerOverride ?: AlertProviderRouter.getProviderForCountryCode(countryCode, ::heldAlerts)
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
                        val written = GlobalAlertCache.writeAlertsForLocation(appContext, loc, result.alerts)
                        syncedAlerts[place] = written.after
                        // What follows is about notifications: a quiet alert has none, so one that stops being quiet is new.
                        val currentAlerts = written.after.filterNot { it.isQuiet }
                        val currentChainKeys = currentAlerts.map { GlobalAlertCache.chainKeyOf(it) }.toSet()
                        val told = ToldAlerts(written.before, expiredHere[place].orEmpty(), knownHere)
                        val (alertsToPost, otherAlerts) = currentAlerts.partition(told::isToPost)
                        for (c in alertsToPost) {
                            if (told.isNews(c)) {
                                post(c, loc, silent = false)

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
                                post(c, loc, silent = true)
                            }
                        }

                        // The same message with another expiry, so that the notification's timeout follows it, or in another
                        // language: re-post it silently. For new words alone, one that was swiped away stays away.
                        // Not those that were posted above, perhaps with sound: a silent post would replace that one.
                        for (c in otherAlerts) {
                            val isReworded = told.hasOtherTexts(c) &&
                                AlertNotificationHelper.isShown(appContext, GlobalAlertCache.chainKeyOf(c), loc)
                            if (told.hasOtherExpiry(c) || isReworded) post(c, loc, silent = true)
                        }

                        for (key in told.chainKeys) {
                            if (!currentChainKeys.contains(key)) {
                                AlertNotificationHelper.cancelChainNotification(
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
                        Log.w(TAG, "Alert sync failed for tab $i (${errorName(result.cause)})")
                        // DO NOT write to GlobalAlertCache
                        // DO NOT clear existing alerts
                        // DO NOT trigger notifications
                    }
                }
            }
        }

        val everyFetchFailed = totalAttempts > 0 && totalAttempts == failedAttempts
        GlobalAlertCache.clearExpiredAlerts(appContext)
        if (hasConsentOrCancels(prefs)) {
            if (canShow) MissedNotifications.announce(appContext, prefs, everyFetchFailed)
            StaleAlertCleanup.run(appContext, prefs, syncedAlerts, failedPlaces - syncedAlerts.keys)
        }

        // One early retry only: WorkManager lengthens the wait after each one, up to 5 hours, while success
        // brings the next regular run after 15 minutes.
        if (everyFetchFailed && runAttemptCount == 0) {
            return Result.retry()
        }
        return Result.success()
    }
}
