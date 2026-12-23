// Proves that a warning cached while the app could not show notifications is announced once, with sound, when it can (R5.1, audit H2).
package com.weatherapp.libre.alerts.workers

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.work.Data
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [MissedNotificationsTest.RecordingNotificationManager::class])
class MissedNotificationsTest {

    /** Records every post as "headline sound" or "headline silent": a later post hides an earlier one of the same id. */
    @Implements(NotificationManager::class)
    class RecordingNotificationManager : ShadowNotificationManager() {
        @Implementation
        override fun notify(tag: String?, id: Int, notification: Notification) {
            val isSilent = notification.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY
            posts.add("${notification.extras.getCharSequence(Notification.EXTRA_TEXT)} ${if (isSilent) "silent" else "sound"}")
            super.notify(tag, id, notification)
        }

        companion object {
            val posts = mutableListOf<String>()
        }
    }

    private lateinit var app: Application
    private lateinit var prefs: LocationPreferences
    private lateinit var notificationManager: NotificationManager

    private val toronto = LocationItem(
        id = 1001L, name = "Toronto", admin1 = "Ontario", country = "Canada", countryCode = "CA",
        latitude = 43.6532, longitude = -79.3832
    )
    private val ottawa = toronto.copy(id = 1002L, name = "Ottawa", latitude = 45.4215, longitude = -75.6972)

    private fun alert(id: String, severity: AlertSeverity = AlertSeverity.ORANGE, expires: String = "2099-01-01T00:00:00Z") = UnifiedAlert(
        id = id, source = AlertSource.ECCC, locationLat = toronto.latitude, locationLon = toronto.longitude, severity = severity,
        eventNative = "Blizzard Warning", headline = id, description = null, instruction = null, onset = null, expires = expires,
        areaDesc = null, sent = "2024-01-01T00:00:00Z"
    )

    private fun laterMessage(id: String, of: String, msgType: String, severity: AlertSeverity = AlertSeverity.ORANGE) =
        alert(id, severity).copy(msgType = msgType, references = listOf(of), sent = "2024-01-01T01:00:00Z")

