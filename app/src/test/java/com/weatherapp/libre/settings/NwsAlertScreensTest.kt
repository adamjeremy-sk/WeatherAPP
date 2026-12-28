// Tests how the alerts of the U.S. National Weather Service look on the banner, on the details screen and in the notification, in English and in French.
package com.weatherapp.libre.settings

import android.app.Notification
import android.app.NotificationManager
import android.view.View
import android.widget.TextView
import com.google.gson.JsonObject
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.alerts.NwsRecordings
import com.weatherapp.libre.alerts.NwsSyncRig.Companion.DULUTH
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.nws.NwsProvider
import com.weatherapp.libre.withDescendants
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NwsAlertScreensTest : MainScreenSettingsTestBase() {

    private lateinit var savedZone: TimeZone

    @Before
    fun setUpPhone() {
        savedZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun restoreZone() = TimeZone.setDefault(savedZone)

    // Tuesday, 30 December 2098, 9:30, to Wednesday, 18:00, both in Duluth; the phone is in New York, an hour ahead.
    private fun message(file: String, index: Int = 0): JsonObject = NwsRecordings.message(
        file, index, id = file, sent = Instant.parse("2098-12-30T15:30:00Z"), expires = Instant.parse("2099-01-01T00:00:00Z"),
        ends = Instant.parse("2099-01-01T00:00:00Z")
    )

    private fun cache(vararg messages: JsonObject, place: LocationItem = DULUTH): List<UnifiedAlert> {
        val client = NwsRecordings.clientAnswering(NwsRecordings.answerWith(messages.toList()))
        val result = runBlocking { NwsProvider(heldAlerts = { emptyList() }, httpClient = client).fetchAlertsForLocation(place) }
        return GlobalAlertCache.writeAlertsForLocation(app, place, (result as AlertFetchResult.Success).alerts).after
    }

    private val banner: View get() = main.findViewById(R.id.layoutAlertBanner)

    /** Read at once: with idle() in between, the clock of the main screen could set the banner to its own place when a minute begins. */
    private fun bannerTexts(place: LocationItem = DULUTH): String {
        main.alertBannerManager.updateAlertBanner(place)
        assertEquals(View.VISIBLE, banner.visibility)
        return banner.withDescendants().filterIsInstance<TextView>().filter { it.visibility == View.VISIBLE }.joinToString("\n") { it.text }
    }

    private fun detailsTexts(): String {
        bannerTexts()
        banner.performClick()
        return latest().texts().joinToString("\n")
    }

    private fun assertHolds(all: String, vararg parts: String) {
        for (part in parts) assertTrue("'$part' in $all", part in all)
    }

    @Test
    @Config(qualifiers = "en")
    fun theDetailsHaveTheTextTheAreaTheTimesAndTheSource() {
        cache(message("point_duluth"))

        assertHolds(
            detailsTexts(),
            "🚨 WINTER STORM WARNING",
            "Winter Storm Warning issued December 24 at 8:59AM CST until December 24 at 12:00PM CST by NWS Duluth MN",
            "Instructions:\nIf you must travel, keep an extra flashlight, food, and water in your vehicle in case of an emergency. Call 511",
            "Description:\n* WHAT...Heavy snow. Additional snow accumulations up to two inches. Winds gusting as high as 40 mph.\n\n* WHERE...Pine",
            "Area: Carlton/South St. Louis; Pine\nIssued: Tue, Dec 30 • 10:30 AM • Expires: Wed, Dec 31 • 7:00 PM EST",
            "Source: U.S. National Weather Service (NWS)"
        )
    }

    @Test
    @Config(qualifiers = "fr")
    fun onAFrenchPhoneTheServicesTextStaysEnglish() {
        cache(message("point_duluth"))

        assertHolds(
            detailsTexts(),
            "🚨 WINTER STORM WARNING",
            "Consignes\u00a0:\nIf you must travel, keep an extra flashlight",
            "Description\u00a0:\n* WHAT...Heavy snow.",
            "Région\u00a0: Carlton/South St. Louis; Pine\nÉmis\u00a0: mar. 30 déc. • 10:30 • Expire\u00a0: mer. 31 déc. • 19:00 EST",
            "Source\u00a0: National Weather Service des États-Unis (NWS)"
        )
    }

    /** An advisory makes no notification, but it is on the banner and among the details like the others. */
    @Test
    @Config(qualifiers = "en")
    fun anAdvisoryIsShownInTheApp() {
        assertEquals(listOf(true), cache(message("message_expired_event_goes_on")).map { it.isQuiet })

        assertHolds(bannerTexts(), "🚨 WINTER WEATHER ADVISORY", "Area: Municipality of Skagway", "Source: U.S. National Weather Service (NWS)")
        assertHolds(detailsTexts(), "🚨 WINTER WEATHER ADVISORY", "* WHAT...Snow. Additional snow accumulations around two inches.")
    }

    @Test
    @Config(qualifiers = "en")
    fun theSettingSaysThatAdvisoriesAreShownInTheAppOnly() =
        assertHolds(app.getString(R.string.alerts_settings_switch_desc), "Advisories of the United States are shown in the app only.")

    @Test
    @Config(qualifiers = "fr")
    fun theFrenchSettingSaysItToo() =
        assertHolds(app.getString(R.string.alerts_settings_switch_desc), "Les avis des États-Unis sont affichés dans l'application seulement.")

    @Test
    @Config(qualifiers = "en")
    fun theMostSevereComesFirst() {
        cache(message("point_guam", index = 1), message("extreme"), message("point_duluth"), message("point_guam", index = 0).also { rename(it, "rip") })

        val events = detailsTexts().lines().filter { it.startsWith("🚨") && "ALERTS" !in it }
        assertEquals(listOf("🚨 BLIZZARD WARNING", "🚨 WINTER STORM WARNING", "🚨 RIP CURRENT STATEMENT", "🚨 HIGH SURF ADVISORY"), events)
    }

    private fun rename(message: JsonObject, id: String) = message.getAsJsonObject("properties").addProperty("id", id)

    /** A place that was saved without a country code is known by the name of its country, or of the territory. */
    @Test
    @Config(qualifiers = "en")
    fun aPlaceWithoutACountryCodeIsCoveredToo() {
        for (country in listOf("United States", "Puerto Rico", "Guam", "U.S. Virgin Islands", "American Samoa", "Northern Mariana Islands")) {
            val place = DULUTH.copy(countryCode = null, country = country)
            cache(message("point_duluth"), place = place)
            assertHolds(bannerTexts(place), "🚨 WINTER STORM WARNING")
        }
    }

    @Test
    @Config(qualifiers = "fr")
    fun theNotificationNamesTheSourceAndHasATimeWithItsZone() {
        AlertNotificationHelper.postUnifiedAlertNotification(app, cache(message("point_duluth")).single(), DULUTH)

        val manager = app.getSystemService(NotificationManager::class.java)
        val text = manager.activeNotifications.single().notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()
        assertHolds(text, "Expire\u00a0: mer. 31 déc. • 19:00 EST\nSource\u00a0: National Weather Service des États-Unis (NWS)")
    }
}
