// Tests that a warning which becomes more severe under the same id is announced again, and one that does not stays silent.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertSeverityRiseTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: MeteoGateSyncRig
    private var minutes = 0L

    @Before
    fun newPhone() {
        phone = MeteoGateSyncRig(folder.newFolder())
    }

    /** One sync 15 minutes after the last that gets the warning "w" with [severity]; the banner, the notification and the log after it. */
    private fun sync(severity: AlertSeverity, expires: String = "2099-01-02T00:00:00Z"): String {
        val alert = UnifiedAlert(
            id = "cap.w", source = AlertSource.METEOALARM, locationLat = BERLIN.latitude, locationLon = BERLIN.longitude,
            severity = severity, eventNative = "Wind", headline = "Warning cap.w", description = null, instruction = null,
            onset = null, expires = expires, areaDesc = "Berlin", sent = "2026-12-14T19:00:00Z"
        )
        val provider = object : AlertProvider {
            override val source = AlertSource.METEOALARM
            override suspend fun fetchAlertsForLocation(location: LocationItem) = AlertFetchResult.Success(listOf(alert))
        }
        minutes += 15
        val shown = phone.sync(minutes, provider)
        val cached = GlobalAlertCache.readAlertsForLocation(phone.context, BERLIN).single().severity
        return "$shown, $cached, ${runBlocking { AlertLogRepository.getAllEntries(phone.context) }.size} log entries"
    }

    @Test
    fun riseUnderTheSameIdIsAnnouncedAgain() {
        assertEquals("w (sound), YELLOW, 1 log entries", sync(AlertSeverity.YELLOW))
        assertEquals("w (sound), RED, 2 log entries", sync(AlertSeverity.RED))
        assertEquals("Once", "w (sound), RED, 2 log entries", sync(AlertSeverity.RED))
    }

    // Another expiry alone re-posts the notification silently; that must not replace the one with sound.
    @Test
    fun riseWithAnotherExpiryKeepsItsSound() {
        sync(AlertSeverity.ORANGE)
        assertEquals("w (sound), RED, 2 log entries", sync(AlertSeverity.RED, expires = "2099-01-03T00:00:00Z"))
    }

    @Test
    fun severityThatFallsOrStaysIsNotAnnounced() {
        sync(AlertSeverity.RED)
        assertEquals("w (sound), RED, 1 log entries", sync(AlertSeverity.RED))
        assertEquals("w (sound), ORANGE, 1 log entries", sync(AlertSeverity.ORANGE))
        assertEquals("w (silent), YELLOW, 1 log entries", sync(AlertSeverity.YELLOW, expires = "2099-01-03T00:00:00Z"))
    }
}
