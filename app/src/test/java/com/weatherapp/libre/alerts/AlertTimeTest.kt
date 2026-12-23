// Tests the parser of alert timestamps, the log entry's time and the shown expiry.
package com.weatherapp.libre.alerts

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertTimeTest {

    private lateinit var context: Context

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

    private val moment = Instant.parse("2026-12-07T07:59:01Z")

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        for (name in listOf("weather_location_prefs", "global_alert_cache_prefs", "alert_log_prefs")) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().apply()
        }
        context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE).edit()
            .putInt("app_location_tab_count", 1)
            .putInt("app_alert_consent_state", LocationPreferences.ALERT_CONSENT_OPT_IN)
            .apply()
        LocationPreferences(context).saveTabLocation(0, toronto)
    }

    private fun alert(sent: String?, expires: String) = UnifiedAlert(
        id = "time-1",
        source = AlertSource.ECCC,
        locationLat = toronto.latitude,
        locationLon = toronto.longitude,
        severity = AlertSeverity.ORANGE,
        eventNative = "Snowfall Warning",
        headline = "Snowfall Warning",
        description = "desc",
        instruction = null,
        onset = null,
        expires = expires,
        areaDesc = "Toronto",
        sent = sent
    )

    @Test
    fun readsUtc() = assertEquals(moment, AlertTime.parseOrNull("2026-12-07T07:59:01Z"))

    @Test
    fun readsAnOffset() = assertEquals(moment, AlertTime.parseOrNull("2026-12-07T01:59:01-06:00"))

    @Test
    fun readsARegionName() = assertEquals(moment, AlertTime.parseOrNull("2026-12-07T08:59:01+01:00[Europe/Paris]"))

    @Test
    fun readsTextWithSpacesAround() = assertEquals(moment, AlertTime.parseOrNull(" 2026-12-07T07:59:01Z "))

    @Test
    fun givesNullForWhatItCannotRead() {
        for (text in listOf(null, "", "   ", "not a date", "2026-13-40T99:00:00Z")) {
            assertNull("for <$text>", AlertTime.parseOrNull(text))
        }
    }

    @Test
    fun logEntryReadsASentTimeWithARegionName() = assertLogEntryTime("2026-12-07T08:59:01+01:00[Europe/Paris]")

    // Passes from the start on JDK 21, whose Instant.parse accepts an offset; kept against a return to a stricter parse.
    @Test
    fun logEntryReadsASentTimeWithAnOffset() = assertLogEntryTime("2026-12-07T01:59:01-06:00")

    private fun assertLogEntryTime(sent: String) {
        val provider = object : AlertProvider {
            override val source: AlertSource = AlertSource.ECCC
            override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult =
                AlertFetchResult.Success(listOf(alert(sent, "2099-01-01T00:00:00Z")))
        }
        val worker = TestListenableWorkerBuilder.from(context, AlertSyncWorker::class.java).build()
        worker.providerOverride = provider

        val entries = runBlocking {
            AlertLogRepository.clearAll(context)
            worker.doWork()
            AlertLogRepository.getAllEntries(context)
        }

        assertEquals(moment.toEpochMilli(), entries.single().timestampUtc)
    }

    @Test
    fun notificationShowsTheExpiryWithItsZone() {
        shadowOf(context.applicationContext as Application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val zone = TimeZone.getDefault()
        val locale = Locale.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Regina"))
            Locale.setDefault(Locale.US)

            AlertNotificationHelper.postUnifiedAlertNotification(
                context, alert(sent = null, expires = "2099-01-01T02:00:00+02:00"), toronto
            )

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val bigText = manager.activeNotifications.single().notification.extras
                .getCharSequence(Notification.EXTRA_BIG_TEXT).toString()
            assertTrue(bigText, bigText.contains("Wed, Dec 31 • 6:00 PM CST"))
        } finally {
            TimeZone.setDefault(zone)
            Locale.setDefault(locale)
        }
    }
}
