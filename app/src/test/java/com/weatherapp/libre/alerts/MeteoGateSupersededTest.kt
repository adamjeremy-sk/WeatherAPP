// Tests that a warning which MeteoGate marks as superseded leaves the screen, through the real alert cache and the real worker.
package com.weatherapp.libre.alerts

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.MUNICH
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.square
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.MeteoAlarmProvider
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailMemo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLiveLinks
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeteoGateSupersededTest {

    @get:Rule
    val cache = TemporaryFolder()

    // GlobalAlertCache drops expired alerts by the real clock, so the made-up warnings expire in 2099.
    private val expires = Instant.parse("2099-01-01T00:00:00Z").toEpochMilli()
    private val elsewhere = square(8.0, 47.0, 8.5, 47.5)
    private val bothCities = square(11.0, 48.0, 14.0, 53.0)
    private val context: Context = RuntimeEnvironment.getApplication()

    private var clock = T0
    private val service = FakeMeteoGate({ clock })
    private var liveLinks = MeteoGateLiveLinks()
    private var memo = MeteoGateDetailMemo()

    @Before
    fun clearPreferences() {
        for (name in listOf("weather_location_prefs", "global_alert_cache_prefs", "alert_log_prefs")) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().apply()
        }
    }

    private fun restartProcess() {
        liveLinks = MeteoGateLiveLinks()
        memo = MeteoGateDetailMemo()
    }

    private fun provider() = MeteoAlarmProvider(
        api = service,
        detailMemo = memo,
        nowMillis = { clock },
        cacheDirectory = cache.root,
        liveLinks = liveLinks,
        phoneLanguage = { "en" }
    )

    private fun add(id: String, sentMillis: Long, shape: String = square(13.0, 52.0, 14.0, 53.0), level: String = ORANGE, type: String? = null, references: String? = null) =
        service.addWarning(id, sentMillis, shape = shape, level = level, type = type, references = references, expiresMillis = expires)

    /** One sync of one tab at [minutes] after T0, through the real cache: what the banner then shows. */
    private fun shownAfterSync(minutes: Long, location: LocationItem = BERLIN): List<UnifiedAlert> {
        clock = T0 + minutes * MINUTE
        val result = runBlocking { provider().fetchAlertsForLocation(location) }
        assertTrue("Expected Success, got $result", result is AlertFetchResult.Success)
        GlobalAlertCache.writeAlertsForLocation(context, location, (result as AlertFetchResult.Success).alerts)
        return GlobalAlertCache.readAlertsForLocation(context, location)
    }

    private fun idsAfterSync(minutes: Long, location: LocationItem = BERLIN) = shownAfterSync(minutes, location).map { it.id }

    /** [id] is listed at [minutes], and the service marks [old] as superseded by it. */
    private fun replace(old: String, id: String, minutes: Long, shape: String = square(13.0, 52.0, 14.0, 53.0), level: String = ORANGE) {
        clock = T0 + minutes * MINUTE
        add(id, clock, shape, level)
        service.supersede(old, by = id)
    }

    @Test
    fun replacedWithoutReferencesShowsOnlyTheNewOne() {
        add("old", T0 - 5 * HOUR)
        assertEquals(listOf("cap.old"), idsAfterSync(0))

        replace("old", "new", 5)
        val shown = shownAfterSync(15).single()
        assertEquals("cap.new", shown.id)
        assertEquals("The same chain, so an equal level makes no new sound", "cap.old", shown.chainKey)
        assertEquals(listOf("cap.new"), idsAfterSync(30))
        assertEquals(listOf("cap.new"), idsAfterSync(200))
    }

    @Test
    fun areaThatShrankAwayFromThePlaceEndsTheWarningThere() {
        add("old", T0 - 5 * HOUR)
        add("apart", T0 - 5 * HOUR)
        assertEquals(setOf("cap.old", "cap.apart"), idsAfterSync(0).toSet())

        replace("old", "new", 5, shape = elsewhere)
        assertEquals(listOf("cap.apart"), idsAfterSync(15))
        assertEquals(listOf("cap.apart"), idsAfterSync(200))
    }

    @Test
    fun warningThatTurnedGreenEnds() {
        add("old", T0 - 5 * HOUR)
        assertEquals(listOf("cap.old"), idsAfterSync(0))

        replace("old", "green", 5, level = "1; green; Minor")
        assertEquals(emptyList<String>(), idsAfterSync(15))
    }

    // The phone was off when the second warning came and went.
    @Test
    fun supersededTwiceShowsTheLastOne() {
        add("first", T0 - 5 * HOUR)
        assertEquals(listOf("cap.first"), idsAfterSync(0))

        replace("first", "second", 5)
        replace("second", "third", 10)
        val shown = shownAfterSync(15).single()
        assertEquals("cap.third", shown.id)
        assertEquals("cap.first", shown.chainKey)
    }

    @Test
    fun appRestartedBetweenStillEndsTheWarning() {
        for (minutes in listOf(15L, 400L)) {
            clearPreferences()
            cache.root.listFiles()?.forEach { it.deleteRecursively() }
            val old = "old$minutes"
            clock = T0
            add(old, T0 - 5 * HOUR)
            assertTrue("cap.$old" in idsAfterSync(0))

            restartProcess()
            replace(old, "new$minutes", 5, shape = elsewhere)
            restartProcess()
            assertEquals("after $minutes minutes", emptyList<String>(), idsAfterSync(minutes))
        }
    }

    // The new warning covers neither city; the second tab uses the listing of the first, or its own later one.
    @Test
    fun everyTabLearnsThatTheWarningEnded() {
        add("old", T0 - 5 * HOUR, bothCities)
        assertEquals(listOf("cap.old"), idsAfterSync(0, BERLIN))
        assertEquals(listOf("cap.old"), idsAfterSync(1, MUNICH))

        replace("old", "new", 5, shape = elsewhere)
        assertEquals(emptyList<String>(), idsAfterSync(15, BERLIN))
        assertEquals(emptyList<String>(), idsAfterSync(16, MUNICH))
    }

    // The new message names the old one and holds Berlin only; the service has not marked the old one yet.
    @Test
    fun referenceEndsAWarningOnlyWhereTheNewOneReaches() {
        add("old", T0 - 5 * HOUR, bothCities)
        assertEquals(listOf("cap.old"), idsAfterSync(0, BERLIN))
        assertEquals(listOf("cap.old"), idsAfterSync(1, MUNICH))

        add("new", T0 + 5 * MINUTE, references = "sender,cap.old,2026-12-14T19:00:00+00:00")
        assertEquals(listOf("cap.new"), idsAfterSync(15, BERLIN))
        // What Berlin's tab has read says nothing about Munich; the service's mark does.
        assertEquals(listOf("cap.old"), idsAfterSync(16, MUNICH))
        service.supersede("old", by = "new")
        assertEquals(emptyList<String>(), idsAfterSync(200, MUNICH))
    }

    // As in France on 2026-12-21: the warning that directly replaced the old one is not in the listing any more.
    @Test
    fun unknownSuccessorIsFoundByItsKind() {
        add("morning", T0 - 5 * HOUR, type = "9; avalanches")
        assertEquals(listOf("cap.morning"), idsAfterSync(0))

        clock = T0 + 5 * MINUTE
        add("afternoon", clock, type = "9; avalanches")
        add("snow", clock, type = "2; snow-ice")
        service.supersede("morning", by = "neverListed")
        val shown = shownAfterSync(15).associate { it.id to it.chainKey }
        assertEquals(mapOf("cap.afternoon" to "cap.morning", "cap.snow" to "cap.snow"), shown)
    }

    // The cache keeps one alert per chain, so two warnings that both follow the old one must not share it.
    @Test
    fun warningSplitInTwoShowsBoth() {
        add("old", T0 - 5 * HOUR)
        assertEquals(listOf("cap.old"), idsAfterSync(0))

        clock = T0 + 5 * MINUTE
        val toOld = "sender,cap.old,2026-12-14T19:00:00+00:00"
        add("windPart", clock, references = toOld)
        add("rainPart", clock + MINUTE, references = toOld)
        service.supersede("old", by = "windPart")
        assertEquals(setOf("cap.windPart", "cap.rainPart"), idsAfterSync(15).toSet())
        assertEquals(setOf("cap.windPart", "cap.rainPart"), idsAfterSync(30).toSet())
    }

    // The same message under a new id of the service is not over, although its old id is.
    @Test
    fun messageListedAgainUnderAnotherIdStays() {
        add("old", T0 - 5 * HOUR)
        assertEquals(listOf("cap.old"), idsAfterSync(0))

        clock = T0 + 5 * MINUTE
        service.addWarning("again", T0 - 5 * HOUR, level = ORANGE, expiresMillis = expires, listedMillis = clock, identifier = "cap.old")
        service.supersede("old", by = "again")
        assertEquals(listOf("cap.old"), idsAfterSync(200))
    }

    @Test
    fun workerNotifiesOncePerChangeAndClearsTheOldNotification() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        shadowOf(context as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE).edit()
            .putInt("app_location_tab_count", 1)
            .putInt("app_alert_consent_state", LocationPreferences.ALERT_CONSENT_OPT_IN)
            .apply()
        LocationPreferences(context).saveTabLocation(0, BERLIN)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        fun sync(minutes: Long) {
            clock = T0 + minutes * MINUTE
            val worker = TestListenableWorkerBuilder.from(context, AlertSyncWorker::class.java).build()
            worker.providerOverride = provider()
            runBlocking { worker.doWork() }
        }
        // A silent notification leaves the sound to a group summary that does not exist.
        fun sounds() = manager.activeNotifications.map {
            if (it.notification.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY) "silent" else "with sound"
        }
        fun state() = "${sounds()}, ${runBlocking { AlertLogRepository.getAllEntries(context) }.size} log entries, " +
            GlobalAlertCache.readAlertsForLocation(context, BERLIN).map { it.id }

        add("old", T0 - 5 * HOUR)
        sync(0)
        assertEquals("[with sound], 1 log entries, [cap.old]", state())

        replace("old", "equal", 5)
        sync(15)
        assertEquals("Replaced silently", "[silent], 1 log entries, [cap.equal]", state())

        replace("equal", "higher", 20, level = "4; red; Extreme")
        sync(30)
        assertEquals("Announced again", "[with sound], 2 log entries, [cap.higher]", state())

        replace("higher", "gone", 35, shape = elsewhere)
        sync(45)
        assertEquals("[], 2 log entries, []", state())
    }

    private companion object {
        // A fixed clock (AGENTS.md rule 20): 2026-12-15T00:00:00Z.
        const val T0 = 1_797_292_800_000L
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val ORANGE = "3; orange; Severe"
    }
}
