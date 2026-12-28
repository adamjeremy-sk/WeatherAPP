// Tests that the texts of the alert notification, its channels and the alert banner are in the phone's language.
// The French and English wording is that of gate R3.6b (items 1, 2, 6 and 12).
package com.weatherapp.libre.alerts

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.ThemedTestActivity
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.databinding.SectionAlertBannerBinding
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertTextLocaleTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    // No country name, so that the place is shown as "Ottawa"; the code alone routes it to Canada's alerts.
    private val ottawa = LocationItem(id = 1L, name = "Ottawa", countryCode = "CA", latitude = 45.4215, longitude = -75.6972)

    private lateinit var savedZone: TimeZone

    @Before
    fun setUp() {
        savedZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/Chicago"))
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        LocationPreferences(context).saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
    }

    @After
    fun tearDown() = TimeZone.setDefault(savedZone)

    /** Wednesday, 31 December 2098, 18:00 in Chicago (CST), so that the alert is active whenever the test runs. */
    private fun alert(
        id: String = "a1",
        event: String = "Orage",
        headline: String? = null,
        instruction: String? = "Restez à l'abri",
        description: String? = null,
        source: AlertSource = AlertSource.ECCC,
        sent: String? = "2098-12-30T09:30:00-06:00",
        expires: String? = "2098-12-31T18:00:00-06:00",
        isTest: Boolean = false,
    ) = UnifiedAlert(
        id = id, source = source, locationLat = ottawa.latitude, locationLon = ottawa.longitude,
        severity = AlertSeverity.RED, eventNative = event, headline = headline, description = description,
        instruction = instruction, onset = null, expires = expires, areaDesc = "Ottawa-Centre", sent = sent, isTest = isTest,
    )

    private val notifications get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun posted(alert: UnifiedAlert): Notification {
        AlertNotificationHelper.postUnifiedAlertNotification(context, alert, ottawa, "America/Chicago", alert.isTest)
        return shadowOf(notifications).allNotifications.single()
    }

    private fun Notification.text(key: String) = extras.getCharSequence(key).toString()
    private fun Notification.title() = text(Notification.EXTRA_TITLE)
    private fun Notification.summary() = text(Notification.EXTRA_TEXT)
    private fun Notification.bigText() = text(Notification.EXTRA_BIG_TEXT)

    private fun banner(vararg alerts: UnifiedAlert): SectionAlertBannerBinding {
        val activity = Robolectric.buildActivity(ThemedTestActivity::class.java).setup().get()
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        GlobalAlertCache.writeAlertsForLocation(activity, ottawa, alerts.toList())
        AlertBannerManager(activity, binding, LocationPreferences(activity)).updateAlertBanner(ottawa)
        return SectionAlertBannerBinding.bind(binding.layoutAlertBanner.root)
    }

    private fun channelTexts(): List<String> {
        AlertNotificationHelper.createNotificationChannels(context)
        return listOf(AlertNotificationHelper.CHANNEL_SEVERE_ID, AlertNotificationHelper.CHANNEL_DEFAULT_ID)
            .map { notifications.getNotificationChannel(it) }
            .flatMap { listOf(it.name.toString(), it.description) }
    }

    @Test
    @Config(qualifiers = "fr")
    fun frenchNotification_withInstruction() {
        val notification = posted(alert())

        assertEquals(
            "Orage en vigueur pour Ottawa-Centre\n\nConsignes\u00a0:\nRestez à l'abri\n\nRégion\u00a0: Ottawa-Centre\n" +
                "Expire\u00a0: mer. 31 déc. • 18:00 CST\n" +
                "Source\u00a0: Environnement et Changement climatique Canada (ECCC / Protocole CAP-CP)",
            notification.bigText()
        )
        assertEquals(2, notification.bigText().split("Source\u00a0:").size)
        assertEquals("Orage en vigueur", notification.summary())
        assertEquals("🚨 Orage", notification.title())
    }

    @Test
    @Config(qualifiers = "fr")
    fun frenchNotification_withDescriptionNoExpiryFromMeteoAlarm() {
        val notification = posted(
            alert(instruction = null, description = "Fortes pluies", source = AlertSource.METEOALARM, expires = null, isTest = true)
        )

        assertEquals(
            "Orage en vigueur pour Ottawa-Centre\n\nDescription\u00a0:\nFortes pluies\n\nRégion\u00a0: Ottawa-Centre\n" +
                "En vigueur jusqu'à nouvel ordre\nSource\u00a0: MeteoAlarm (UE)",
            notification.bigText()
        )
        assertEquals("TEST — Orage", notification.title())
    }

    @Test
    @Config(qualifiers = "en")
    fun englishNotification() {
        val notification = posted(alert(event = "Storm", instruction = "Take shelter", source = AlertSource.METEOALARM))

        assertEquals(
            "Storm in effect for Ottawa-Centre\n\nInstructions:\nTake shelter\n\nArea: Ottawa-Centre\n" +
                "Expires: Wed, Dec 31 • 6:00 PM CST\nSource: MeteoAlarm (EU)",
            notification.bigText()
        )
        assertEquals("Storm in effect", notification.summary())
    }

    @Test
    @Config(qualifiers = "fr")
    fun frenchChannels() = assertEquals(
        listOf(
            "Alertes météo importantes",
            "Avertissements des services météorologiques officiels",
            "Veilles et bulletins météo",
            "Veilles, avis et bulletins météorologiques spéciaux des services météorologiques officiels",
        ),
        channelTexts()
    )

    @Test
    @Config(qualifiers = "en")
    fun englishChannels() = assertEquals(
        listOf(
            "Severe weather alerts",
            "Warnings from official weather services",
            "Weather watches and statements",
            "Watches, advisories and special weather statements from official weather services",
        ),
        channelTexts()
    )

    @Test
    @Config(qualifiers = "fr")
    fun frenchBanner_ofTwoAlerts() {
        val banner = banner(alert("a1"), alert("a2", event = "Vent"))

        assertEquals("🚨 2 ALERTES MÉTÉO EN VIGUEUR", banner.tvAlertHeaderTitle.text.toString())
        assertEquals("Touchez pour voir les détails", banner.tvAlertHeadline.text.toString())
        assertEquals(
            "Source\u00a0: Environnement et Changement climatique Canada (ECCC / Protocole CAP-CP)", banner.tvAlertSource.text.toString()
        )
    }

    @Test
    @Config(qualifiers = "fr")
    fun frenchBanner_ofTwoAlertsFromTwoSources() = assertEquals(
        "Plusieurs sources d'alerte",
        banner(alert("a1"), alert("a2", source = AlertSource.METEOALARM)).tvAlertSource.text.toString()
    )

    @Test
    @Config(qualifiers = "en")
    fun englishBanner_ofTwoAlerts() {
        val banner = banner(alert("a1"), alert("a2", event = "Wind"))

        assertEquals("🚨 2 ACTIVE WEATHER ALERTS", banner.tvAlertHeaderTitle.text.toString())
        assertEquals("Tap to view details", banner.tvAlertHeadline.text.toString())
        assertEquals("Source: Environment and Climate Change Canada (ECCC / CAP-CP Protocol)", banner.tvAlertSource.text.toString())
    }

    @Test
    @Config(qualifiers = "fr")
    fun frenchBanner_withoutHeadline() {
        val banner = banner(alert(isTest = true))

        assertEquals("Orage en vigueur pour Ottawa", banner.tvAlertHeadline.text.toString())
        assertEquals("TEST — ORAGE", banner.tvAlertHeaderTitle.text.toString())
    }

    @Test
    @Config(qualifiers = "fr")
    fun frenchBanner_showsTheAreaAndBothTimes() = assertEquals(
        "Région\u00a0: Ottawa-Centre\nÉmis\u00a0: mar. 30 déc. • 09:30 • Expire\u00a0: mer. 31 déc. • 18:00 CST",
        banner(alert()).tvAlertDetails.text.toString()
    )

    @Test
    @Config(qualifiers = "en")
    fun englishBanner_showsTheAreaAndBothTimes() = assertEquals(
        "Area: Ottawa-Centre\nIssued: Tue, Dec 30 • 9:30 AM • Expires: Wed, Dec 31 • 6:00 PM CST",
        banner(alert()).tvAlertDetails.text.toString()
    )

    @Test
    @Config(qualifiers = "fr")
    fun frenchBanner_withoutAnExpirySaysSoInWordsOfItsOwn() = assertEquals(
        "Région\u00a0: Ottawa-Centre\nÉmis\u00a0: mar. 30 déc. • 09:30 • En vigueur jusqu'à nouvel ordre",
        banner(alert(expires = null)).tvAlertDetails.text.toString()
    )

    @Test
    @Config(qualifiers = "en")
    fun banner_withASendTimeAndNoExpirySaysUntilFurtherNotice() = assertEquals(
        "Area: Ottawa-Centre\nIssued: Tue, Dec 30 • 9:30 AM • In effect until further notice",
        banner(alert(expires = null)).tvAlertDetails.text.toString()
    )

    @Test
    @Config(qualifiers = "en")
    fun banner_withoutAReadableSendTimeShowsTheAreaOnly() =
        assertEquals("Area: Ottawa-Centre", banner(alert(sent = "yesterday")).tvAlertDetails.text.toString())

    @Test
    @Config(qualifiers = "en")
    fun banner_withAnUnreadableExpiryShowsTheAreaOnly() =
        assertEquals("Area: Ottawa-Centre", banner(alert(expires = "soon")).tvAlertDetails.text.toString())
}
