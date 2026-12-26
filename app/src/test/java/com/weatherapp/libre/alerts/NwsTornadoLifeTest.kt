// Plays a recorded Tornado Warning on the phone, message by message, from its first to its end.
package com.weatherapp.libre.alerts

import android.app.Notification
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.weatherapp.libre.LocationItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

/**
 * tornado_whole_life.json: warned at 00:52 for four counties of North Carolina until 01:30. At 01:03 two are left out, at 01:10 a third one, and at
 * 01:22 the office says that the rest will run out. Minutes are those since 00:52.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en", shadows = [NwsSyncRig.RecordingNotificationManager::class])
class NwsTornadoLifeTest {

    /** Near South Mills in Camden County, the last one. The place does not matter to the answers, which the tests choose. */
    private val camden = LocationItem(
        id = 7L, name = "South Mills", admin1 = "North Carolina", country = "United States", countryCode = "US", latitude = 36.4446, longitude = -76.3277
    )
    private val phone = NwsSyncRig(listOf(camden))
    private val firstSent = Instant.parse("2026-12-24T05:52:00Z")
    private lateinit var savedZone: TimeZone
    private lateinit var savedLocale: Locale
    private var minute = 0L

    @Before
    fun setUp() {
        savedZone = TimeZone.getDefault()
        savedLocale = Locale.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(savedZone)
        Locale.setDefault(savedLocale)
    }

    private val issued get() = message(0)
    private val cancelledForGates get() = message(1)
    private val at0103 get() = message(2)
    private val at0110 get() = message(3)
    private val cancelledForPasquotank get() = message(4)
    private val at0122 get() = message(5)

    private fun message(index: Int): JsonObject =
        NwsRecordings.moved(NwsRecordings.alerts("tornado_whole_life")[index], Duration.between(firstSent, phone.time(0)))

    private fun waitUntil(minute: Long) {
        phone.pass(minute - this.minute)
        this.minute = minute
    }

    /** What the last sync did, with the end of each id for its number. */
    private fun syncListing(vararg messages: JsonObject): List<String> =
        phone.syncListing(*messages).split(", ").filter { it.isNotEmpty() }.map { it.substringAfterLast(' ') }

    /** The one alert on the screen is [message], with its own text and the time at which it was sent. */
    private fun assertShows(message: JsonObject, textBegins: String) {
        val recorded = message.getAsJsonObject("properties")
        val shown = DisplayAlert.activeAt(phone.context, phone.preferences, camden, Instant.now()).single()
        fun clock(name: String) = OffsetDateTime.parse(recorded.get(name).asString).atZoneSameInstant(ZoneId.of("America/New_York"))
            .format(DateTimeFormatter.ofPattern("EEE, MMM d • h:mm a", Locale.US))

        assertEquals(recorded.get("id").asString, shown.id)
        assertEquals(recorded.get("headline").asString, shown.headline)
        assertTrue(shown.description, shown.description.orEmpty().startsWith(textBegins))
        assertTrue(shown.times, shown.times.orEmpty().startsWith("Issued: ${clock("sent")} • Expires: ${clock("ends")} E"))
    }

    @Test
    fun whereTheWarningHoldsToItsEndItSoundsOnce() {
        assertEquals(listOf("sound"), syncListing(issued))
        assertShows(issued, "TORAKQ\n\nThe National Weather Service in Wakefield has issued a\n\n* Tornado Warning for...\nCamden County")

        waitUntil(11)
        assertEquals("The part for the other counties changes nothing", listOf("silent"), syncListing(cancelledForGates, at0103))
        assertShows(at0103, "At 103 AM EST, a severe thunderstorm capable of producing a tornado was located over Morgans Corner")

        waitUntil(18)
        assertEquals(listOf("silent"), syncListing(at0110, cancelledForPasquotank))
        assertShows(at0110, "At 110 AM EST, a severe thunderstorm capable of producing a tornado was located over South Mills")

        waitUntil(30)
        assertEquals(listOf("silent"), syncListing(at0122))
        assertShows(at0122, "The storm which prompted the warning has moved out of the area. Therefore, the warning will be allowed to expire.")

        waitUntil(37)
        assertEquals("01:29", listOf("stays"), syncListing(at0122))
        waitUntil(39)
        assertEquals("01:31, and its message is listed until 01:32", emptyList<String>(), syncListing(at0122))
        assertEquals(0, phone.notificationCount())
        assertEquals("One entry in the Alert Log", 1, AlertLogRepository.getAllEntries(phone.context).size)
    }

    /**
     * As it was sent, but with the highest damage threat at 01:03, which no recording has. The name is the service's own
     * (https://www.weather.gov/impacts/understanding).
     */
    @Test
    fun whereItRisesToTheHighestThreatTheEmergencySoundsAndIsNamed() {
        fun title() = phone.notificationOf(phone.shownAt(camden).single(), camden)!!.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        fun banner() = DisplayAlert.activeAt(phone.context, phone.preferences, camden, Instant.now()).single().title
        assertEquals(listOf("sound"), syncListing(issued))
        assertEquals("🚨 Tornado Warning" to "🚨 TORNADO WARNING", title() to banner())

        waitUntil(11)
        assertEquals(listOf("sound"), syncListing(cancelledForGates, withThreat(at0103, "CATASTROPHIC")))
        assertEquals("🚨 TORNADO EMERGENCY" to "🚨 TORNADO EMERGENCY", title() to banner())

        waitUntil(18)
        assertEquals("As it was sent, without the threat", listOf("silent"), syncListing(at0110))
        assertEquals("🚨 Tornado Warning" to "🚨 TORNADO WARNING", title() to banner())
        assertEquals(listOf("Tornado Warning", "TORNADO EMERGENCY"), AlertLogRepository.getAllEntries(phone.context).map { it.alertEvent }.reversed())
    }

    private fun withThreat(message: JsonObject, threat: String) = message.apply {
        getAsJsonObject("properties").getAsJsonObject("parameters").add("tornadoDamageThreat", JsonArray().apply { add(threat) })
    }

    /** Without a sync at the end: the phone knows it from every message. */
    @Test
    fun itLeavesTheScreenAtItsEndWithoutASync() {
        syncListing(issued)
        waitUntil(30)
        syncListing(at0122)

        waitUntil(37)
        assertEquals(1, phone.shownAt(camden).size)
        waitUntil(39)
        assertEquals(0, phone.shownAt(camden).size)
    }

    @Test
    fun aPlaceThatIsLeftOutIsFreeAtOnce() {
        syncListing(issued)
        waitUntil(11)
        assertEquals("Listed as cancelled", emptyList<String>(), syncListing(cancelledForGates))
        assertEquals(0, phone.notificationCount())
        assertEquals(emptyList<String>(), syncListing(cancelledForGates))
    }

    @Test
    fun aPlaceThatIsLeftOutLaterHasTheUpdateBefore() {
        syncListing(issued)
        waitUntil(11)
        assertEquals(listOf("silent"), syncListing(at0103))
        waitUntil(18)
        assertEquals(emptyList<String>(), syncListing(cancelledForPasquotank))
        assertEquals(0, phone.notificationCount())
    }

    @Test
    fun aPlaceThatIsLeftOutIsFreeAlsoWhenNothingIsListed() {
        syncListing(issued)
        waitUntil(11)
        assertEquals(emptyList<String>(), syncListing())
        assertEquals(0, phone.notificationCount())
    }
}