    private val failure = AlertFetchResult.Failure(IOException("down"))

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        prefs = LocationPreferences(app)
        prefs.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        prefs.saveTabCount(1)
        prefs.saveTabLocation(0, toronto)
        forbid()
        RecordingNotificationManager.posts.clear()
    }

    private fun allow() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    private fun forbid() = shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

    /** One sync; the result is what it posted. */
    private fun sync(input: Data = Data.EMPTY, fetch: (LocationItem) -> AlertFetchResult): List<String> {
        RecordingNotificationManager.posts.clear()
        val worker = TestListenableWorkerBuilder.from(app, AlertSyncWorker::class.java).setInputData(input).build()
        worker.providerOverride = object : AlertProvider {
            override val source: AlertSource get() = AlertSource.ECCC
            override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult = fetch(location)
        }
        runBlocking { worker.doWork() }
        return RecordingNotificationManager.posts.toList()
    }

    private fun syncFinding(vararg alerts: UnifiedAlert): List<String> = sync { AlertFetchResult.Success(alerts.toList()) }

    private fun List<String>.withSound() = filter { it.endsWith(" sound") }

    private fun logSize() = AlertLogRepository.getAllEntries(app).size

    private val cachePrefs get() = app.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)

    private fun mark(): Any? = cachePrefs.all["alert_notifications_missed"]

    @Test
    fun aWarningFoundBeforeThePermissionSoundsOnceAfterItAndIsLoggedOnce() {
        assertEquals("Without the permission", emptyList<String>(), syncFinding(alert("w")))
        assertEquals("Logged while it could not be shown", 1, logSize())

        allow()

        assertEquals("The first sync after Allow", listOf("w sound"), syncFinding(alert("w")))
        assertEquals("The next one", emptyList<String>(), syncFinding(alert("w")))
        assertEquals("Log entries", 1, logSize())
        assertEquals("The mark is gone", null, mark())
    }

    @Test
    fun withNotificationsOffForTheAppTheSameHappens() {
        allow()
        shadowOf(notificationManager).setNotificationsEnabled(false)
        syncFinding(alert("w"))
        assertEquals("Remembered", true, mark())

        shadowOf(notificationManager).setNotificationsEnabled(true)

        assertEquals(listOf("w sound"), syncFinding(alert("w")))
        assertEquals(emptyList<String>(), syncFinding(alert("w")))
    }

    @Test
    fun aFailedFetchDoesNotKeepTheWarningBack() {
        syncFinding(alert("w"))
        allow()

        assertEquals(listOf("w sound"), sync { failure })
        assertEquals(emptyList<String>(), sync { failure })
    }

    @Test
    fun severalSyncsWithoutThePermissionStillMakeOneSoundPerWarningAndPlace() {
        prefs.saveTabCount(3)
        prefs.saveTabLocation(1, ottawa)
        prefs.saveTabLocation(2, toronto)
        repeat(3) { syncFinding(alert("a"), alert("b")) }
        allow()

        assertEquals(listOf("a sound", "a sound", "b sound", "b sound"), syncFinding(alert("a"), alert("b")).sorted())
        assertEquals(emptyList<String>(), syncFinding(alert("a"), alert("b")))
        assertEquals("One entry per warning and place", 4, logSize())
    }

    @Test
    fun aDismissedAnExpiredAndAnEndedWarningStaySilent() {
        syncFinding(alert("dismissed"), alert("ended"), alert("in force"))
        prefs.dismissAlert("dismissed", toronto)
        val stored = GlobalAlertCache.readAlertsForLocation(app, toronto) + alert("expired", expires = "2020-01-01T00:00:00Z")
        cachePrefs.edit().putString(GlobalAlertCache.cacheKey(toronto), Gson().toJson(GlobalAlertCache.CacheEntry(stored))).commit()
        allow()

        val posts = syncFinding(alert("dismissed"), laterMessage("the end", of = "ended", "Cancel"), alert("in force"))

        assertEquals(listOf("in force sound"), posts)
    }

    @Test
    fun aWarningThatIsNewInTheSameSyncSoundsOnceAndIsLogged() {
        syncFinding(alert("old"))
        allow()

        assertEquals(listOf("new sound", "old sound"), syncFinding(alert("old"), alert("new")).withSound().sorted())
        assertEquals(2, logSize())
        assertEquals("The next sync", emptyList<String>(), syncFinding(alert("old"), alert("new")))
    }

    @Test
    fun aSyncStoppedHalfwayAndTheNextOneMakeOneSoundTogether() {
        prefs.saveTabCount(2)
        prefs.saveTabLocation(1, ottawa)
        syncFinding()
        assertEquals("Sanity: marked", true, mark())
        allow()

        RecordingNotificationManager.posts.clear()
        val worker = TestListenableWorkerBuilder.from(app, AlertSyncWorker::class.java).build()
        val isAtSecondTab = CompletableDeferred<Unit>()
        worker.providerOverride = object : AlertProvider {
            override val source: AlertSource get() = AlertSource.ECCC
            override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult {
                if (location.name == toronto.name) return AlertFetchResult.Success(listOf(alert("w")))
                isAtSecondTab.complete(Unit)
                awaitCancellation()
            }
        }
        runBlocking {
            val stopped = launch(Dispatchers.Default) { worker.doWork() }
            withTimeout(10_000) { isAtSecondTab.await() }
            stopped.cancelAndJoin()
        }
        val before = RecordingNotificationManager.posts.toList()
        fun full() = sync { AlertFetchResult.Success(if (it.name == toronto.name) listOf(alert("w")) else emptyList()) }

        assertEquals("Both syncs together", listOf("w sound"), (before + full()).withSound())
        assertEquals("And no more", emptyList<String>(), full())
        assertEquals("Log entries", 1, logSize())
    }

    @Test
    fun aWarningThatRoseInTheSameSyncSoundsOnce() {
        syncFinding(alert("first", AlertSeverity.YELLOW))
        allow()

        assertEquals(listOf("second sound"), syncFinding(laterMessage("second", of = "first", "Update", AlertSeverity.RED)).withSound())
    }

    @Test
    fun aPermissionGivenDuringASyncMakesOneSoundNotTwo() {
        syncFinding(alert("old"))
        val during = sync {
            allow()
            AlertFetchResult.Success(listOf(alert("old"), alert("new")))
        }
        val after = syncFinding(alert("old"), alert("new"))

        assertEquals("Both syncs together", listOf("new sound", "old sound"), (during + after).sorted())
        assertEquals("And no more", emptyList<String>(), syncFinding(alert("old"), alert("new")))
    }

    @Test
    fun aRestartInBetweenAddsNoSecondSound() {
        Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, 7)
        syncFinding(alert("w"))
        Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, 8)
        syncFinding(alert("w"))
        allow()

        assertEquals(listOf("w sound"), syncFinding(alert("w")))
        assertEquals(emptyList<String>(), syncFinding(alert("w")))
    }

    @Test
    fun aCacheClearedWithoutThePermissionDoesNotMakeTheWarningKnown() {
        syncFinding(alert("w"))
        var input = Data.EMPTY
        CacheInspector.clearWeatherCache(app, prefs) { _, known -> input = KnownAlerts.toInput(known) }
        allow()

        val posts = sync(input) { AlertFetchResult.Success(listOf(alert("w"))) }

        assertEquals("Posts with sound: $posts", 1, posts.count { it == "w sound" })
        assertEquals("The one with sound is the last: $posts", "w sound", posts.last())
        assertEquals("Log entries", 1, logSize())
    }

    @Test
    fun aClearedCacheAndAFailedFetchLeaveTheSoundToTheRetry() {
        syncFinding(alert("w"))
        var input = Data.EMPTY
        CacheInspector.clearWeatherCache(app, prefs) { _, known -> input = KnownAlerts.toInput(known) }
        allow()

        assertEquals("Every fetch fails", emptyList<String>(), sync(input) { failure })
        val retry = sync(input) { AlertFetchResult.Success(listOf(alert("w"))) }

        assertEquals("The retry", listOf("w sound"), retry.withSound())
        assertEquals("And no more", emptyList<String>(), syncFinding(alert("w")))
        assertEquals("The mark is gone", null, mark())
        assertEquals("Log entries", 1, logSize())
    }

    @Test
    fun aSyncAfterANormalOnePostsNothingAndLeavesNoMark() {
        allow()
        assertEquals(listOf("w sound"), syncFinding(alert("w")))

        assertEquals(emptyList<String>(), syncFinding(alert("w")))
        assertEquals(null, mark())
    }

    @Test
    fun anOptOutDuringTheFetchKeepsTheMark() {
        syncFinding(alert("w"))
        allow()
        val posts = sync {
            prefs.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
            failure
        }
        assertEquals(emptyList<String>(), posts)
        assertEquals(true, mark())
    }

    @Test
    fun theNotificationIsTheOneThatLaterSyncsReplaceAndCancel() {
        syncFinding(alert("w"))
        allow()
        syncFinding(alert("w"))

        val id = AlertNotificationHelper.notificationIdFor("w", toronto)
        assertEquals(listOf(id), notificationManager.activeNotifications.map { it.id })
    }
}
