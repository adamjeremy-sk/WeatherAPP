// Follows a place in a territory of the United States from the place search to the notification: the search gives its code and no name of a country.
package com.weatherapp.libre.alerts

import android.app.Notification
import com.weatherapp.libre.WeatherRepository
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.routing.AlertProviderRouter
import com.weatherapp.libre.alerts.utils.CountryCodeResolver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en", shadows = [NwsSyncRig.RecordingNotificationManager::class])
class NwsTerritoryTest {

    /**
     * In the form of the service's answers. That San Juan has the code PR and no country was seen in a live search on 2026-12-24
     * (docs/sources/nws-2026-12-24/README.md); the coordinates are those of the recorded point.
     */
    private val sanJuan = runBlocking {
        val answer = """{"results": [{"id": 4568127, "name": "San Juan", "latitude": 18.4655, "longitude": -66.1057, "country_code": "PR", "admin1": "San Juan"}]}"""
        WeatherRepository(NwsRecordings.clientAnswering(answer)).searchLocations("San Juan").getOrThrow().single()
    }

    @Test
    fun aWarningForSanJuanIsAnnouncedAndShown() {
        assertNull(sanJuan.country)
        val phone = NwsSyncRig(listOf(sanJuan))
        val saved = phone.preferences.getTabLocation(0)
        val code = runBlocking { CountryCodeResolver.resolveAndCacheCountryCode(phone.context, saved, phone.preferences) }
        assertEquals("The provider that a sync takes", AlertSource.NWS, AlertProviderRouter.getProviderForCountryCode(code)?.source)

        fun flood() = NwsRecordings.message(
            "storm_with_shape", 3, id = "f", sent = phone.time(0), expires = phone.time(60), ends = phone.time(60)
        )
        // As recorded: a statement that is shown in the app only.
        fun current() = NwsRecordings.message("point_san_juan", id = "r", sent = phone.time(0), expires = phone.time(600), ends = phone.time(600))
        assertEquals("f sound, r in the app only", phone.syncListing(flood(), current()))

        val shown = DisplayAlert.activeAt(phone.context, phone.preferences, saved, Instant.now())
        assertEquals(listOf("🚨 FLASH FLOOD WARNING", "🚨 RIP CURRENT STATEMENT"), shown.map { it.title })
        assertEquals(setOf("Source: U.S. National Weather Service (NWS)"), shown.map { it.source }.toSet())
        assertTrue(shown[1].area, shown[1].area.orEmpty().startsWith("Area: San Juan and Vicinity"))

        val warning = phone.shownAt(saved).single { it.id == "f" }
        val text = phone.notificationOf(warning, saved)!!.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()
        assertTrue(text, text.startsWith("Flash Flood Warning issued") && text.endsWith("Source: U.S. National Weather Service (NWS)"))
    }

    @Test
    fun everyTerritoryIsCoveredByItsCodeAlone() {
        for (code in listOf("PR", "GU", "VI", "AS", "MP")) {
            val phone = NwsSyncRig(listOf(sanJuan.copy(countryCode = code)))
            phone.syncListing(NwsRecordings.message("point_duluth", id = "w", sent = phone.time(0), expires = phone.time(60), ends = phone.time(60)))
            val place = phone.preferences.getTabLocation(0)
            assertEquals(code, 1, DisplayAlert.activeAt(phone.context, phone.preferences, place, Instant.now()).size)
        }
    }
}
