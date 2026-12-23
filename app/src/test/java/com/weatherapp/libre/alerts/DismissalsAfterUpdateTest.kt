// Tests that an update of the app keeps the dismissals of the warnings that are still stored for their place, and no others (audit L17).
package com.weatherapp.libre.alerts

import android.app.Application
import android.content.Context
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DismissalsAfterUpdateTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val preferences = LocationPreferences(app)
    private val settings = app.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
    private val ottawa = LocationPreferences.DEFAULT_OTTAWA
    private val halifax = LocationPreferences.DEFAULT_HALIFAX

    @Before
    fun setUp() {
        settings.edit().putInt("app_last_run_version_code", 31).commit()
    }

    private fun warning(id: String) = UnifiedAlert(
        id = id, source = AlertSource.ECCC, locationLat = 0.0, locationLon = 0.0, severity = AlertSeverity.ORANGE, eventNative = "Wind",
        headline = id, description = null, instruction = null, onset = null, expires = "2099-01-01T00:00:00Z", areaDesc = null
    )

    private fun dismissals(): Set<String> = settings.all.keys.filter { it.startsWith("app_alert_dismissed_") }.toSet()

    @Test
    fun onlyTheDismissalsOfStoredWarningsStay() {
        // An id as Environment Canada gives them, with dots, and one with the separator of the key in it.
        val ids = listOf("urn:oid:2.49.0.1.124.1234", "gale_2_x")
        GlobalAlertCache.writeAlertsForLocation(app, ottawa, ids.map(::warning))
        for (id in ids + "ended") preferences.dismissAlert(id, ottawa)
        // The same warning at a place where it is no longer stored.
        preferences.dismissAlert(ids.first(), halifax)
        assertEquals(4, dismissals().size)

        preferences.checkAndPerformVersionMigration(32)

        for (id in ids) assertTrue(id, preferences.isAlertDismissed(id, ottawa))
        assertFalse(preferences.isAlertDismissed("ended", ottawa))
        assertFalse(preferences.isAlertDismissed(ids.first(), halifax))
        assertEquals(2, dismissals().size)
    }

    @Test
    fun aStartOfTheSameVersionTouchesNoDismissal() {
        preferences.dismissAlert("ended", ottawa)
        preferences.checkAndPerformVersionMigration(31)
        assertTrue(preferences.isAlertDismissed("ended", ottawa))
    }

    /** What a damaged entry held is not known, so nothing is taken away for its place. */
    @Test
    fun aDamagedCacheEntryKeepsTheDismissalsOfItsPlace() {
        app.getSharedPreferences("global_alert_cache_prefs", Context.MODE_PRIVATE).edit()
            .putString(GlobalAlertCache.cacheKey(ottawa), "{ damaged").commit()
        preferences.dismissAlert("gale", ottawa)
        preferences.dismissAlert("gale", halifax)

        preferences.checkAndPerformVersionMigration(32)

        assertTrue(preferences.isAlertDismissed("gale", ottawa))
        assertFalse(preferences.isAlertDismissed("gale", halifax))
    }

    @Test
    fun theUserSChoiceAboutAlertsStays() {
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
        preferences.checkAndPerformVersionMigration(32)
        assertEquals(LocationPreferences.ALERT_CONSENT_OPT_OUT, preferences.getAlertConsentState())
    }
}
