// Tests the MeteoAlarm provider on the live MeteoGate responses recorded on 2026-12-21.
package com.weatherapp.libre.alerts

import com.google.gson.JsonParser
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.MeteoAlarmProvider
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailMemo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLiveLinks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Duration
import java.time.Instant

/** The expected warnings come from expected.json, written by expected.py, which shares nothing with the app. */
class MeteoGateRecordedTest {

    @get:Rule
    val cache = TemporaryFolder()

    // RETRIEVED.json: the time of the recording.
    private val now = Instant.parse("2026-12-21T23:43:38Z")

    private val service = FakeMeteoGate({ now.toEpochMilli() }).apply {
        addRecorded("GR", pages = 1)
        addRecorded("NO", pages = 1)
        addRecorded("FR", pages = 2)
    }

    private val annecy = place("Annecy", "FR", 45.8992, 6.1294)

    private fun place(name: String, country: String, latitude: Double, longitude: Double) =
        LocationItem(name = name, countryCode = country, latitude = latitude, longitude = longitude)

    private fun alertsAt(place: LocationItem, language: String = "en"): List<UnifiedAlert> = runBlocking {
        val provider = MeteoAlarmProvider(
            api = service,
            detailMemo = MeteoGateDetailMemo(),
            nowMillis = { now.toEpochMilli() },
            liveLinks = MeteoGateLiveLinks(),
            phoneLanguage = { language }
        )
        val result = provider.fetchAlertsForLocation(place)
        assertTrue("Expected Success, got $result", result is AlertFetchResult.Success)
        (result as AlertFetchResult.Success).alerts
    }

    private fun assertExpected(place: LocationItem, count: Int) {
        val expected = JsonParser.parseString(FakeMeteoGate.resource("expected.json")).asJsonObject
            .getAsJsonArray("${place.countryCode}/${place.name}")
            .associate { it.asJsonArray[0].asString to severityOf(it.asJsonArray[1].asString) }
        assertEquals(count, expected.size)
        val alerts = alertsAt(place)
        assertEquals(count, alerts.size)
        assertEquals(expected, alerts.associate { it.id to it.severity })
    }

    /** MeteoAlarm awareness levels: 2 yellow, 3 orange, 4 red. */
    private fun severityOf(awarenessLevel: String): AlertSeverity = when (awarenessLevel.first()) {
        '2' -> AlertSeverity.YELLOW
        '3' -> AlertSeverity.ORANGE
        '4' -> AlertSeverity.RED
        else -> throw AssertionError("Unexpected awareness level $awarenessLevel")
    }

    @Test
    fun mytileneHasFourAlerts() = assertExpected(place("Mytilene", "GR", 39.11, 26.5547), 4)

    // Four warnings have a box around Thessaloniki; the exact shapes of two of them do not hold it.
    @Test
    fun thessalonikiHasTwoAlerts() = assertExpected(place("Thessaloniki", "GR", 40.6401, 22.9444), 2)

    @Test
    fun honningsvagHasOneAlert() = assertExpected(place("Honningsvag", "NO", 70.9821, 25.9704), 1)

    @Test
    fun annecyHasTwoAlerts() = assertExpected(annecy, 2)

    @Test
    fun osloHasNone() = assertExpected(place("Oslo", "NO", 59.9139, 10.7522), 0)

    @Test
    fun parisHasNone() = assertExpected(place("Paris", "FR", 48.8566, 2.3522), 0)

    @Test
    fun textsAreInThePhonesLanguage() {
        val avalanches = { language: String -> alertsAt(annecy, language).single { it.id == "2.49.0.0.250.0.FR.20261221160031.483028" } }

        assertEquals("Vigilance jaune avalanches", avalanches("fr").eventNative)
        assertEquals("Moderate avalanches warning", avalanches("en").eventNative)
        assertEquals("Greek is not in the message, so English", "Moderate avalanches warning", avalanches("el").eventNative)
        // Annecy is the chief town of Haute-Savoie (NUTS FR718 in the message, area 8 of 13).
        assertEquals("Haute-Savoie", avalanches("fr").areaDesc)
    }

