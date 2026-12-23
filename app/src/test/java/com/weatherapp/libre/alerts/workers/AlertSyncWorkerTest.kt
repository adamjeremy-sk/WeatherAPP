package com.weatherapp.libre.alerts.workers

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.work.Configuration
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.gson.GsonBuilder
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.AlertLogEntry
import com.weatherapp.libre.alerts.AlertLogRepository
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.alerts.cache.AlertSeverityTypeAdapter
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationManager
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * Unit tests for [AlertSyncWorker] hardening invariants:
 *  - consent gate (denied consent => no provider call, success)
 *  - failure isolation (a failed fetch must NOT wipe the existing alert cache)
 *  - alert dedup (only NEW alerts are notified/logged; already-cached ones are skipped)
 *
 * Follows the established project conventions: JUnit 4, Robolectric, a hand-rolled fake
 * [AlertProvider] (no mocking frameworks), and TestListenableWorkerBuilder to construct
 * the worker with valid WorkerParameters.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertSyncWorkerTest {

    private lateinit var context: Context
    private lateinit var prefs: LocationPreferences

    private val toronto = LocationItem(
        id = 1001L,
        name = "Toronto",
        admin1 = "Ontario",
        country = "Canada",
        countryCode = "CA",
        latitude = 43.6532,
        longitude = -79.3832,
        elevationMeters = 76.0
    )

    /** A controllable fake provider that records every fetch call. */
    private class FakeProvider(private val result: AlertFetchResult) : AlertProvider {
        val fetchCallCount = AtomicInteger(0)
        override val source: AlertSource get() = AlertSource.ECCC
        override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult {
            fetchCallCount.incrementAndGet()
            return result
        }
    }

    private fun alert(id: String, event: String): UnifiedAlert = UnifiedAlert(
        id = id,
        source = AlertSource.ECCC,
        locationLat = toronto.latitude,
        locationLon = toronto.longitude,
        severity = AlertSeverity.ORANGE,
        eventNative = event,
        headline = event,
        description = "desc $id",
        instruction = null,
        onset = null,
        expires = OffsetDateTime.now().plusHours(6).toString(),
        areaDesc = "Toronto"
    )

    private fun seedOptedInSingleTab() {
        val raw = context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
        raw.edit()
            .putInt("app_location_tab_count", 1)
            .putInt("app_alert_consent_state", LocationPreferences.ALERT_CONSENT_OPT_IN)
            .apply()
        prefs.saveTabLocation(0, toronto)
    }

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        // Clean all relevant prefs so tests are fully isolated.
        for (name in listOf("weather_location_prefs", "global_alert_cache_prefs", "alert_log_prefs")) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().apply()
        }
        prefs = LocationPreferences(context)
    }

    private fun buildWorker(provider: AlertProvider, runAttemptCount: Int = 0): AlertSyncWorker {
        val worker = TestListenableWorkerBuilder.from(context, AlertSyncWorker::class.java)
            .setRunAttemptCount(runAttemptCount)
            .build()
        worker.providerOverride = provider
        return worker
    }

    // ---------------------------------------------------------------------
    // Consent gate
    // ---------------------------------------------------------------------

    @Test
    fun testConsentGate() {
        // Consent is DENIED (OPT_OUT) -> worker must return success and never call the provider.
        val raw = context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
        raw.edit()
            .putInt("app_location_tab_count", 1)
            .putInt("app_alert_consent_state", LocationPreferences.ALERT_CONSENT_OPT_OUT)
            .apply()
        prefs.saveTabLocation(0, toronto)

        val provider = FakeProvider(AlertFetchResult.Success(listOf(alert("a1", "Tornado Warning"))))
        val worker = buildWorker(provider)

        val result = runBlocking { worker.doWork() }

        assertTrue(
            "A consent-gated worker must return success",
            result is ListenableWorker.Result.Success
        )
        assertEquals(
            "The provider must NEVER be called when consent is denied",
            0,
            provider.fetchCallCount.get()
        )
    }

    // ---------------------------------------------------------------------
    // Failure isolation
    // ---------------------------------------------------------------------

    @Test
    fun testFailureIsolation() {
        seedOptedInSingleTab()

        // Pre-populate the cache with a valid (unexpired) alert that must survive the failure.
        val existing = alert("existing-1", "Blizzard Warning")
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(existing))
        assertEquals(
            "Sanity: cache must contain the pre-existing alert",
            1,
            GlobalAlertCache.readAlertsForLocation(context, toronto).size
        )

        // Provider fails with an IOException.
        val provider = FakeProvider(AlertFetchResult.Failure(IOException("Network unreachable")))
        val worker = buildWorker(provider)

        val result = runBlocking { worker.doWork() }

        assertTrue(
            "An all-failed sync must return retry()",
            result is ListenableWorker.Result.Retry
        )
        assertEquals("Provider must be called exactly once", 1, provider.fetchCallCount.get())

        // The pre-existing alert must NOT have been wiped by the failed fetch.
        val cached = GlobalAlertCache.readAlertsForLocation(context, toronto)
        assertEquals(
            "A failed fetch must not wipe the existing alert cache",
            1,
            cached.size
        )
        assertEquals("existing-1", cached.first().id)
    }

    // ---------------------------------------------------------------------
    // Back-off: WorkManager doubles the wait after every retry of periodic work, up to 5 hours,
    // so only the first attempt may ask for one; after that the regular 15-minute run takes over.
    // ---------------------------------------------------------------------

    private fun resultWhenEveryLocationFails(runAttemptCount: Int): ListenableWorker.Result {
        seedOptedInSingleTab()
        val provider = FakeProvider(AlertFetchResult.Failure(IOException("Network unreachable")))
        return runBlocking { buildWorker(provider, runAttemptCount).doWork() }
    }

    @Test
    fun testAllFailedOnFirstAttemptRetries() {
        assertEquals(ListenableWorker.Result.retry(), resultWhenEveryLocationFails(runAttemptCount = 0))
    }

    @Test
    fun testAllFailedOnLaterAttemptWaitsForTheRegularRun() {
        assertEquals(ListenableWorker.Result.success(), resultWhenEveryLocationFails(runAttemptCount = 1))
        assertEquals(ListenableWorker.Result.success(), resultWhenEveryLocationFails(runAttemptCount = 5))
    }

    // ---------------------------------------------------------------------
    // Alert dedup
    // ---------------------------------------------------------------------

    @Test
    fun testAlertDedup() {
        seedOptedInSingleTab()

        // Alert A is already cached; the provider returns A + B.
        val alertA = alert("alert-A", "Severe Thunderstorm Warning")
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(alertA))

        val alertB = alert("alert-B", "Tornado Warning")
        val provider = FakeProvider(AlertFetchResult.Success(listOf(alertA, alertB)))
        val worker = buildWorker(provider)

        runBlocking { AlertLogRepository.clearAll(context) }

        val result = runBlocking { worker.doWork() }

        assertTrue("A successful dedup sync must return success", result is ListenableWorker.Result.Success)

        // Only the NEW alert (B) must be logged — A was already known and must be skipped.
        val entries = AlertLogRepository.getAllEntries(context)
        assertEquals("Only the new alert must be logged (dedup)", 1, entries.size)
        assertEquals("Tornado Warning", entries.first().alertEvent)
    }

    // ---------------------------------------------------------------------
    // Repeated alert notifications (Step 2): the worker must notify only
    // alerts that are net-new in the reconciled cache. Superseded Alerts and
    // Cancels returned by the provider on every sync must NOT be re-notified
    // or re-logged, and a Cancel must drop its whole chain from the cache.
    // ---------------------------------------------------------------------

    /** Builds a [UnifiedAlert] with explicit msgType, references and sent timestamp. */
    private fun fogAlert(
        id: String,
        msgType: String,
        references: List<String>,
        sent: String,
        event: String = "Dense Fog Advisory",
        severity: AlertSeverity = AlertSeverity.ORANGE,
        headline: String = event
    ): UnifiedAlert =
        UnifiedAlert(
            id = id,
            source = AlertSource.ECCC,
            locationLat = toronto.latitude,
            locationLon = toronto.longitude,
            severity = severity,
            eventNative = event,
            headline = headline,
            description = "desc $id",
            instruction = null,
            onset = null,
            expires = OffsetDateTime.now().plusHours(6).toString(),
            areaDesc = "Toronto",
            msgType = msgType,
            references = references,
            sent = sent
        )

    /**
     * Runs one simulated sync: builds a fresh [FakeProvider] (fixed result) and worker,
     * invokes doWork(), and returns the log entries and cached alert ids afterwards.
     */
    private fun runSync(alerts: List<UnifiedAlert>): Pair<List<AlertLogEntry>, List<String>> =
        runBlocking {
            val provider = FakeProvider(AlertFetchResult.Success(alerts))
            val worker = buildWorker(provider)
            worker.doWork()
            AlertLogRepository.getAllEntries(context) to GlobalAlertCache.readAlertsForLocation(context, toronto).map { it.id }
        }

    @Test
    fun testFogChainForwardOrder_notifiesOnlyNetNew() {
        seedOptedInSingleTab()
        runBlocking { AlertLogRepository.clearAll(context) }

        val a = fogAlert("fog-A", "Alert", emptyList(), "2024-01-01T00:00:00Z")
        val u = fogAlert("fog-U", "Update", listOf("fog-A"), "2024-01-01T01:00:00Z")
        val c = fogAlert("fog-C", "Cancel", listOf("fog-A"), "2024-01-01T02:00:00Z")

        runSync(listOf(a))
        runSync(listOf(a, u))
        runSync(listOf(a, u))
        runSync(listOf(a, u))
        runSync(listOf(a, u, c))
        runSync(listOf(a, u, c))

        val entries = runBlocking { AlertLogRepository.getAllEntries(context) }
        assertEquals("Fog chain must log exactly 1 entry", 1, entries.size)

        val cached = GlobalAlertCache.readAlertsForLocation(context, toronto)
        assertEquals("A Cancel must drop the whole chain, leaving an empty cache", 0, cached.size)
    }

    @Test
    fun testFogChainReversedOrder_notifiesOnlyNetNew() {
        seedOptedInSingleTab()
        runBlocking { AlertLogRepository.clearAll(context) }

        val a = fogAlert("fog-A", "Alert", emptyList(), "2024-01-01T00:00:00Z")
        val u = fogAlert("fog-U", "Update", listOf("fog-A"), "2024-01-01T01:00:00Z")
        val c = fogAlert("fog-C", "Cancel", listOf("fog-A"), "2024-01-01T02:00:00Z")

        // Same chain, each provider list reversed. Reconcile is order-independent.
        runSync(listOf(u, a))
        runSync(listOf(u, a))
        runSync(listOf(u, a))
        runSync(listOf(u, a))
        runSync(listOf(c, u, a))
        runSync(listOf(c, u, a))

        val entries = runBlocking { AlertLogRepository.getAllEntries(context) }
        // Reconcile picks the latest-sent survivor (U), so A is superseded on the very
        // first sync and never becomes a survivor; only U is logged. Order of the provider
        // list does not change this, unlike the forward case where sync 1 is [A] alone.
        assertEquals("Reversed fog chain must log exactly 1 entry (only the surviving Update)", 1, entries.size)

        val cached = GlobalAlertCache.readAlertsForLocation(context, toronto)
        assertEquals("A Cancel must drop the whole chain, leaving an empty cache", 0, cached.size)
    }

    @Test
    fun testFogChainSteadyState_notifiesOnlyNetNew() {
        seedOptedInSingleTab()
        runBlocking { AlertLogRepository.clearAll(context) }

        val a = fogAlert("fog-A", "Alert", emptyList(), "2024-01-01T00:00:00Z")
        val u = fogAlert("fog-U", "Update", listOf("fog-A"), "2024-01-01T01:00:00Z")

        // Steady state: the surviving Update is net-new on the first sync, then stable.
        runSync(listOf(a, u))
        runSync(listOf(a, u))
        runSync(listOf(a, u))

        val entries = runBlocking { AlertLogRepository.getAllEntries(context) }
        // Reconcile picks the latest-sent survivor (U) on the first sync, so A is never a
        // survivor and only U is logged; repeated [A, U] syncs add nothing.
        assertEquals("Steady-state fog chain must log exactly 1 entry (only the surviving Update)", 1, entries.size)

        val cached = GlobalAlertCache.readAlertsForLocation(context, toronto)
        assertEquals("The surviving Update must remain cached", 1, cached.size)
        assertEquals("fog-U", cached.first().id)
    }

    @Test
    fun testUnrelatedNewAlertIsLoggedOnce() {
        seedOptedInSingleTab()
        runBlocking { AlertLogRepository.clearAll(context) }

        val a = fogAlert("fog-A", "Alert", emptyList(), "2024-01-01T00:00:00Z")
        val u = fogAlert("fog-U", "Update", listOf("fog-A"), "2024-01-01T01:00:00Z")
        val b = fogAlert("tornado-B", "Alert", emptyList(), "2024-01-01T03:00:00Z", event = "Tornado Warning")

        // First two syncs of the fog chain, then an unrelated new alert B arrives.
        runSync(listOf(a))
        runSync(listOf(a, u))
        runSync(listOf(a, u, b))

        val entries = runBlocking { AlertLogRepository.getAllEntries(context) }
        assertEquals("Fog chain plus an unrelated new alert must log exactly 2 entries", 2, entries.size)
        assertEquals("The unrelated new alert B must be logged exactly once", 1, entries.count { it.alertEvent == "Tornado Warning" })

        val cached = GlobalAlertCache.readAlertsForLocation(context, toronto)
        val cachedIds = cached.map { it.id }.toSet()
        assertTrue("The unrelated new alert B must be cached", cachedIds.contains("tornado-B"))
        assertEquals("The surviving Update must remain cached", 1, cached.count { it.id == "fog-U" })
    }

    @Test
    fun testSameSeverityUpdateReplacesNotificationSilently() {
        shadowOf(context.applicationContext as android.app.Application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        seedOptedInSingleTab()
        runBlocking { AlertLogRepository.clearAll(context) }

        val a = fogAlert("fog-A", "Alert", emptyList(), "2024-01-01T00:00:00Z", headline = "Headline A")
        val u = fogAlert("fog-U", "Update", listOf("fog-A"), "2024-01-01T01:00:00Z", headline = "Headline U")

        runSync(listOf(a))
        runSync(listOf(a, u))
        runSync(listOf(a, u))

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val active = nm.activeNotifications
        assertEquals("Exactly 1 active notification overall", 1, active.size)

        val activeNotif = active.first()
        val expectedId = AlertNotificationHelper.notificationIdFor("fog-A", toronto)
        assertEquals("Notification ID matches chain notificationIdFor", expectedId, activeNotif.id)

        val extraText = activeNotif.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        assertEquals("Notification EXTRA_TEXT equals U's headline", "Headline U", extraText)

        val entries = runBlocking { AlertLogRepository.getAllEntries(context) }
        assertEquals("Exactly 1 log entry", 1, entries.size)

        assertEquals(
            "Silent update must set groupAlertBehavior to GROUP_ALERT_SUMMARY",
            Notification.GROUP_ALERT_SUMMARY,
            activeNotif.notification.groupAlertBehavior
        )
    }

    @Test
    fun testEscalationAlertsAgain() {
        shadowOf(context.applicationContext as android.app.Application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        seedOptedInSingleTab()
        runBlocking { AlertLogRepository.clearAll(context) }

        val a = fogAlert("fog-A", "Alert", emptyList(), "2024-01-01T00:00:00Z", severity = AlertSeverity.YELLOW, headline = "Yellow Headline A")
        val u = fogAlert("fog-U", "Update", listOf("fog-A"), "2024-01-01T01:00:00Z", severity = AlertSeverity.RED, headline = "Red Headline U")

        runSync(listOf(a))
        runSync(listOf(a, u))

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val active = nm.activeNotifications
        assertEquals("Exactly 1 active notification overall", 1, active.size)

        val activeNotif = active.first()
        val extraText = activeNotif.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        assertEquals("Notification EXTRA_TEXT equals U's headline", "Red Headline U", extraText)

        val entries = runBlocking { AlertLogRepository.getAllEntries(context) }
        assertEquals("Exactly 2 log entries", 2, entries.size)

        assertTrue(
            "Escalation notification groupAlertBehavior must not be GROUP_ALERT_SUMMARY",
            activeNotif.notification.groupAlertBehavior != Notification.GROUP_ALERT_SUMMARY
        )
    }

    @Test
    fun testCancelClearsNotificationAndCache() {
        shadowOf(context.applicationContext as android.app.Application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        seedOptedInSingleTab()
        runBlocking { AlertLogRepository.clearAll(context) }

        val a = fogAlert("fog-A", "Alert", emptyList(), "2024-01-01T00:00:00Z", headline = "Headline A")
        val u = fogAlert("fog-U", "Update", listOf("fog-A"), "2024-01-01T01:00:00Z", headline = "Headline U")
        val c = fogAlert("fog-C", "Cancel", listOf("fog-A"), "2024-01-01T02:00:00Z", headline = "Headline C")

        runSync(listOf(a))
        runSync(listOf(a, u))
        runSync(listOf(a, u, c))

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val active = nm.activeNotifications
        assertEquals("0 active notifications after cancel", 0, active.size)

        val cached = GlobalAlertCache.readAlertsForLocation(context, toronto)
        assertTrue("Cache must be empty after cancel", cached.isEmpty())
    }

    // ---------------------------------------------------------------------
    // Expiry (R3.2, N-12): an alert that expired leaves the notification shade
    // and the cache even when the fetch of that run fails.
    // ---------------------------------------------------------------------

    @Test
    fun testExpiredAlertLeavesShadeAndCacheWhenTheFetchFails() {
        shadowOf(context.applicationContext as android.app.Application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        seedOptedInSingleTab()

        val posted = alert("expiring-1", "Winter Storm Warning").copy(expires = "2099-01-01T00:00:00Z")
        AlertNotificationHelper.postUnifiedAlertNotification(context, posted, toronto)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertEquals("Sanity: the notification is shown", 1, nm.activeNotifications.size)

        // The same alert, so the same chain and notification id, now expired; raw JSON because writeAlertsForLocation would drop it.
        val expired = posted.copy(expires = "2020-01-01T00:00:00Z")
        val gson = GsonBuilder()
            .registerTypeAdapter(AlertSeverity::class.java, AlertSeverityTypeAdapter())
            .create()
        val key = GlobalAlertCache.cacheKey(toronto)
        val cachePrefs = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)
        cachePrefs.edit().putString(key, gson.toJson(GlobalAlertCache.CacheEntry(listOf(expired)))).commit()

        runBlocking { buildWorker(FakeProvider(AlertFetchResult.Failure(IOException("Network unreachable")))).doWork() }

        assertEquals("The notification of the expired alert must be gone", 0, nm.activeNotifications.size)
        assertFalse("The cache must hold no alert for the location", cachePrefs.contains(key))
    }

    @Test
    fun testExpiredUpdateIsCancelledByItsChainKey() {
        shadowOf(context.applicationContext as android.app.Application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        seedOptedInSingleTab()

        // An Update whose chain key is the original alert's id, not its own: its notification is posted under the chain key.
        val update = fogAlert("fog-U", "Update", listOf("fog-A"), "2024-01-01T01:00:00Z")
            .copy(expires = "2099-01-01T00:00:00Z", chainKey = "fog-A")
        AlertNotificationHelper.postUnifiedAlertNotification(context, update, toronto)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertEquals(
            "Sanity: the Update is shown under its chain key",
            AlertNotificationHelper.notificationIdFor("fog-A", toronto),
            nm.activeNotifications.single().id
        )

        // The same Update, now expired, as raw JSON because writeAlertsForLocation would drop it.
        val expired = update.copy(expires = "2020-01-01T00:00:00Z")
        val gson = GsonBuilder()
            .registerTypeAdapter(AlertSeverity::class.java, AlertSeverityTypeAdapter())
            .create()
        context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(GlobalAlertCache.cacheKey(toronto), gson.toJson(GlobalAlertCache.CacheEntry(listOf(expired))))
            .commit()

        runBlocking { buildWorker(FakeProvider(AlertFetchResult.Failure(IOException("Network unreachable")))).doWork() }

        assertEquals("The notification of the expired Update must be gone", 0, nm.activeNotifications.size)
    }

    @Test
    fun testLaterExpiryOfTheSameAlertIsRepostedSilentlyWithTheNewTimeout() {
        shadowOf(context.applicationContext as android.app.Application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        seedOptedInSingleTab()

        val cachedAlert = alert("x-1", "Winter Storm Warning").copy(expires = "2099-01-01T00:00:00Z")
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(cachedAlert))
        AlertNotificationHelper.postUnifiedAlertNotification(context, cachedAlert, toronto)
        runBlocking { AlertLogRepository.clearAll(context) }

        // The provider returns the same alert (same id) with a later expiry.
        val extended = cachedAlert.copy(expires = "2099-06-01T00:00:00Z")
        runBlocking { buildWorker(FakeProvider(AlertFetchResult.Success(listOf(extended)))).doWork() }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shown = nm.activeNotifications.single { it.id == AlertNotificationHelper.notificationIdFor("x-1", toronto) }
        val millisUntilNewExpiry = Duration.between(Instant.now(), Instant.parse("2099-06-01T00:00:00Z")).toMillis()
        assertEquals(
            "The timeout must follow the new expiry",
            millisUntilNewExpiry.toDouble(),
            shown.notification.timeoutAfter.toDouble(),
            60_000.0
        )
        assertEquals("No log entry may be added", 0, AlertLogRepository.getAllEntries(context).size)
        assertEquals(
            "The re-post must be silent",
            Notification.GROUP_ALERT_SUMMARY,
            shown.notification.groupAlertBehavior
        )
    }

    /**
     * "x-1" of [source] was cached with severity [before] and has expired; this sync brings the same id with severity [now], in
     * force. "sound" or "silent" for its notification, and the number of log entries.
     */
    private fun syncAfterExpiry(before: AlertSeverity, now: AlertSeverity, source: AlertSource = AlertSource.METEOALARM): String {
        shadowOf(context.applicationContext as android.app.Application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        seedOptedInSingleTab()
        runBlocking { AlertLogRepository.clearAll(context) }
        val expired = alert("x-1", "Wind").copy(source = source, severity = before, expires = "2020-01-01T00:00:00Z")
        val gson = GsonBuilder().registerTypeAdapter(AlertSeverity::class.java, AlertSeverityTypeAdapter()).create()
        context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(GlobalAlertCache.cacheKey(toronto), gson.toJson(GlobalAlertCache.CacheEntry(listOf(expired))))
            .commit()

        val (entries, cached) = runSync(listOf(expired.copy(severity = now, expires = "2099-01-01T00:00:00Z")))
        assertEquals(listOf("x-1"), cached)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val isSilent = nm.activeNotifications.single().notification.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY
        return "${if (isSilent) "silent" else "sound"}, ${entries.size} log entries"
    }

    // One message with an orange block and a yellow one that lasts longer; an ECCC alert whose expiry was moved.
    @Test
    fun testAlertThatExpiredInThisSyncComesBackSilently() {
        assertEquals("silent, 0 log entries", syncAfterExpiry(AlertSeverity.ORANGE, AlertSeverity.YELLOW))
        assertEquals("silent, 0 log entries", syncAfterExpiry(AlertSeverity.ORANGE, AlertSeverity.ORANGE, AlertSource.ECCC))
    }

    @Test
    fun testAlertThatExpiredInThisSyncAndIsMoreSevereNowSounds() {
        assertEquals("sound, 1 log entries", syncAfterExpiry(AlertSeverity.YELLOW, AlertSeverity.ORANGE))
        assertEquals("sound, 1 log entries", syncAfterExpiry(AlertSeverity.ORANGE, AlertSeverity.RED, AlertSource.ECCC))
    }

    // ---------------------------------------------------------------------
    // Two syncs at once (R3.13a, N-7): the periodic and the immediate sync
    // have different unique names, so WorkManager can run them together.
    // ---------------------------------------------------------------------

    /** Keeps every post, also when a later one replaces it under the same id. */
    @Implements(NotificationManager::class)
    class RecordingNotificationManager : ShadowNotificationManager() {
        @Implementation
        override fun notify(tag: String?, id: Int, notification: Notification) {
            posts.add(notification)
            super.notify(tag, id, notification)
        }

        companion object {
            val posts = CopyOnWriteArrayList<Notification>()
        }
    }

    /** Holds its first caller until a second one arrives, or for two seconds when none can. */
    private class MeetingProvider(private val result: AlertFetchResult) : AlertProvider {
        private val calls = AtomicInteger(0)
        private val secondCall = CompletableDeferred<Unit>()
        val firstCall = CompletableDeferred<Unit>()
        override val source: AlertSource get() = AlertSource.ECCC
        override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult {
            if (calls.incrementAndGet() == 1) {
                firstCall.complete(Unit)
                withTimeoutOrNull(2_000) { secondCall.await() }
            } else {
                secondCall.complete(Unit)
            }
            return result
        }
    }

    // The cache's locked write is enough for this one; KnownAlertSyncTest.optingOutWhileASyncWaitsStopsIt needs the mutex itself.
    @Test
    @Config(sdk = [34], shadows = [RecordingNotificationManager::class])
    fun testTwoSyncsAtOnceAlertAndLogOnce() {
        shadowOf(context.applicationContext as android.app.Application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        seedOptedInSingleTab()
        RecordingNotificationManager.posts.clear()

        val provider = MeetingProvider(AlertFetchResult.Success(listOf(alert("new-1", "Tornado Warning"))))
        val workers = List(2) { buildWorker(provider) }
        runBlocking {
            val first = async(Dispatchers.Default) { workers[0].doWork() }
            provider.firstCall.await()
            val second = async(Dispatchers.Default) { workers[1].doWork() }
            awaitAll(first, second)
        }

        val sounding = RecordingNotificationManager.posts.filter { it.groupAlertBehavior != Notification.GROUP_ALERT_SUMMARY }
        assertEquals(
            "(log entries, sounding notifications)",
            1 to 1,
            AlertLogRepository.getAllEntries(context).size to sounding.size
        )
    }

    // ---------------------------------------------------------------------
    // The immediate sync's request (R3.13a)
    // ---------------------------------------------------------------------

    /** Starts a WorkManager whose workers only record their input, so that nothing reaches the network. */
    private fun recordInputsOfStartedWork(): List<Data> {
        val inputs = CopyOnWriteArrayList<Data>()
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters
            ): ListenableWorker {
                inputs.add(workerParameters.inputData)
                return object : Worker(appContext, workerParameters) {
                    override fun doWork(): Result = Result.success()
                }
            }
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setWorkerFactory(factory).build())
        return inputs
    }

    private fun immediateSyncs(): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork("GlobalAlertImmediateSyncWork").get()

    /** Asks for a sync that knows [known], by place, lets it run once its constraints are met, and returns the input it got. */
    private fun inputOfImmediateSync(vararg known: Pair<String, Map<String, KnownAlert>>): Data {
        val inputs = recordInputsOfStartedWork()
        AlertSyncWorker.runImmediateSync(context, mapOf(*known))
        val request = immediateSyncs().single()
        assertEquals("The sync must wait for a network", NetworkType.CONNECTED, request.constraints.requiredNetworkType)
        assertEquals(WorkInfo.State.ENQUEUED, request.state)
        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(request.id)
        return inputs.single()
    }

    @Test
    fun testImmediateSyncKeepsItsInputUnderTheWorkManagerLimit() {
        // WorkManager refuses input data over 10,240 bytes (Data.MAX_DATA_BYTES).
        val longIds = (1..1_000).map { it.toString().padStart(40, '0') }
        val longInput = inputOfImmediateSync("A" to longIds.associateWith { KnownAlert(AlertSeverity.ORANGE, 4_070_908_800) })
        assertTrue("${longInput.toByteArray().size} bytes", longInput.toByteArray().size < 10_240)
        val passedOn = longInput.getStringArray(KnownAlerts.KEY)!!.toList()
        val given = longIds.map { "ORANGE:4070908800:$it" }
        assertEquals("PLACE:A", passedOn.first())
        assertTrue("Some alerts must be passed on, and only given ones", passedOn.size > 1 && given.containsAll(passedOn.drop(1)))
        assertTrue("At most 8,000 bytes of alerts", passedOn.sumOf { it.toByteArray().size } <= 8_000)
    }

    @Test
    fun testImmediateSyncAcceptsManyShortIds() {
        val shortInput = inputOfImmediateSync("A" to (1..9_000).associate { it.toString() to KnownAlert(AlertSeverity.RED, null) })
        assertTrue("${shortInput.toByteArray().size} bytes", shortInput.toByteArray().size < 10_240)
    }

    @Test
    fun testImmediateSyncAcceptsManyIdsOfFourByteCharacters() {
        // Ten characters outside the Basic Multilingual Plane, different for each id: 40 bytes in UTF-8, 60 in WorkManager's form.
        val ids = (0 until 2_000).map { n -> n.toString().padStart(10, '0').map { String(Character.toChars(0x1F300 + it.digitToInt())) }.joinToString("") }
        val input = inputOfImmediateSync("A" to ids.associateWith { KnownAlert(AlertSeverity.RED, null) })
        assertTrue("${input.toByteArray().size} bytes", input.toByteArray().size < 10_240)
    }

    @Test
    fun testImmediateSyncPassesOnEveryIdOfEachPlaceWhenTheyFit() {
        val input = inputOfImmediateSync(
            "A" to mapOf("urn:a-1" to KnownAlert(AlertSeverity.YELLOW, 1_800_000_000), "b-2" to KnownAlert(AlertSeverity.RED, null)),
            "B" to mapOf("b-2" to KnownAlert(AlertSeverity.INFO, 1_800_000_001))
        )
        assertEquals(
            listOf("PLACE:A", "YELLOW:1800000000:urn:a-1", "RED::b-2", "PLACE:B", "INFO:1800000001:b-2"),
            input.getStringArray(KnownAlerts.KEY)!!.toList()
        )
    }

    @Test
    fun testImmediateSyncKeepsTheFirstIdsOfEveryPlaceWhenThereAreTooMany() {
        val input = inputOfImmediateSync(
            "A" to (1..1_000).associate { it.toString().padStart(40, '0') to KnownAlert(AlertSeverity.RED, null) },
            "B" to mapOf("b-1" to KnownAlert(AlertSeverity.RED, null))
        )
        val passedOn = input.getStringArray(KnownAlerts.KEY)!!.toList()
        assertEquals(listOf("PLACE:B", "RED::b-1"), passedOn.takeLast(2))
    }

    @Test
    fun testSecondImmediateSyncWaitsForTheFirstInsteadOfCancellingIt() {
        recordInputsOfStartedWork()
        AlertSyncWorker.runImmediateSync(context)
        val first = immediateSyncs().single().id
        AlertSyncWorker.runImmediateSync(context)

        val states = immediateSyncs().associate { it.id to it.state }
        assertEquals("Both requests must be kept", 2, states.size)
        assertEquals(WorkInfo.State.ENQUEUED, states[first])
        assertEquals(setOf(WorkInfo.State.BLOCKED), states.filterKeys { it != first }.values.toSet())
    }
}
