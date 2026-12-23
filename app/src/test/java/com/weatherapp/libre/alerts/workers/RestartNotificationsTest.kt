// Proves that the first sync after a restart of the phone posts the cached warnings again, silently and once (R3.18, N-27).
package com.weatherapp.libre.alerts.workers

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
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
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowNotificationManager
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [RestartNotificationsTest.RecordingNotificationManager::class])
class RestartNotificationsTest {

    /**
     * Records every post in [posts] as (notification id, posted silently), because a later post hides an earlier one of
     * the same id, after running [beforePost].
     */
    @Implements(NotificationManager::class)
    class RecordingNotificationManager : ShadowNotificationManager() {
        @Implementation
        override fun notify(tag: String?, id: Int, notification: Notification) {
            beforePost()
            posts.add(id to (notification.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY))
            super.notify(tag, id, notification)
        }

        companion object {
            val posts = mutableListOf<Pair<Int, Boolean>>()
            var beforePost: () -> Unit = {}
        }
    }

    private lateinit var context: Context
    private lateinit var prefs: LocationPreferences
    private lateinit var notificationManager: NotificationManager
    private val posts get() = RecordingNotificationManager.posts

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

    private fun alert(id: String, severity: AlertSeverity = AlertSeverity.ORANGE, expires: String = "2099-01-01T00:00:00Z") =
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
            areaDesc = null,
            sent = "2024-01-01T00:00:00Z"
        )

    private fun laterMessage(id: String, of: String, msgType: String, severity: AlertSeverity = AlertSeverity.ORANGE) =
        alert(id, severity).copy(msgType = msgType, references = listOf(of), sent = "2024-01-01T01:00:00Z")

    private val failure = AlertFetchResult.Failure(IOException("down"))

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        prefs = LocationPreferences(context)
        prefs.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        saveTabs(toronto)
        posts.clear()
        RecordingNotificationManager.beforePost = {}
    }

    private fun saveTabs(vararg places: LocationItem) {
        prefs.saveTabCount(places.size)
        places.forEachIndexed { i, place -> prefs.saveTabLocation(i, place) }
    }

    private val cachePrefs get() = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)

    /** The stored boot count, or null when none is stored. */
    private fun storedBootCount(): Any? = cachePrefs.all["alert_notifications_boot_count"]

    /** Writes [alerts] as they are, because the app's own write drops the expired ones. */
    private fun cache(location: LocationItem, vararg alerts: UnifiedAlert) {
        val json = Gson().toJson(GlobalAlertCache.CacheEntry(alerts.toList()))
        cachePrefs.edit().putString(GlobalAlertCache.cacheKey(location), json).commit()
    }

    /** The phone starts for the [count]th time: Android drops every notification. */
    private fun startPhone(count: Int) {
        notificationManager.cancelAll()
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, count)
        posts.clear()
    }

    private fun sync(fetch: (LocationItem) -> AlertFetchResult) {
        val worker = TestListenableWorkerBuilder.from(context, AlertSyncWorker::class.java).build()
        worker.providerOverride = object : AlertProvider {
            override val source: AlertSource get() = AlertSource.ECCC
            override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult = fetch(location)
        }
        runBlocking { worker.doWork() }
    }

    /** The phone runs for the 7th time, a sync has stored that, and the cache is empty. */
    private fun syncedAtBoot7() {
        startPhone(7)
        sync { AlertFetchResult.Success(emptyList()) }
        posts.clear()
    }

    private fun shownIds(): Set<Int> = notificationManager.activeNotifications.map { it.id }.toSet()

    private fun idOf(chainKey: String, location: LocationItem = toronto) = AlertNotificationHelper.notificationIdFor(chainKey, location)

    private fun logSize() = AlertLogRepository.getAllEntries(context).size

    @Test
    fun afterARestartAnActiveCachedAlertIsPostedOnceSilentlyAndNotLogged() {
        syncedAtBoot7()
        cache(toronto, alert("active"), alert("expired", expires = "2020-01-01T00:00:00Z"))
        startPhone(8)

        sync { AlertFetchResult.Success(listOf(alert("active"))) }

        assertEquals("(id, silent) of each post", listOf(idOf("active") to true), posts)
        assertEquals("Shown", setOf(idOf("active")), shownIds())
        assertEquals("Log entries", 0, logSize())
        assertEquals("Stored boot count", 8, storedBootCount())
    }

    @Test
    fun theSecondSyncAfterARestartPostsNothing() {
        syncedAtBoot7()
        cache(toronto, alert("active"))
        startPhone(8)

        repeat(2) { sync { AlertFetchResult.Success(listOf(alert("active"))) } }

        assertEquals(listOf(idOf("active") to true), posts)
    }

    @Test
    fun aNotificationSwipedAwayStaysAwayUntilTheNextRestart() {
        syncedAtBoot7()
        cache(toronto, alert("active"))
        notificationManager.cancelAll()

        sync { AlertFetchResult.Success(listOf(alert("active"))) }
        assertEquals("Swiped away, no restart", emptySet<Int>(), shownIds())

        startPhone(8)
        sync { AlertFetchResult.Success(listOf(alert("active"))) }
        assertEquals("After the restart", setOf(idOf("active")), shownIds())

        notificationManager.cancelAll()
        sync { AlertFetchResult.Success(listOf(alert("active"))) }
        assertEquals("Swiped away again", emptySet<Int>(), shownIds())
    }

    @Test
    fun afterARestartTheAlertIsPostedEvenWhenTheFetchFails() {
        syncedAtBoot7()
        cache(toronto, alert("active"))
        startPhone(8)

        repeat(2) { sync { failure } }

        assertEquals("(id, silent) of each post", listOf(idOf("active") to true), posts)
        assertEquals("Shown", setOf(idOf("active")), shownIds())
    }

    @Test
    fun anEscalationInTheFirstSyncAfterARestartSoundsOnce() {
        syncedAtBoot7()
        cache(toronto, alert("first", AlertSeverity.YELLOW).copy(chainKey = "first"))
        startPhone(8)

        sync { AlertFetchResult.Success(listOf(laterMessage("second", of = "first", "Update", AlertSeverity.RED))) }

        assertEquals("(id, silent) of each post", listOf(idOf("first") to true, idOf("first") to false), posts)
        assertEquals("Log entries", 1, logSize())
    }

    @Test
    fun aCancelInTheFirstSyncAfterARestartRemovesTheNotification() {
        syncedAtBoot7()
        cache(toronto, alert("first").copy(chainKey = "first"))
        startPhone(8)

        sync { AlertFetchResult.Success(listOf(laterMessage("second", of = "first", "Cancel"))) }

        assertEquals("(id, silent) of each post", listOf(idOf("first") to true), posts)
        assertEquals("Shown", emptySet<Int>(), shownIds())
    }

    @Test
    fun theFirstRunAfterTheUpdateOnlyStoresTheBootCount() {
        startPhone(7)
        cache(toronto, alert("active"))

        sync { AlertFetchResult.Success(listOf(alert("active"))) }

        assertEquals("(id, silent) of each post", emptyList<Pair<Int, Boolean>>(), posts)
        assertEquals("Stored boot count", 7, storedBootCount())
    }

    @Test
    fun anUnreadableBootCountPostsNothingAndKeepsTheStoredOne() {
        syncedAtBoot7()
        cache(toronto, alert("active"))
        Settings.Global.putString(context.contentResolver, Settings.Global.BOOT_COUNT, "unreadable")

        sync { failure }

        assertEquals("(id, silent) of each post", emptyList<Pair<Int, Boolean>>(), posts)
        assertEquals("Stored boot count", 7, storedBootCount())
    }

    @Test
    fun aPlaceOnTwoTabsIsPostedOnceAndEachPlaceGetsItsOwn() {
        syncedAtBoot7()
        saveTabs(toronto, ottawa, toronto)
        cache(toronto, alert("shared"))
        cache(ottawa, alert("shared"))
        startPhone(8)

        sync { failure }

        assertEquals(listOf(idOf("shared", toronto) to true, idOf("shared", ottawa) to true), posts)
    }

    @Test
    fun nothingIsPostedForAPlaceThatIsNoLongerATab() {
        syncedAtBoot7()
        cache(toronto, alert("active"))
        cache(ottawa, alert("former-tab"))
        startPhone(8)

        sync { failure }

        assertEquals(listOf(idOf("active", toronto) to true), posts)
    }

    @Test
    fun anOptedOutUserGetsNothingAndTheRestartCountsOnceTheyOptInAgain() {
        syncedAtBoot7()
        cache(toronto, alert("active"))
        prefs.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
        startPhone(8)

        sync { failure }
        assertEquals("Opted out", emptyList<Pair<Int, Boolean>>() to 7, posts.toList() to storedBootCount())

        prefs.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        sync { failure }
        assertEquals("Opted in again", listOf(idOf("active") to true) to 8, posts.toList() to storedBootCount())
    }

    @Test
    fun anAlertDismissedOnTheBannerIsPostedAgainToo() {
        syncedAtBoot7()
        cache(toronto, alert("active"))
        prefs.dismissAlert("active", toronto)
        startPhone(8)

        sync { failure }

        assertEquals(listOf(idOf("active") to true), posts)
    }

    @Test
    fun aTestAlertIsStillMarkedAsATest() {
        syncedAtBoot7()
        cache(toronto, alert("active").copy(isTest = true))
        startPhone(8)

        sync { failure }

        val title = notificationManager.activeNotifications.single().notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        assertTrue("Title: $title", title.startsWith("TEST"))
    }

    @Test
    fun theStoredBootCountSurvivesTheCacheCleanUpAndTheClear() {
        syncedAtBoot7()
        cache(toronto, alert("active"))

        GlobalAlertCache.clearExpiredAlerts(context)
        GlobalAlertCache.removeEntriesExcept(context, emptySet())
        assertEquals("After the clean-up", setOf("alert_notifications_boot_count"), cachePrefs.all.keys)

        cache(toronto, alert("active"))
        val cleared = mutableListOf<String>()
        GlobalAlertCache.clearAll(context) { key, _ -> cleared.add(key) }
        assertEquals("Keys handed over as places", listOf(GlobalAlertCache.cacheKey(toronto)), cleared)
        assertEquals("After the clear", setOf("alert_notifications_boot_count"), cachePrefs.all.keys)
    }

    @Test
    fun aNewWarningOfASyncDuringWhichTheCacheWasClearedIsPostedAgainAfterARestart() {
        syncedAtBoot7()
        sync {
            CacheInspector.clearWeatherCache(context, prefs) { _, _ -> }
            AlertFetchResult.Success(listOf(alert("new")))
        }
        assertEquals("Before the restart", listOf(idOf("new") to false), posts)

        // The sync that the clear asked for runs only now; it knows of no alert, because the cache was still empty.
        startPhone(8)
        repeat(2) { sync { AlertFetchResult.Success(listOf(alert("new"))) } }

        assertEquals("After the restart", listOf(idOf("new") to true), posts)
    }

    @Test
    fun aBootCountBelowTheStoredOneCountsAsARestartToo() {
        syncedAtBoot7()
        cache(toronto, alert("active"))
        startPhone(1)

        sync { failure }
        assertEquals("First sync", listOf(idOf("active") to true) to 1, posts.toList() to storedBootCount())

        sync { failure }
        assertEquals("Second sync", listOf(idOf("active") to true) to 1, posts.toList() to storedBootCount())
    }

    @Test
    fun theBootCountIsStoredOnlyAfterTheLastPost() {
        syncedAtBoot7()
        saveTabs(toronto, ottawa)
        cache(toronto, alert("active"))
        cache(ottawa, alert("active"))
        startPhone(8)
        val storedAtPost = mutableListOf<Any?>()
        RecordingNotificationManager.beforePost = { storedAtPost.add(storedBootCount()) }

        sync { failure }

        assertEquals("(stored at each post, stored afterwards)", listOf<Any?>(7, 7) to 8, storedAtPost.toList() to storedBootCount())
    }

    @Test
    fun clearingTheCacheReportsNoCorruptEntry() {
        syncedAtBoot7()
        ShadowLog.clear()

        GlobalAlertCache.clearAll(context)

        assertEquals("Warnings", emptyList<String>(), ShadowLog.getLogsForTag("GlobalAlertCache").orEmpty().map { it.msg })
        assertEquals("After the clear", setOf("alert_notifications_boot_count"), cachePrefs.all.keys)
    }

    @Test
    fun theCacheInspectorListsNothingAfterAClearAndASyncWithoutAlerts() {
        syncedAtBoot7()
        cache(toronto, alert("active"))
        CacheInspector.clearWeatherCache(context, prefs) { _, _ -> }

        sync { AlertFetchResult.Success(emptyList()) }

        assertEquals("Stored boot count", 7, storedBootCount())
        assertEquals("Listed keys", emptyList<String>(), CacheInspector.inspectAll(context).map { it.key })
    }

    /**
     * Restarts while notifications cannot be shown, and expects the warning once in the first sync after [allow]: with sound
     * since R5.1, because such a warning may never have been announced (audit H2).
     */
    private fun assertPostedOnlyOnceAllowed(forbid: () -> Unit, allow: () -> Unit) {
        syncedAtBoot7()
        cache(toronto, alert("active"))
        startPhone(8)

        forbid()
        sync { failure }
        assertEquals("Not allowed", emptyList<Pair<Int, Boolean>>() to 7, posts.toList() to storedBootCount())

        allow()
        repeat(2) { sync { failure } }
        assertEquals("Allowed", listOf(idOf("active") to false) to 8, posts.toList() to storedBootCount())
    }

    @Test
    fun withoutThePermissionTheRestartCountsOnceItIsGranted() {
        val app = shadowOf(RuntimeEnvironment.getApplication())
        assertPostedOnlyOnceAllowed(
            forbid = { app.denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS) },
            allow = { app.grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS) }
        )
    }

    @Test
    fun aFirstRunWithoutThePermissionStillStoresTheBootCount() {
        val app = shadowOf(RuntimeEnvironment.getApplication())
        app.denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        startPhone(7)
        cache(toronto, alert("active"))
        sync { failure }
        assertEquals("First run", emptyList<Pair<Int, Boolean>>() to 7, posts.toList() to storedBootCount())

        startPhone(8)
        sync { failure }
        app.grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        repeat(2) { sync { failure } }

        assertEquals("Allowed after the restart", listOf(idOf("active") to false) to 8, posts.toList() to storedBootCount())
    }

    @Test
    fun aDismissedAlertComesBackSilentlyAfterARestartWithoutThePermission() {
        val app = shadowOf(RuntimeEnvironment.getApplication())
        syncedAtBoot7()
        cache(toronto, alert("active"), alert("dismissed"))
        prefs.dismissAlert("dismissed", toronto)
        startPhone(8)
        app.denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        sync { failure }
        app.grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

        repeat(2) { sync { failure } }

        assertEquals(listOf(idOf("dismissed") to true, idOf("active") to false), posts)
    }

    @Test
    fun withNotificationsTurnedOffTheRestartCountsOnceTheyAreOn() {
        assertPostedOnlyOnceAllowed(
            forbid = { shadowOf(notificationManager).setNotificationsEnabled(false) },
            allow = { shadowOf(notificationManager).setNotificationsEnabled(true) }
        )
    }
}
