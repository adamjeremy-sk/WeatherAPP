// Tests the alerts of the U.S. National Weather Service in the test menu of debug builds.
package com.weatherapp.libre.alerts

import android.content.Context
import com.weatherapp.libre.alerts.NwsSyncRig.Companion.DULUTH
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NwsTestHarnessTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val toronto = DULUTH.copy(id = 3L, name = "Toronto", country = "Canada", countryCode = "CA", latitude = 43.6532, longitude = -79.3832)

    private fun inject(fixture: NwsTestHarness.Fixture) = runBlocking { NwsTestHarness.inject(context, fixture, listOf(DULUTH, toronto)) }

    @Test
    fun aWarningGoesToThePlacesInTheUnitedStates() {
        val alert = inject(NwsTestHarness.Fixture.BLIZZARD_WARNING).single()

        assertEquals("Duluth, Minnesota Region (Test)", alert.areaDesc)
        assertEquals(AlertSeverity.RED, alert.severity)
        assertEquals("Marked as a test in the cache", listOf(true), GlobalAlertCache.readAlertsForLocation(context, DULUTH).map { it.isTest })
        assertEquals(listOf("Blizzard Warning" to true), AlertLogRepository.getAllEntries(context).map { it.alertEvent to it.isTest })
    }

    @Test
    fun anAdvisoryIsShownInTheAppOnly() {
        val alert = inject(NwsTestHarness.Fixture.WINTER_WEATHER_ADVISORY).single()

        assertEquals(true, alert.isQuiet)
        assertEquals(listOf(alert.id), GlobalAlertCache.readAlertsForLocation(context, DULUTH).map { it.id })
        assertEquals(0, AlertLogRepository.getAllEntries(context).size)
    }
}
