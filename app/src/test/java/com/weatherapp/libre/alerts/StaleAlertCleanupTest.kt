// Proves that stale alerts leave the banner and the notification shade: the next expiry, and the clean-up after a sync (R3.15).
package com.weatherapp.libre.alerts

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.gson.Gson
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import com.weatherapp.libre.databinding.ActivityMainBinding
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationManager
import java.io.IOException
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StaleAlertCleanupTest {

    private lateinit var context: Context
    private lateinit var prefs: LocationPreferences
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
    private val paris = LocationItem(
        id = 1003L,
        name = "Paris",
        admin1 = "Ile-de-France",
        country = "France",
        countryCode = "FR",
        latitude = 48.8566,
        longitude = 2.3522
    )

    /** Runs [beforePost] ahead of each post, to act between the sync's write to the cache and its notification; [beforeCancel] likewise. */
    @Implements(NotificationManager::class)
    class HookedNotificationManager : ShadowNotificationManager() {
        @Implementation
        override fun notify(tag: String?, id: Int, notification: Notification) {
            beforePost()
            super.notify(tag, id, notification)
        }

        @Implementation
        override fun cancel(tag: String?, id: Int) {
            beforeCancel()
            super.cancel(tag, id)
        }

        companion object {
            var beforePost: () -> Unit = {}
            var beforeCancel: () -> Unit = {}
        }
    }

    private fun alert(id: String, severity: AlertSeverity = AlertSeverity.ORANGE, expires: String? = "2099-01-01T00:00:00Z") =
        UnifiedAlert(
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
            expires = expires,
            areaDesc = null
        )

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        HookedNotificationManager.beforePost = {}
        HookedNotificationManager.beforeCancel = {}
        prefs = LocationPreferences(context)
        prefs.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        saveTabs(toronto)
    }

    private fun saveTabs(vararg places: LocationItem) {
        prefs.saveTabCount(places.size)
        places.forEachIndexed { i, place -> prefs.saveTabLocation(i, place) }
    }

    private fun cacheAndPost(alert: UnifiedAlert, location: LocationItem) {
        GlobalAlertCache.writeAlertsForLocation(context, location, listOf(alert))
        AlertNotificationHelper.postUnifiedAlertNotification(context, alert, location)
    }

    /** Runs one sync whose fetch returns what [fetch] gives for each place. */
    private fun sync(fetch: (LocationItem) -> AlertFetchResult) {
        val worker = TestListenableWorkerBuilder.from(context, AlertSyncWorker::class.java).build()
        worker.providerOverride = object : AlertProvider {
            override val source: AlertSource get() = AlertSource.ECCC
            override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult = fetch(location)
        }
        runBlocking { worker.doWork() }
    }

    private val failure = AlertFetchResult.Failure(IOException("down"))

    private fun shownIds(): Set<Int> = notificationManager.activeNotifications.map { it.id }.toSet()

    private fun idOf(chainKey: String, location: LocationItem) = AlertNotificationHelper.notificationIdFor(chainKey, location)

    // ---------------------------------------------------------------------
    // The next expiry (N-17)
    // ---------------------------------------------------------------------

    @Test
    fun nextExpiryIsTheEarliestOneStillToCome() {
        val t = Instant.parse("2026-12-15T00:00:00Z")
        // Raw JSON, because the app's own write drops what has expired by the real clock.
        val entry = GlobalAlertCache.CacheEntry(
            listOf(
                alert("in-2h", expires = "2026-12-15T02:00:00Z"),
                alert("in-1h", expires = "2026-12-15T03:00:00+02:00"),
                alert("past", expires = "2026-12-14T23:00:00Z"),
                alert("none", expires = null),
                alert("unreadable", expires = "soon")
            )
        )
        context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(GlobalAlertCache.cacheKey(toronto), Gson().toJson(entry)).commit()

        assertEquals(t.plusSeconds(3_600), GlobalAlertCache.nextExpiry(context, toronto, t))
        assertEquals("An expiry at now is over", t.plusSeconds(7_200), GlobalAlertCache.nextExpiry(context, toronto, t.plusSeconds(3_600)))
        assertNull("All expired", GlobalAlertCache.nextExpiry(context, toronto, t.plusSeconds(7_200)))
        assertNull("Nothing cached", GlobalAlertCache.nextExpiry(context, ottawa, t))
    }

    // ---------------------------------------------------------------------
    // The clean-up after a sync (N-18)
    // ---------------------------------------------------------------------

    /** Posts a backed alert, two that nothing backs and one on another channel; returns the ids left after a sync, and the expected ones. */
    private fun idsLeftAfterASyncReturning(result: (UnifiedAlert) -> AlertFetchResult): Pair<Set<Int>, Set<Int>> {
        val backed = alert("A")
        cacheAndPost(backed, toronto)
        AlertNotificationHelper.postUnifiedAlertNotification(context, alert("removed-tab"), ottawa)
        AlertNotificationHelper.postUnifiedAlertNotification(context, alert("left-the-cache", AlertSeverity.YELLOW), toronto)
        notificationManager.createNotificationChannel(NotificationChannel("other", "Other", NotificationManager.IMPORTANCE_DEFAULT))
        notificationManager.notify(7, NotificationCompat.Builder(context, "other").setSmallIcon(R.drawable.ic_map_pin).build())
        assertEquals(
            "Sanity: four notifications, on all three channels",
            4 to setOf(AlertNotificationHelper.CHANNEL_SEVERE_ID, AlertNotificationHelper.CHANNEL_DEFAULT_ID, "other"),
            shownIds().size to notificationManager.activeNotifications.map { it.notification.channelId }.toSet()
        )

        sync { result(backed) }
        return shownIds() to setOf(idOf("A", toronto), 7)
    }

    @Test
    fun aSuccessfulSyncCancelsOnlyTheAlertNotificationsThatNothingBacks() {
        val (left, expected) = idsLeftAfterASyncReturning { AlertFetchResult.Success(listOf(it)) }
        assertEquals(expected, left)
    }

    @Test
    fun aFailedSyncCancelsOnlyTheAlertNotificationsThatNothingBacks() {
        val (left, expected) = idsLeftAfterASyncReturning { failure }
        assertEquals(expected, left)
    }

    @Test
    fun aFailedTabKeepsItsNotificationAndANewAlertKeepsTheOneJustPosted() {
        saveTabs(toronto, ottawa)
        cacheAndPost(alert("cached"), toronto)

        sync { if (it.name == "Ottawa") AlertFetchResult.Success(listOf(alert("new"))) else failure }

        assertEquals(setOf(idOf("cached", toronto), idOf("new", ottawa)), shownIds())
    }

    @Test
    fun aTestAlertFromTheDebugHarnessCountsAsBacked() {
        saveTabs(toronto, paris)
        val injected = runBlocking {
            GlobalAlertTestHarness.injectEcccTestFixture(
                context, GlobalAlertTestHarness.EcccTestFixture.TORNADO_WARNING, listOf(toronto), "America/Toronto"
            ) + GlobalAlertTestHarness.injectGlobalTestFixture(
                context, GlobalAlertTestHarness.GlobalTestFixture.RED_WIND, listOf(paris), "Europe/Paris"
            )
        }
        assertEquals("Sanity: one test alert at each place", 2, injected.size)
        val shown = shownIds()
        assertEquals("Sanity: both are shown", 2, shown.size)

        sync { AlertFetchResult.Success(emptyList()) }

        assertEquals(shown, shownIds())
    }

    @Test
    fun optingOutDuringTheFetchLeavesTheShadeAsItIs() {
        AlertNotificationHelper.postUnifiedAlertNotification(context, alert("removed-tab"), ottawa)

        sync {
            prefs.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
            AlertFetchResult.Success(emptyList())
        }

        assertEquals(setOf(idOf("removed-tab", ottawa)), shownIds())
    }

    @Test
    @Config(sdk = [34], shadows = [HookedNotificationManager::class])
    fun optingOutAfterTheLastFetchLeavesTheShadeAsItIs() {
        AlertNotificationHelper.postUnifiedAlertNotification(context, alert("removed-tab"), ottawa)
        HookedNotificationManager.beforePost = { prefs.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT) }

        sync { AlertFetchResult.Success(listOf(alert("new"))) }

        assertEquals(setOf(idOf("removed-tab", ottawa), idOf("new", toronto)), shownIds())
    }

    @Test
    @Config(sdk = [34], shadows = [HookedNotificationManager::class])
    fun clearingTheCacheJustBeforeThePostDoesNotCostTheNotification() {
        HookedNotificationManager.beforePost = { GlobalAlertCache.clearAll(context) }

        sync { AlertFetchResult.Success(listOf(alert("new"))) }

        assertEquals("Sanity: the cache is empty", 0, GlobalAlertCache.readAlertsForLocation(context, toronto).size)
        assertEquals(setOf(idOf("new", toronto)), shownIds())
    }

    // ---------------------------------------------------------------------
    // A place that is no longer a tab leaves the cache too, so that it alerts like a new one when it comes back
    // ---------------------------------------------------------------------

    private val cachePrefs get() = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)

    private fun isCached(location: LocationItem) = cachePrefs.contains(GlobalAlertCache.cacheKey(location))

    private fun bannerShownAt(location: LocationItem): Boolean {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        AlertBannerManager(activity, binding, LocationPreferences(activity)).updateAlertBanner(location)
        return binding.layoutAlertBanner.root.visibility == View.VISIBLE
    }

    /** Ottawa, with a warning in force, stops being a tab by [remove] and is one again after [addBack], with a sync after each. */
    private fun assertOttawaAlertsAgainAfter(remove: () -> Unit, addBack: () -> Unit) {
        val fetch = { place: LocationItem ->
            AlertFetchResult.Success(if (place.name == "Ottawa") listOf(alert("warning")) else emptyList())
        }
        sync(fetch)
        assertEquals("Sanity: shown while a tab", setOf(idOf("warning", ottawa)), shownIds())

        remove()
        sync(fetch)
        assertEquals("(shown, cached) once removed", emptySet<Int>() to false, shownIds() to isCached(ottawa))

        addBack()
        sync(fetch)
        assertEquals("Shown once it is back", setOf(idOf("warning", ottawa)), shownIds())
        assertTrue("And on the banner", bannerShownAt(ottawa))
    }

    @Test
    fun aTabRemovedAndAddedBackAlertsAgain() {
        saveTabs(toronto, ottawa)
        assertOttawaAlertsAgainAfter(remove = { prefs.saveTabCount(1) }, addBack = { prefs.saveTabCount(2) })
    }

    @Test
    fun aTabChangedToAnotherPlaceAndBackAlertsAgain() {
        saveTabs(ottawa)
        assertOttawaAlertsAgainAfter(remove = { saveTabs(toronto) }, addBack = { saveTabs(ottawa) })
    }

    @Test
    fun aPlaceStillOnAnotherTabKeepsItsCacheEntryAndNotification() {
        saveTabs(ottawa, toronto, ottawa)
        cacheAndPost(alert("warning"), ottawa)
        saveTabs(toronto, ottawa)

        sync { failureUnless(it, toronto) }

        assertEquals(setOf(idOf("warning", ottawa)) to true, shownIds() to isCached(ottawa))
    }

    @Test
    fun aTabAddedDuringTheRunKeepsItsCacheEntryAndNotification() {
        cacheAndPost(alert("warning"), ottawa)

        sync {
            saveTabs(toronto, ottawa)
            AlertFetchResult.Success(emptyList())
        }

        assertEquals(setOf(idOf("warning", ottawa)) to true, shownIds() to isCached(ottawa))
    }

    @Test
    @Config(sdk = [34], shadows = [HookedNotificationManager::class])
    fun aFormerTabsCacheEntryGoesBeforeItsNotification() {
        cacheAndPost(alert("removed-tab"), ottawa)
        val cachedAtCancel = mutableListOf<Boolean>()
        HookedNotificationManager.beforeCancel = { cachedAtCancel.add(isCached(ottawa)) }

        sync { AlertFetchResult.Success(emptyList()) }

        assertEquals("(Ottawa cached at each cancel, shown afterwards)", listOf(false) to emptySet<Int>(), cachedAtCancel to shownIds())
    }

    /** An empty success for [place], a failure for any other. */
    private fun failureUnless(location: LocationItem, place: LocationItem): AlertFetchResult =
        if (location.name == place.name) AlertFetchResult.Success(emptyList()) else failure

    // ---------------------------------------------------------------------
    // An update from 0.8.1 or older, which posted under the hash of the alert's id
    // ---------------------------------------------------------------------

    private fun postAsVersion081(alert: UnifiedAlert) {
        AlertNotificationHelper.createNotificationChannels(context)
        notificationManager.notify(
            alert.id.hashCode(),
            NotificationCompat.Builder(context, AlertNotificationHelper.CHANNEL_SEVERE_ID).setSmallIcon(R.drawable.ic_map_pin).build()
        )
    }

    /** The id of each notification, and whether it was posted silently. */
    private fun shownSilently(): Map<Int, Boolean> = notificationManager.activeNotifications.associate {
        it.id to (it.notification.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY)
    }

    @Test
    fun aWarningShownByVersion081MovesSilentlyToTodaysIdAtEveryPlace() {
        saveTabs(toronto, ottawa)
        val warning = alert("A")
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(warning))
        GlobalAlertCache.writeAlertsForLocation(context, ottawa, listOf(warning))
        postAsVersion081(warning)

        sync { if (it.name == "Ottawa") AlertFetchResult.Success(listOf(warning)) else failure }

        assertEquals(mapOf(idOf("A", toronto) to true, idOf("A", ottawa) to true), shownSilently())
        assertEquals("Nothing is logged", 0, AlertLogRepository.getAllEntries(context).size)
    }

    @Test
    fun aTestAlertShownByVersion081StaysMarkedAsATest() {
        val testAlert = alert("A").copy(isTest = true)
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(testAlert))
        postAsVersion081(testAlert)

        sync { failure }

        val moved = notificationManager.activeNotifications.single { it.id == idOf("A", toronto) }
        val title = moved.notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        assertTrue("Title: $title", title.startsWith("TEST"))
    }

    @Test
    fun aWarningTheUserSwipedAwayDoesNotComeBack() {
        val swiped = alert("swiped")
        GlobalAlertCache.writeAlertsForLocation(context, toronto, listOf(swiped))
        postAsVersion081(alert("other"))

        sync { AlertFetchResult.Success(listOf(swiped)) }

        assertEquals(emptySet<Int>(), shownIds())
    }

    @Test
    fun aWarningThisRunPostedWithSoundIsNotReplacedByASilentOne() {
        val warning = alert("A")
        postAsVersion081(warning)

        sync { AlertFetchResult.Success(listOf(warning)) }

        assertEquals(mapOf(idOf("A", toronto) to false), shownSilently())
    }

    // ---------------------------------------------------------------------
    // Not knowing a place's alerts is not the same as knowing that it has none
    // ---------------------------------------------------------------------

    @Test
    fun anUnreadableCacheEntryAndFailedFetchesCostNoNotification() {
        cacheAndPost(alert("real"), toronto)
        cacheAndPost(alert("removed-tab"), ottawa)
        cachePrefs.edit().putString(GlobalAlertCache.cacheKey(toronto), "{not json").commit()
        val shown = shownIds()

        // Twice, because the first run removes the unreadable entry.
        repeat(2) {
            sync { failure }
            assertEquals("(shown, Ottawa cached) after failed run ${it + 1}", shown to true, shownIds() to isCached(ottawa))
        }

        sync { AlertFetchResult.Success(listOf(alert("real"))) }
        assertEquals("The next good run cleans up", setOf(idOf("real", toronto)) to false, shownIds() to isCached(ottawa))
    }

    @Test
    fun aPlaceWhoseSecondTabSucceedsDoesNotStopTheCleanUp() {
        saveTabs(toronto, toronto)
        AlertNotificationHelper.postUnifiedAlertNotification(context, alert("removed-tab"), ottawa)
        var fetches = 0

        sync { if (++fetches == 1) failure else AlertFetchResult.Success(emptyList()) }

        assertEquals("(fetches, shown)", 2 to emptySet<Int>(), fetches to shownIds())
    }

    // ---------------------------------------------------------------------
    // An expiry too far away to count in milliseconds: Instant.MAX, the largest the parser accepts
    // ---------------------------------------------------------------------

    @Test
    fun anAbsurdExpiryIsPostedWithoutATimeout() {
        AlertNotificationHelper.postUnifiedAlertNotification(context, alert("far", expires = Instant.MAX.toString()), toronto)

        assertEquals(0L, notificationManager.activeNotifications.single().notification.timeoutAfter)
    }
}