    /** In the words of the message, whose Norwegian and English blocks name the service differently. */
    @Test
    fun theServiceThatIssuedAWarningIsNamed() {
        val honningsvag = place("Honningsvag", "NO", 70.9821, 25.9704)

        assertEquals(setOf("METEO-FRANCE"), alertsAt(annecy, "fr").map { it.senderName }.toSet())
        assertEquals(listOf("Meteorologisk Institutt"), alertsAt(honningsvag, "nb").map { it.senderName })
        assertEquals(listOf("MET Norway"), alertsAt(honningsvag, "de").map { it.senderName })
        assertEquals(setOf("Hnms Forecaster"), alertsAt(place("Mytilene", "GR", 39.11, 26.5547)).map { it.senderName }.toSet())
    }

    // MeteoAlarm tags Norwegian "no"; a phone set to Norwegian says "nb" or "nn".
    @Test
    fun norwegianPhoneGetsNorwegianTexts() {
        val honningsvag = place("Honningsvag", "NO", 70.9821, 25.9704)

        assertEquals(listOf("Kuling"), alertsAt(honningsvag, "nb").map { it.eventNative })
        assertEquals(listOf("Kuling"), alertsAt(honningsvag, "nn").map { it.eventNative })
        assertEquals(listOf("Gale"), alertsAt(honningsvag, "de").map { it.eventNative })
    }

    @Test
    fun fiveWindowsCoverTheLastDaysWithoutAGap() {
        alertsAt(place("Mytilene", "GR", 39.11, 26.5547))

        val requests = service.listRequests
        assertEquals(5, requests.size)
        assertEquals(setOf("2026-12-21T23:43:38Z/2026-12-22T22:43:38Z"), requests.map { it.active }.toSet())
        for (request in requests) {
            assertEquals(Duration.ofMinutes(24 * 60 - 1), Duration.between(request.sentFrom, request.sentTo))
        }
        val newestFirst = requests.sortedByDescending { it.sentTo }
        assertEquals("5 minutes ahead, for a phone clock that is slow", now.plusSeconds(300), newestFirst.first().sentTo)
        for ((newer, older) in newestFirst.zipWithNext()) assertEquals(newer.sentFrom, older.sentTo)
    }

    // The avalanche warning of 06:00 was superseded in the afternoon, by one that is not in the listing any more; the
    // message of 16:00 does not refer to it. Without a sign from the provider it would stay on screen beside the new one.
    @Test
    fun annecysMorningWarningGivesWayToTheAfternoonOne() {
        val morning = "2.49.0.0.250.0.FR.20261221060034.181028"
        val liveLinks = MeteoGateLiveLinks()
        var clock = Instant.parse("2026-12-21T12:00:00Z")
        val service = FakeMeteoGate({ clock.toEpochMilli() }).apply { addRecorded("FR", pages = 2) }
        fun alerts(): List<UnifiedAlert> {
            val provider = MeteoAlarmProvider(
                api = service,
                detailMemo = MeteoGateDetailMemo(),
                nowMillis = { clock.toEpochMilli() },
                cacheDirectory = cache.root,
                liveLinks = liveLinks,
                phoneLanguage = { "fr" }
            )
            return (runBlocking { provider.fetchAlertsForLocation(annecy) } as AlertFetchResult.Success).alerts
        }
        assertEquals(listOf(morning), alerts().map { it.id })

        clock = now
        assertEquals(
            mapOf("2.49.0.0.250.0.FR.20261221160031.483028" to listOf(morning), "2.49.0.0.250.0.FR.20261221160030.036025" to emptyList()),
            alerts().associate { it.id to it.references }
        )
    }

    @Test
    fun referencesAndMessageTypeAreKept() {
        val update = alertsAt(place("Honningsvag", "NO", 70.9821, 25.9704)).single()

        assertEquals("Update", update.msgType)
        assertEquals(listOf("2.49.0.1.578.0.20261221125604.074"), update.references)
        assertEquals("2026-12-21T19:09:24+00:00", update.sent)
    }
}
