// Tests that the English words that the code uses as names for a value never reach the screen, also when the screen does not know one.
package com.weatherapp.libre

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.alerts.DisplayAlert
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr")
class InnerWordsStayInsideTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val now = Instant.parse("2026-12-24T01:00:00Z")

    @Test
    fun aWordThatTheScreenDoesNotKnowShowsNothing() {
        val window = DarkSkyWindow(now, now, 0, "Superb", 0, "Moon behind a tree")
        val period = VisibilityPeriod(now, now, "Half Light", 0.0, 0.0, "Dusk", "Some Clouds")
        val day = SolunarDaySummary(LocalDate.EPOCH, "Blue Moon", null, 0.0, null, null, null, null, emptyList(), emptyList(), 0, "Superb")
        assertEquals("", window.getLocalizedQualityLabel(context))
        assertEquals("", window.getLocalizedMoonStatus(context))
        assertEquals("", period.getLocalizedCategory(context))
        assertEquals("", period.getLocalizedTwilightStatus(context))
        assertEquals("No line for it", null, period.getLocalizedCloudCoverStatus(context))
        assertEquals("", day.getLocalizedRatingLabel(context))
        assertEquals("", SolunarPeriod(now, now, "Major", "Moonset ").getLocalizedCenterEvent(context))
    }

    @Test
    fun theKnownOnesAreInFrenchAsBefore() {
        val window = DarkSkyWindow(now, now, 0, "Good", 0, "Moon above horizon (45% ill.)")
        val period = VisibilityPeriod(now, now, "Low Light", 0.0, 0.0, "Civil Twilight", "45% Cloud Cover")
        assertEquals("Bonne", window.getLocalizedQualityLabel(context))
        assertEquals("Lune au-dessus de l'horizon (45\u00a0% illuminé)", window.getLocalizedMoonStatus(context))
        assertEquals("45\u00a0% Couverture nuageuse", period.getLocalizedCloudCoverStatus(context))
        assertEquals(null, period.copy(cloudCoverStatus = null).getLocalizedCloudCoverStatus(context))
    }

    @Test
    @Config(qualifiers = "en")
    fun andInEnglish() {
        assertEquals("Moon above horizon (45% illuminated)", DarkSkyWindow(now, now, 0, "Good", 0, "Moon above horizon (45% ill.)").getLocalizedMoonStatus(context))
        assertEquals("45% Cloud Cover", VisibilityPeriod(now, now, "", 0.0, 0.0, "", "45% Cloud Cover").getLocalizedCloudCoverStatus(context))
    }

    // A warning that its service sent without a name

    private val ottawa = LocationItem(name = "Ottawa", admin1 = "Ontario", country = "Canada", countryCode = "CA", latitude = 45.4215, longitude = -75.6972)

    private fun unnamed(source: AlertSource) = UnifiedAlert(
        id = "1", source = source, locationLat = ottawa.latitude, locationLon = ottawa.longitude, severity = AlertSeverity.ORANGE,
        eventNative = "Weather Alert", headline = null, description = null, instruction = null, onset = null, expires = null, areaDesc = "Ottawa sud"
    )

    private fun shown(source: AlertSource): DisplayAlert {
        val preferences = LocationPreferences(context).apply { saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN) }
        GlobalAlertCache.writeAlertsForLocation(context, ottawa, listOf(unnamed(source)))
        return DisplayAlert.activeAt(context, preferences, ottawa, now).single()
    }

    @Test
    fun aWarningWithoutANameHasOneInTheAppsLanguage() {
        val alert = shown(AlertSource.ECCC)
        assertEquals("Alerte météo", alert.event)
        assertEquals("🚨 ALERTE MÉTÉO", alert.title)
        assertEquals("Alerte météo en vigueur pour Ottawa, Ontario", alert.headline)
    }

    @Test
    fun itsNotificationHasTheWordsToo() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        LocationPreferences(context).saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        AlertNotificationHelper.postUnifiedAlertNotification(context, unnamed(AlertSource.ECCC), ottawa)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val texts = shadowOf(manager).allNotifications.single().extras
        assertEquals("🚨 Alerte météo", texts.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("Alerte météo en vigueur", texts.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals("Alerte météo en vigueur pour Ottawa sud", texts.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().lines().first())
    }

    @Test
    @Config(qualifiers = "en")
    fun andInEnglishTheOneItHad() {
        assertEquals("Weather Alert in effect for Ottawa, Ontario", shown(AlertSource.ECCC).headline)
        assertEquals("As MeteoAlarm's warnings said", "Weather Alert in effect for Ottawa sud", shown(AlertSource.METEOALARM).headline)
    }
}
