// Proves how a sync treats alerts the user already knew before the cache was cleared (R3.13a, N-8).
package com.weatherapp.libre.alerts.workers

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.google.gson.Gson
import com.weatherapp.libre.CacheInspector
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.AlertLogRepository
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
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
import java.io.IOException
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KnownAlertSyncTest {

    private lateinit var context: Context
    private lateinit var notificationManager: NotificationManager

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

    private val ottawa = toronto.copy(id = 1002L, name = "Ottawa", latitude = 45.4215, longitude = -75.6972)

    /** Returns [alerts] on every fetch, or a failure when null, after running [duringFetch]. */
    private class FakeProvider(
        private val alerts: List<UnifiedAlert>?,
        private val duringFetch: suspend () -> Unit = {}
    ) : AlertProvider {
        val fetches = AtomicInteger(0)
        override val source: AlertSource get() = AlertSource.ECCC
        override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult {
            fetches.incrementAndGet()
            duringFetch()
            return if (alerts == null) AlertFetchResult.Failure(IOException("down")) else AlertFetchResult.Success(alerts)
        }
    }

    private fun alert(
        id: String,
        severity: AlertSeverity = AlertSeverity.ORANGE,
        references: List<String> = emptyList()
    ): UnifiedAlert = UnifiedAlert(
        id = id,
        source = AlertSource.ECCC,
        locationLat = toronto.latitude,
        locationLon = toronto.longitude,
        severity = severity,
        eventNative = "Blizzard Warning",
        headline = id,
        description = null,
        instruction = null,
        onset = null,
        expires = "2099-01-01T00:00:00Z",
        areaDesc = "Toronto",
        msgType = if (references.isEmpty()) "Alert" else "Update",
        references = references,
        sent = if (references.isEmpty()) "2024-01-01T00:00:00Z" else "2024-01-01T01:00:00Z"
    )

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val prefs = LocationPreferences(context)
        prefs.saveTabCount(1)
        prefs.saveTabLocation(0, toronto)
        prefs.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
    }

    private fun worker(provider: AlertProvider, input: Data = Data.EMPTY): AlertSyncWorker {
        // A first attempt, as WorkManager counts them (the builder's own default is 1): only that one asks for a retry.
        val worker = TestListenableWorkerBuilder.from(context, AlertSyncWorker::class.java)
            .setInputData(input)
            .setRunAttemptCount(0)
            .build()
        worker.providerOverride = provider
        return worker
    }

    private fun sync(provider: AlertProvider, input: Data): ListenableWorker.Result =
        runBlocking { worker(provider, input).doWork() }

    /** The input of a sync that knows [known] at [location], without an expiry. */
    private fun knownInput(location: LocationItem, vararg known: Pair<String, AlertSeverity>): Data =
        KnownAlerts.toInput(mapOf(GlobalAlertCache.cacheKey(location) to known.associate { (id, severity) -> id to KnownAlert(severity, null) }))

    /**
     * Clears the cache as the button in the settings does, and returns the input that its sync would get. With
     * [knownExpireMeanwhile], the expiry of every known alert that has one is over before the sync runs.
     */
    private fun clearCache(knownExpireMeanwhile: Boolean = false): Data {
        var input = Data.EMPTY
        CacheInspector.clearWeatherCache(context, LocationPreferences(context)) { _, known ->
            val aSecondAgo = Instant.now().epochSecond - 1
            input = KnownAlerts.toInput(
                if (!knownExpireMeanwhile) known
                else known.mapValues { (_, alerts) -> alerts.mapValues { (_, a) -> a.copy(expiresAt = a.expiresAt?.let { aSecondAgo }) } }
            )
        }
        return input
    }

    private fun logSize(): Int = AlertLogRepository.getAllEntries(context).size

    /** The headline (the alert's id) of each notification on the phone, and whether it was posted silently. */
    private fun shown(): Map<String, Boolean> = notificationManager.activeNotifications.associate {
        it.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString() to
            (it.notification.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY)
    }

    /** Whether the notification of [chainKey] at [location] was posted silently; fails when there is none. */
    private fun silentAt(location: LocationItem, chainKey: String): Boolean {
        val id = AlertNotificationHelper.notificationIdFor(chainKey, location)
        return notificationManager.activeNotifications.single { it.id == id }
            .notification.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY
    }

    /** Syncs [incoming] with [known] at Toronto as input and returns (posted silently, number of log entries). */
    private fun syncKnowing(incoming: UnifiedAlert, vararg known: Pair<String, AlertSeverity>): Pair<Boolean, Int> {
        sync(FakeProvider(listOf(incoming)), knownInput(toronto, *known))
        return shown().values.single() to logSize()
    }

    private fun addOttawaTab() {
        val prefs = LocationPreferences(context)
        prefs.saveTabCount(2)
        prefs.saveTabLocation(1, ottawa)
    }

    @Test
    fun knownAlertComesBackSilentlyAndUnlogged() {
        assertEquals(true to 0, syncKnowing(alert("known-1"), "known-1" to AlertSeverity.ORANGE))
    }

    @Test
    fun laterMessageOfAKnownAlertComesBackSilentlyAndUnlogged() {
        val update = alert("known-2", references = listOf("known-1"))
        assertEquals(true to 0, syncKnowing(update, "known-1" to AlertSeverity.ORANGE))
    }

    @Test
    fun alertOfAKnownChainKeyComesBackSilentlyAndUnlogged() {
        val update = alert("known-2").copy(chainKey = "known-1")
        assertEquals(true to 0, syncKnowing(update, "known-1" to AlertSeverity.ORANGE))
    }

    @Test
    fun alertSoundsAndIsLoggedWhenNothingIsKnown() {
        sync(FakeProvider(listOf(alert("new-1"))), Data.EMPTY)
        assertEquals(mapOf("new-1" to false) to 1, shown() to logSize())
    }

    @Test
    fun alertSoundsAndIsLoggedWhenOnlyAnotherIsKnown() {
        assertEquals(false to 1, syncKnowing(alert("new-1"), "known-1" to AlertSeverity.ORANGE))
    }

    @Test
    fun knownAlertSoundsAndIsLoggedWhenItsSeverityRose() {
        assertEquals(false to 1, syncKnowing(alert("known-1", AlertSeverity.ORANGE), "known-1" to AlertSeverity.YELLOW))
    }

    @Test
    fun knownAlertIsSilentWhenItsSeverityFell() {
        assertEquals(true to 0, syncKnowing(alert("known-1", AlertSeverity.YELLOW), "known-1" to AlertSeverity.ORANGE))
    }

    @Test
    fun theHighestKnownSeverityOfTheChainCounts() {
        val update = alert("known-2", AlertSeverity.ORANGE, references = listOf("known-1"))
        assertEquals(
            true to 0,
            syncKnowing(update, "known-1" to AlertSeverity.ORANGE, "known-2" to AlertSeverity.YELLOW)
        )
    }

    @Test
    fun knownAlertAlreadyInTheCacheGetsItsNotificationBackSilently() {
        val cached = alert("known-1")
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(cached))
        assertEquals("Sanity: no notification is shown", emptyMap<String, Boolean>(), shown())

        assertEquals(true to 0, syncKnowing(cached, "known-1" to AlertSeverity.ORANGE))
    }

    @Test
    fun knownAlertStillSoundsWhenItRisesAboveThePreviousCache() {
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(alert("known-1", AlertSeverity.YELLOW)))
        val worse = alert("known-2", AlertSeverity.RED, references = listOf("known-1"))
        assertEquals(false to 1, syncKnowing(worse, "known-1" to AlertSeverity.RED))
    }

    /** A sync under which the user clears the cache; returns the input that the clear's own sync would get. */
    private fun clearDuringASyncOf(warning: UnifiedAlert): Data {
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(warning))
        AlertNotificationHelper.postUnifiedAlertNotification(context, warning, toronto)
        var handedOn = Data.EMPTY
        sync(FakeProvider(listOf(warning)) { handedOn = clearCache() }, Data.EMPTY)
        return handedOn
    }

    @Test
    fun clearingDuringARunningSyncDoesNotLoseTheNotification() {
        val warning = alert("known-1")
        val handedOn = clearDuringASyncOf(warning)
        sync(FakeProvider(listOf(warning)), handedOn)

        // The running sync found an empty cache, so it logged the warning once more.
        assertEquals(mapOf("known-1" to true) to 1, shown() to logSize())
    }

    @Test
    fun clearingDuringARunningSyncDoesNotLoseTheNotificationWhenTheNextSyncFails() {
        val handedOn = clearDuringASyncOf(alert("known-1"))
        assertEquals("After the running sync", setOf("known-1"), shown().keys)

        repeat(2) { sync(FakeProvider(alerts = null), handedOn) }
        assertEquals("After the failed ones", setOf("known-1"), shown().keys)
    }

    @Test
    fun aRiseAtOnePlaceSoundsAlthoughAnotherPlaceKnewTheHigherSeverity() {
        addOttawaTab()
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(alert("w1", AlertSeverity.RED)))
        GlobalAlertCache.writeAlertsForLocation(context, ottawa, listOf(alert("w1", AlertSeverity.YELLOW)))

        sync(FakeProvider(listOf(alert("w1", AlertSeverity.RED))), clearCache())

        assertTrue("Toronto knew it at RED", silentAt(toronto, "w1"))
        assertFalse("Ottawa knew it at YELLOW only", silentAt(ottawa, "w1"))
        assertEquals(1, logSize())
    }

    @Test
    fun aNewPlaceSoundsAlthoughAnotherPlaceKnewTheAlert() {
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(alert("w1")))
        val handedOn = clearCache()
        addOttawaTab()

        sync(FakeProvider(listOf(alert("w1"))), handedOn)

        assertTrue("Toronto knew it", silentAt(toronto, "w1"))
        assertFalse("Ottawa is new", silentAt(ottawa, "w1"))
        assertEquals(1, logSize())
    }

    @Test
    fun aLaterMessageOfAnExpiredAlertSounds() {
        // Raw JSON, because the app's own write would drop the expired alert.
        val expired = GlobalAlertCache.CacheEntry(listOf(alert("w1").copy(expires = "2020-01-01T00:00:00Z")))
        context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(GlobalAlertCache.cacheKey(toronto), Gson().toJson(expired)).commit()

        sync(FakeProvider(listOf(alert("w2", references = listOf("w1")))), clearCache())

        assertEquals(mapOf("w2" to false) to 1, shown() to logSize())
    }

    /** RED [cached] is active; the user clears while offline; its expiry, if any, passes; then the sync gets a RED update of it. */
    private fun syncAnUpdateLongAfterClearing(cached: UnifiedAlert): Pair<Map<String, Boolean>, Int> {
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(cached))
        val handedOn = clearCache(knownExpireMeanwhile = true)
        sync(FakeProvider(listOf(alert("w2", AlertSeverity.RED, references = listOf(cached.id)))), handedOn)
        return shown() to logSize()
    }

    @Test
    fun anUpdateSoundsWhenTheKnownAlertExpiredBeforeTheSync() {
        assertEquals(mapOf("w2" to false) to 1, syncAnUpdateLongAfterClearing(alert("w1", AlertSeverity.RED)))
    }

    @Test
    fun anUpdateOfAKnownAlertWithoutExpiryStaysSilent() {
        assertEquals(mapOf("w2" to true) to 0, syncAnUpdateLongAfterClearing(alert("w1", AlertSeverity.RED).copy(expires = null)))
    }

    @Test
    fun aKnownIdMayContainColons() {
        val id = "urn:oid:2.49.0.1.124::RED:1:"
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(alert(id)))
        sync(FakeProvider(listOf(alert(id))), clearCache())
        assertEquals("With an expiry", mapOf(id to true) to 0, shown() to logSize())

        clearCache()
        assertEquals("Sanity: cleared", emptyMap<String, Boolean>(), shown())
        assertEquals("Without one", true to 0, syncKnowing(alert(id), id to AlertSeverity.ORANGE))
    }

    @Test
    fun anUpdateOfAnAlertThatExpiresDuringTheFetchIsSilent() {
        val original = alert("w1")
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(original))
        val provider = FakeProvider(listOf(alert("w2", references = listOf("w1")))) {
            // Time passes: the cached alert is now one that has expired.
            val expired = GlobalAlertCache.CacheEntry(listOf(original.copy(expires = "2020-01-01T00:00:00Z", chainKey = "w1")))
            context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(GlobalAlertCache.cacheKey(toronto), Gson().toJson(expired)).commit()
        }

        sync(provider, Data.EMPTY)

        assertEquals(mapOf("w2" to true) to 0, shown() to logSize())
    }

    @Test
    fun aKnownRiseWithANewExpiryKeepsItsSound() {
        // It rises and gets a new expiry in one message: the silent post for the new expiry must not replace the one with sound.
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(alert("known-1", AlertSeverity.YELLOW)))
        val risen = alert("known-1", AlertSeverity.RED).copy(expires = "2099-06-01T00:00:00Z")
        assertEquals(false to 1, syncKnowing(risen, "known-1" to AlertSeverity.YELLOW))
    }

    @Test
    fun aRiseThatASyncSinceTheClearHasCachedIsSilentAlsoWithANewExpiry() {
        // That sync has announced it: what was known before the clear makes no second sound.
        val cached = alert("known-1", AlertSeverity.RED)
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(cached))
        val extended = cached.copy(expires = "2099-06-01T00:00:00Z")
        assertEquals(true to 0, syncKnowing(extended, "known-1" to AlertSeverity.YELLOW))
    }

    @Test
    fun optingOutWhileASyncWaitsStopsIt() = runBlocking {
        val userOptedOut = CompletableDeferred<Unit>()
        val running = worker(FakeProvider(alerts = null) { userOptedOut.await() })
        val waitingProvider = FakeProvider(listOf(alert("new-1")))
        val waiting = worker(waitingProvider)

        // UNDISPATCHED: each runs until it first waits, so the second one is past its first consent check, at the mutex.
        val first = async(start = CoroutineStart.UNDISPATCHED) { running.doWork() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { waiting.doWork() }
        LocationPreferences(context).saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
        userOptedOut.complete(Unit)
        first.await()

        assertEquals(ListenableWorker.Result.success(), second.await())
        assertEquals("(fetches, log entries)", 0 to 0, waitingProvider.fetches.get() to logSize())
        assertEquals(emptyMap<String, Boolean>(), shown())
    }

    @Test
    fun optingOutDuringAFetchDropsWhatItReturns() {
        addOttawaTab()
        val provider = FakeProvider(listOf(alert("new-1"))) {
            LocationPreferences(context).saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
        }

        assertEquals(ListenableWorker.Result.success(), sync(provider, Data.EMPTY))

        assertEquals("(fetches, log entries)", 1 to 0, provider.fetches.get() to logSize())
        assertEquals(emptyMap<String, Boolean>(), shown())
        assertEquals(emptyList<UnifiedAlert>(), GlobalAlertCache.readAlertsForLocation(context, toronto))
    }

    /** Syncs a RED alert with [known] as input and Toronto on two tabs; returns (fetches, sounding posts, log entries). */
    private fun syncOnePlaceOnTwoTabs(known: Data): Triple<Int, Int, Int> {
        val prefs = LocationPreferences(context)
        prefs.saveTabCount(2)
        prefs.saveTabLocation(1, toronto.copy(id = 1003L, name = "Home"))
        AlertSyncWorkerTest.RecordingNotificationManager.posts.clear()
        val provider = FakeProvider(listOf(alert("w1", AlertSeverity.RED)))
        sync(provider, known)
        val sounding = AlertSyncWorkerTest.RecordingNotificationManager.posts
            .count { it.groupAlertBehavior != Notification.GROUP_ALERT_SUMMARY }
        return Triple(provider.fetches.get(), sounding, logSize())
    }

    @Test
    @Config(sdk = [34], shadows = [AlertSyncWorkerTest.RecordingNotificationManager::class])
    fun aKnownRiseAtOnePlaceOnTwoTabsSoundsOnce() {
        assertEquals(Triple(1, 1, 1), syncOnePlaceOnTwoTabs(knownInput(toronto, "w1" to AlertSeverity.YELLOW)))
    }

    @Test
    @Config(sdk = [34], shadows = [AlertSyncWorkerTest.RecordingNotificationManager::class])
    fun aNewAlertAtOnePlaceOnTwoTabsSoundsOnce() {
        assertEquals(Triple(1, 1, 1), syncOnePlaceOnTwoTabs(Data.EMPTY))
    }

    /** Answers the fetches with [results], one after the other, and records the places asked for. */
    private class ScriptedProvider(private vararg val results: AlertFetchResult) : AlertProvider {
        val places = mutableListOf<String>()
        override val source: AlertSource get() = AlertSource.ECCC
        override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult {
            places.add(location.name)
            return results[places.size - 1]
        }
    }

    private val failure = AlertFetchResult.Failure(IOException("down"))

    /** Toronto on the first two tabs, Ottawa on the third. */
    private fun saveTorontoTwiceAndOttawa() {
        val prefs = LocationPreferences(context)
        prefs.saveTabCount(3)
        prefs.saveTabLocation(1, toronto.copy(id = 1003L, name = "Home"))
        prefs.saveTabLocation(2, ottawa)
    }

    @Test
    @Config(sdk = [34], shadows = [AlertSyncWorkerTest.RecordingNotificationManager::class])
    fun aSecondTabOfAPlaceTriesAgainWhenTheFirstFetchFails() {
        saveTorontoTwiceAndOttawa()
        AlertSyncWorkerTest.RecordingNotificationManager.posts.clear()
        val provider = ScriptedProvider(
            failure,
            AlertFetchResult.Success(listOf(alert("w1"))),
            AlertFetchResult.Success(emptyList())
        )

        assertEquals(ListenableWorker.Result.success(), sync(provider, Data.EMPTY))

        assertEquals(listOf("Toronto", "Home", "Ottawa"), provider.places)
        assertFalse("Posted with sound", silentAt(toronto, "w1"))
        assertEquals("(posts, log entries)", 1 to 1, AlertSyncWorkerTest.RecordingNotificationManager.posts.size to logSize())
    }

    @Test
    fun whenBothTabsOfAPlaceFailTheRunRetriesOnlyIfNoOtherPlaceSucceeded() {
        saveTorontoTwiceAndOttawa()

        val allFail = ScriptedProvider(failure, failure, failure)
        assertEquals(ListenableWorker.Result.retry(), sync(allFail, Data.EMPTY))
        assertEquals(listOf("Toronto", "Home", "Ottawa"), allFail.places)

        val ottawaSucceeds = ScriptedProvider(failure, failure, AlertFetchResult.Success(emptyList()))
        assertEquals(ListenableWorker.Result.success(), sync(ottawaSucceeds, Data.EMPTY))
    }

    /** An entry of the sync's input without the mark reads as no emergency. */
    @Test
    fun anEmergencyKeepsItsMarkOnTheWayToTheSync() {
        val known = mapOf(
            "P" to mapOf("urn:a" to KnownAlert(AlertSeverity.RED, 1_800_000_000, isEmergency = true), "b" to KnownAlert(AlertSeverity.RED, null, isEmergency = true)),
            "Q" to mapOf("urn:a" to KnownAlert(AlertSeverity.RED, null))
        )
        val input = KnownAlerts.toInput(known)

        assertEquals(
            listOf("PLACE:P", "RED!:1800000000:urn:a", "RED!::b", "PLACE:Q", "RED::urn:a"),
            input.getStringArray(KnownAlerts.KEY)!!.toList()
        )
        assertEquals(known, KnownAlerts.fromInput(input))
    }

    @Test
    fun malformedKnownEntriesAreIgnored() {
        val valid = knownInput(toronto, "known-1" to AlertSeverity.ORANGE).getStringArray(KnownAlerts.KEY)!!
        val entries = arrayOf(
            "ORANGE::before-any-place", *valid, "no-severity", "", ":", "::", "PURPLE::wrong-severity", "ORANGE:no-expiry-part",
            "ORANGE:soon:wrong-expiry", "ORANGE::", "PLACE:", "ORANGE::no-place"
        )
        val strangers = listOf("before-any-place", "no-severity", "wrong-severity", "no-expiry-part", "wrong-expiry", "no-place")

        val result = sync(
            FakeProvider((strangers + "known-1").map { alert(it) }),
            workDataOf(KnownAlerts.KEY to entries)
        )

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(strangers.associateWith { false } + ("known-1" to true), shown())
        assertEquals(strangers.size, logSize())
    }
}
