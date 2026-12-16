package com.weatherapp.libre.alerts

import android.app.NotificationManager
import android.content.Context
import com.google.gson.GsonBuilder
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.cache.AlertSeverityTypeAdapter
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

/**
 * Expired alerts leave the cache reads and the notification shade (R3.2: N-11, N-12); the banner test is in
 * AlertBannerManagerTest and the worker test in AlertSyncWorkerTest, where their setups live.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertExpiryTest {

    private lateinit var context: Context
    private lateinit var notificationManager: NotificationManager

    private val ottawa = LocationItem(
        id = 1L,
        name = "Ottawa",
        admin1 = "Ontario",
        country = "Canada",
        countryCode = "CA",
        latitude = 45.4215,
        longitude = -75.6972,
    )

    // Moments named by the gate prompt (R3.2 step 1.1).
    private val gateDay = Instant.parse("2026-12-15T00:00:00Z")
    private val afterExpiry = Instant.parse("2100-01-01T00:00:00Z")
    private val farFuture = "2099-01-01T00:00:00Z"
    private val longAgo = "2020-01-01T00:00:00Z"

    private val gson = GsonBuilder()
        .registerTypeAdapter(AlertSeverity::class.java, AlertSeverityTypeAdapter())
        .create()

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        context = app
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        LocationPreferences(context).saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
    }

    private fun alert(id: String, expires: String?) = UnifiedAlert(
        id = id,
        source = AlertSource.ECCC,
        locationLat = ottawa.latitude,
        locationLon = ottawa.longitude,
        severity = AlertSeverity.ORANGE,
        eventNative = "Snowfall Warning",
        headline = "Snowfall Warning in effect",
        description = null,
        instruction = null,
        onset = null,
        expires = expires,
        areaDesc = "Ottawa"
    )

    /** Puts [alerts] into the cache as raw JSON, because writeAlertsForLocation would drop the expired ones. */
    private fun putRawEntry(vararg alerts: UnifiedAlert) {
        context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(GlobalAlertCache.cacheKey(ottawa), gson.toJson(GlobalAlertCache.CacheEntry(alerts.toList())))
            .commit()
    }

    /** The ids stored for [ottawa], read straight from the prefs, with no expiry filter. */
    private fun storedIds(): List<String>? {
        val json = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)
            .getString(GlobalAlertCache.cacheKey(ottawa), null) ?: return null
        return gson.fromJson(json, GlobalAlertCache.CacheEntry::class.java).alerts.map { it.id }
    }

    // a. read filter

    @Test
    fun a1_alertIsReadBackBeforeItExpires() {
        GlobalAlertCache.writeAlertsForLocation(context, ottawa, listOf(alert("future", farFuture)))

        val ids = GlobalAlertCache.readAlertsForLocation(context, ottawa, now = gateDay).map { it.id }

        assertEquals(listOf("future"), ids)
    }

    @Test
    fun a2_alertIsNotReadBackAfterItExpired() {
        GlobalAlertCache.writeAlertsForLocation(context, ottawa, listOf(alert("future", farFuture)))

        val ids = GlobalAlertCache.readAlertsForLocation(context, ottawa, now = afterExpiry).map { it.id }

        assertEquals(emptyList<String>(), ids)
    }

    @Test
    fun a3_alertWithoutExpiryIsReadBackAtBothMoments() {
        GlobalAlertCache.writeAlertsForLocation(context, ottawa, listOf(alert("no-expiry", null)))

        assertEquals(listOf("no-expiry"), GlobalAlertCache.readAlertsForLocation(context, ottawa, now = gateDay).map { it.id })
        assertEquals(listOf("no-expiry"), GlobalAlertCache.readAlertsForLocation(context, ottawa, now = afterExpiry).map { it.id })
    }

    // c. removeExpiredForLocation

    @Test
    fun c1_removeExpiredReturnsTheExpiredAlertAndKeepsTheFutureOne() {
        putRawEntry(alert("expired", longAgo), alert("future", farFuture))

        val removed = GlobalAlertCache.removeExpiredForLocation(context, ottawa, now = gateDay)

        assertEquals(listOf("expired"), removed.map { it.id })
        assertEquals(listOf("future"), storedIds())
    }

    @Test
    fun c2_removeExpiredCalledAgainReturnsNothing() {
        putRawEntry(alert("expired", longAgo), alert("future", farFuture))
        GlobalAlertCache.removeExpiredForLocation(context, ottawa, now = gateDay)

        val removedAgain = GlobalAlertCache.removeExpiredForLocation(context, ottawa, now = gateDay)

        assertEquals(emptyList<UnifiedAlert>(), removedAgain)
    }

    @Test
    fun c3_removeExpiredForALocationWithoutEntryReturnsNothing() {
        assertEquals(emptyList<UnifiedAlert>(), GlobalAlertCache.removeExpiredForLocation(context, ottawa, now = gateDay))
    }

    @Test
    fun c4_removeExpiredRemovesACorruptEntryAndReturnsNothing() {
        val prefs = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(GlobalAlertCache.cacheKey(ottawa), "not json{").commit()

        val removed = GlobalAlertCache.removeExpiredForLocation(context, ottawa, now = gateDay)

        assertEquals(emptyList<UnifiedAlert>(), removed)
        assertFalse("The corrupt entry must be removed", prefs.contains(GlobalAlertCache.cacheKey(ottawa)))
    }

    // d. notification timeout (N-12). postUnifiedAlertNotification reads the clock itself, so the expected
    // timeout is measured from the test's own clock, with the 60 s tolerance the gate prompt gives.

    private fun postedTimeoutAfter(alert: UnifiedAlert): Long {
        AlertNotificationHelper.postUnifiedAlertNotification(context, alert, ottawa)
        val posted = shadowOf(notificationManager).getNotification(AlertNotificationHelper.notificationIdFor(alert.id, ottawa))
        assertNotNull("The notification of ${alert.id} must be posted", posted)
        return posted.timeoutAfter
    }

    private fun millisUntil(moment: String): Long = Duration.between(Instant.now(), Instant.parse(moment)).toMillis()

    @Test
    fun d1_notificationOfAFutureAlertTimesOutAtItsExpiry() {
        val timeoutAfter = postedTimeoutAfter(alert("future", farFuture))

        assertEquals(millisUntil(farFuture).toDouble(), timeoutAfter.toDouble(), 60_000.0)
    }

    @Test
    fun d2_alertThatHasExpiredIsNotPosted() {
        AlertNotificationHelper.postUnifiedAlertNotification(context, alert("expired", longAgo), ottawa)

        assertEquals(0, shadowOf(notificationManager).allNotifications.size)
    }

    @Test
    fun d3_notificationWithoutExpiryHasNoTimeout() {
        assertEquals(0L, postedTimeoutAfter(alert("no-expiry", null)))
    }

    @Test
    fun d4_expiryWithAnOffsetGivesTheSameTimeout() {
        val timeoutAfter = postedTimeoutAfter(alert("offset", "2099-01-01T02:00:00+02:00"))

        assertEquals(millisUntil(farFuture).toDouble(), timeoutAfter.toDouble(), 60_000.0)
    }
}
