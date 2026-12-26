// Tests how the app reads the answers of the U.S. National Weather Service that were recorded on 2026-12-24.
package com.weatherapp.libre.alerts

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.nws.NwsProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * The expected values were read from the files by hand, by the rules of gate R6.6: the severity of the message as a colour, "announced"
 * for the significance W or A in its VTEC code, and `ends` as its expiry. Without `ends` that is null when the code has no end either, else `expires`.
 */
class NwsRecordedTest {

    private val place = LocationItem(name = "Duluth", countryCode = "US", latitude = 46.7867, longitude = -92.1005)

    private fun alertsIn(answer: String, now: Instant = NwsRecordings.RECORDED_AT): List<UnifiedAlert> {
        val provider = NwsProvider(heldAlerts = { emptyList() }, httpClient = NwsRecordings.clientAnswering(answer), clock = Clock.fixed(now, ZoneOffset.UTC))
        val result = runBlocking { provider.fetchAlertsForLocation(place) }
        assertTrue("Expected Success, got $result", result is AlertFetchResult.Success)
        return (result as AlertFetchResult.Success).alerts
    }

    private fun summaryOf(file: String, now: Instant = NwsRecordings.RECORDED_AT): List<String> = alertsIn(NwsRecordings.answer(file), now).map {
        "${it.eventNative}, ${it.severity}, ${if (it.isQuiet) "quiet" else "announced"}, ${it.expires}"
    }

    @Test
    fun theAnswersForPlacesAreReadWhole() {
        assertEquals(listOf("Winter Storm Warning, ORANGE, announced, 2026-12-24T12:00:00-06:00"), summaryOf("point_duluth"))
        assertEquals(listOf("Winter Storm Warning, ORANGE, announced, 2026-12-24T18:00:00-06:00"), summaryOf("point_grand_marais"))
        assertEquals(
            listOf(
                "Rip Current Statement, YELLOW, quiet, 2026-12-26T16:00:00+10:00",
                "High Surf Advisory, INFO, quiet, 2026-12-25T04:00:00+10:00"
            ),
            summaryOf("point_guam")
        )
        assertEquals(listOf("Coastal Flood Statement, INFO, quiet, 2026-12-26T08:00:00-10:00"), summaryOf("point_honolulu"))
        assertEquals(
            listOf(
                "Flood Warning, ORANGE, announced, null",
                "Flood Warning, ORANGE, announced, 2026-12-24T14:45:00-05:00",
                "Flood Watch, ORANGE, announced, 2026-12-25T07:00:00-05:00"
            ),
            summaryOf("point_newark")
        )
        assertEquals(listOf("Rip Current Statement, YELLOW, quiet, 2026-12-27T17:00:00-04:00"), summaryOf("point_san_juan"))
        assertEquals(
            listOf(
                "Flood Warning, ORANGE, announced, 2026-12-24T12:45:00-05:00",
                "Freeze Warning, ORANGE, announced, 2026-12-25T08:00:00-05:00",
                "Freeze Watch, ORANGE, announced, 2026-12-26T09:00:00-05:00"
            ),
            summaryOf("point_valdosta")
        )
        assertEquals(emptyList<String>(), summaryOf("point_anchorage"))
    }

    @Test
    fun theOtherAlertsInForceAreRead() {
        assertEquals(
            listOf(
                "Blizzard Warning, RED, announced, 2026-12-24T12:00:00-06:00",
                "Blizzard Warning, RED, announced, 2026-12-25T03:00:00-07:00"
            ),
            summaryOf("extreme")
        )
        assertEquals(
            listOf(
                "Gale Warning, YELLOW, announced, 2026-12-26T07:00:00-05:00",
                "Wind Advisory, YELLOW, quiet, 2026-12-25T07:00:00-05:00"
            ),
            summaryOf("several_references")
        )
        // The first one has the second highest damage threat, "considerable", so it keeps its own severity.
        assertEquals(
            listOf(
                "Flash Flood Warning, ORANGE, announced, 2026-12-24T13:45:00-05:00",
                "Severe Thunderstorm Warning, ORANGE, announced, 2026-12-24T12:00:00-05:00",
                "Severe Thunderstorm Warning, ORANGE, announced, 2026-12-24T12:00:00-05:00",
                "Flash Flood Warning, ORANGE, announced, 2026-12-24T14:15:00-05:00"
            ),
            summaryOf("storm_with_shape")
        )
    }

    @Test
    fun withoutAnEventCodeTheNameDecides() {
        assertEquals(
            listOf(
                "Special Weather Statement, YELLOW, quiet, 2026-12-24T12:00:00-05:00",
                "Air Quality Alert, UNKNOWN, quiet, 2026-12-25T21:00:00-07:00",
                "Special Weather Statement, YELLOW, quiet, 2026-12-24T12:00:00-05:00",
                "Special Weather Statement, YELLOW, quiet, 2026-12-24T11:45:00-06:00",
                "Special Weather Statement, YELLOW, quiet, 2026-12-24T15:00:00-09:00",
                "Special Weather Statement, YELLOW, quiet, 2026-12-24T20:00:00-05:00"
            ),
            summaryOf("no_vtec")
        )
        // A made-up one would have to change more than the codes, so these only lose theirs.
        fun quietWithoutCode(file: String, index: Int) = alertsIn(
            NwsRecordings.answerWith(listOf(NwsRecordings.alerts(file)[index].also { it.parameters().remove("VTEC") }))
        ).single().isQuiet
        assertEquals("Freeze Warning", false, quietWithoutCode("point_valdosta", 1))
        assertEquals("Freeze Watch", false, quietWithoutCode("point_valdosta", 2))
        assertEquals("High Surf Advisory", true, quietWithoutCode("point_guam", 1))
    }

    private fun JsonObject.parameters(): JsonObject = getAsJsonObject("properties").getAsJsonObject("parameters")

    @Test
    fun whatIsOverAndWhatIsATestIsLeftOut() {
        for (file in listOf("ended_cancelled", "ended_replaced", "test_message")) assertEquals(file, emptyList<String>(), summaryOf(file))
    }

    /** The code EXP comes before the end: of the Coastal Flood Advisory 18 minutes, of the Tornado Warning 8. */
    @Test
    fun aMessageThatAnnouncesTheEndIsInForceUntilThen() {
        assertEquals(listOf("Coastal Flood Advisory, INFO, quiet, 2026-12-24T12:00:00-05:00"), summaryOf("ended_expired"))
        assertEquals(emptyList<String>(), summaryOf("ended_expired", Instant.parse("2026-12-24T17:00:00Z")))

        val last = NwsRecordings.answerWith(listOf(NwsRecordings.alerts("tornado_whole_life").last()))
        val warning = alertsIn(last, Instant.parse("2026-12-24T06:22:00Z")).single()
        assertEquals(listOf("RED", "2026-12-24T01:30:00-05:00"), listOf(warning.severity.name, warning.expires))
        assertEquals("The phone holds nothing before it, so it is not announced any more", true, warning.isQuiet)
        assertEquals("Its message is listed until 01:32", emptyList<UnifiedAlert>(), alertsIn(last, Instant.parse("2026-12-24T06:30:00Z")))
    }

    /** At 17:30 UTC the second message is over since half an hour, its event only at 23:00. */
    @Test
    fun anExpiredMessageOfARunningEventIsInForce() = assertEquals(
        listOf(
            "Winter Weather Advisory, YELLOW, quiet, 2026-12-24T09:00:00-09:00",
            "Coastal Flood Advisory, INFO, quiet, 2026-12-24T15:00:00-08:00"
        ),
        summaryOf("message_expired_event_goes_on", Instant.parse("2026-12-24T17:30:00Z"))
    )

    /** The codes end with "-000000T0000Z/": until further notice. */
    @Test
    fun aCodeWithoutAnEndGivesNoExpiry() =
        assertEquals(listOf("Flood Warning, ORANGE, announced, null", "Flood Warning, ORANGE, announced, null"), summaryOf("no_end"))

    /** The time of the first and the third has passed at 17:30 UTC. They are listed, so they are in force. */
    @Test
    fun withoutAnEndAndACodeTheMessagesOwnTimeCountsUntilItHasPassed() = assertEquals(
        listOf(null, "2026-12-25T21:00:00-07:00", null, "2026-12-24T11:45:00-06:00", "2026-12-24T15:00:00-09:00", "2026-12-24T20:00:00-05:00"),
        alertsIn(NwsRecordings.answer("no_vtec"), Instant.parse("2026-12-24T17:30:00Z")).map { it.expires }
    )

    /**
     * Without a code two events are announced beside the warnings and watches: by the service's definitions (NWSI 10-518) they are a
     * threat to life now, or an evacuation. Neither was recorded, so the recorded emergency gets their names from the service's list.
     */
    @Test
    fun ofTheEventsWithoutACodeOnlyTwoMoreAreAnnounced() {
        val evening = Instant.parse("2026-12-22T06:00:00Z")
        assertEquals(
            listOf("Local Area Emergency, RED, quiet, 2026-12-22T00:32:44-07:00", "Local Area Emergency, RED, quiet, null"),
            summaryOf("emergency_without_code", evening)
        )
        fun isQuietAs(event: String): Boolean {
            val alert = NwsRecordings.message("emergency_without_code", id = "e", sent = evening, expires = evening.plusSeconds(3600), ends = null, event = event)
            return alertsIn(NwsRecordings.answerWith(listOf(alert)), evening).single().isQuiet
        }
        for (event in listOf("Civil Emergency Message", "Evacuation Immediate", "EVACUATION IMMEDIATE", "Civil Danger Warning")) assertEquals(event, false, isQuietAs(event))
        for (event in listOf("911 Telephone Outage", "Child Abduction Emergency", "Blue Alert")) assertEquals(event, true, isQuietAs(event))
    }

    /**
     * No recorded message has either word, so they are put into recorded ones here. The names of the two emergencies are the service's own
     * (https://www.weather.gov/impacts/understanding); for a thunderstorm it has none.
     */
    @Test
    fun theHighestDamageThreatOfAnEventIsRedAndHasItsOwnName() {
        fun severityOf(file: String, index: Int, threat: String?): String {
            val now = NwsRecordings.RECORDED_AT
            val alert = NwsRecordings.message(file, index, id = "a", sent = now, expires = now.plusSeconds(3600), ends = now.plusSeconds(3600), threat = threat)
            return alertsIn(NwsRecordings.answerWith(listOf(alert))).single().let { "${it.eventNative} ${it.severity}" }
        }
        assertEquals("FLASH FLOOD EMERGENCY RED", severityOf("storm_with_shape", 3, "CATASTROPHIC"))
        assertEquals("Flash Flood Warning ORANGE", severityOf("storm_with_shape", 3, "CONSIDERABLE"))
        assertEquals(
            "SEVERE THUNDERSTORM WARNING REMAINS IN EFFECT UNTIL NOON EST FOR EAST CENTRAL ONTARIO COUNTY RED",
            severityOf("storm_with_shape", 1, "DESTRUCTIVE")
        )
        assertEquals("Severe Thunderstorm Warning ORANGE", severityOf("storm_with_shape", 1, "CONSIDERABLE"))
        assertEquals("TORNADO EMERGENCY RED", severityOf("tornado_whole_life", 0, "CATASTROPHIC"))
        assertEquals("Tornado Warning RED", severityOf("tornado_whole_life", 0, null))
    }

    /** The word for another kind of storm, and one that is not the highest, change nothing. No other event has a highest threat. */
    @Test
    fun onlyTheHighestThreatOfTheEventItselfCounts() {
        fun nameWith(file: String, index: Int, parameter: String, threat: String): String {
            val alert = NwsRecordings.alerts(file)[index].also { it.parameters().add(parameter, JsonArray().apply { add(threat) }) }
            return alertsIn(NwsRecordings.answerWith(listOf(alert)), Instant.parse("2026-12-24T05:55:00Z")).single().let { "${it.eventNative} ${it.severity}" }
        }
        assertEquals("Tornado Warning RED", nameWith("tornado_whole_life", 0, "tornadoDamageThreat", "DESTRUCTIVE"))
        assertEquals("Severe Thunderstorm Warning ORANGE", nameWith("storm_with_shape", 1, "thunderstormDamageThreat", "CATASTROPHIC"))
        assertEquals("Flood Warning ORANGE", nameWith("no_end", 0, "flashFloodDamageThreat", "CATASTROPHIC"))
        assertEquals("Winter Storm Warning ORANGE", nameWith("point_duluth", 0, "tornadoDamageThreat", "CATASTROPHIC"))
    }

    /** The headline as it was recorded; the first message of a warning often has none. */
    @Test
    fun aDestructiveThunderstormHasTheHeadlineOfTheOfficeForItsName() {
        fun nameWith(threat: String, change: (JsonObject) -> Unit = {}): String {
            val alert = NwsRecordings.alerts("storm_with_shape")[1]
            alert.parameters().add("thunderstormDamageThreat", JsonArray().apply { add(threat) })
            change(alert.parameters())
            return alertsIn(NwsRecordings.answerWith(listOf(alert))).single().eventNative
        }

        assertEquals("SEVERE THUNDERSTORM WARNING REMAINS IN EFFECT UNTIL NOON EST FOR EAST CENTRAL ONTARIO COUNTY", nameWith("DESTRUCTIVE"))
        assertEquals("Severe Thunderstorm Warning", nameWith("CONSIDERABLE"))
        assertEquals("Severe Thunderstorm Warning", nameWith("DESTRUCTIVE") { it.remove("NWSheadline") })
        for (other in listOf(" ", "TORNADO EMERGENCY", "FLASH FLOOD EMERGENCY", "TORNADO WATCH")) {
            val name = nameWith("DESTRUCTIVE") { it.add("NWSheadline", JsonArray().apply { add(other) }) }
            assertEquals("'$other' would read as another event", "Severe Thunderstorm Warning", name)
        }
    }

    /** A message can have several codes. What another one of them says is over neither ends the message nor makes it a warning. */
    @Test
    fun ofSeveralCodesThoseThatGoOnCount() {
        fun summaryWith(vararg codes: String): String {
            val alert = NwsRecordings.alerts("message_expired_event_goes_on")[1]
            alert.parameters().add("VTEC", JsonArray().apply { codes.forEach(::add) })
            return alertsIn(NwsRecordings.answerWith(listOf(alert))).joinToString { if (it.isQuiet) "quiet" else "announced" }
        }
        val advisory = "/O.CON.KSEW.CF.Y.0035.261224T1700Z-261224T2300Z/"
        fun warning(action: String) = "/O.$action.KSEW.CF.W.0035.261224T1700Z-261224T2300Z/"
        fun watch(action: String) = "/O.$action.KSEW.CF.A.0035.261224T1700Z-261224T2300Z/"

        assertEquals("quiet", summaryWith(advisory))
        for (over in listOf("CAN", "UPG")) {
            assertEquals("quiet", summaryWith(warning(over), advisory))
            assertEquals("quiet", summaryWith(advisory, watch(over)))
            assertEquals("announced", summaryWith(warning(over), watch("CON")))
            assertEquals("All of it is over", "", summaryWith(warning(over), watch(over)))
        }
        assertEquals("announced", summaryWith(advisory, warning("CON")))
    }

    /** The phone sees each for the first time here: a warning that is about to run out is not announced any more, unless another part goes on. */
    @Test
    fun aWarningThatIsFirstSeenAsItRunsOutIsQuiet() {
        fun isQuietWith(vararg codes: String): Boolean {
            val alert = NwsRecordings.alerts("point_duluth")[0]
            alert.parameters().add("VTEC", JsonArray().apply { codes.forEach(::add) })
            return alertsIn(NwsRecordings.answerWith(listOf(alert))).single().isQuiet
        }
        fun code(action: String, significance: Char) = "/O.$action.KDLH.WS.$significance.0009.000000T0000Z-261224T1800Z/"

        assertEquals(true, isQuietWith(code("EXP", 'W')))
        assertEquals(true, isQuietWith(code("EXP", 'A')))
        assertEquals("Only the advisory goes on", true, isQuietWith(code("EXP", 'W'), code("CON", 'Y')))
        assertEquals(false, isQuietWith(code("EXP", 'W'), code("CON", 'A')))
        assertEquals("The other one is over", true, isQuietWith(code("EXP", 'W'), code("CAN", 'A')))
        assertEquals(false, isQuietWith(code("CON", 'W')))
    }

    /** The High Surf Advisory of Guam ends at 18:00 UTC, its message is replaced by 19:45. */
    @Test
    fun anEventThatHasEndedIsOverWhileItsMessageIsStillListed() =
        assertEquals(listOf("Rip Current Statement, YELLOW, quiet, 2026-12-26T16:00:00+10:00"), summaryOf("point_guam", Instant.parse("2026-12-24T18:30:00Z")))

    @Test
    fun theOtherFieldsAreKept() {
        val warning = alertsIn(NwsRecordings.answer("point_duluth")).single()

        assertEquals("urn:oid:2.49.0.1.840.0.e859b3e8ebe7910b60e25d9c989fc2363627709a.007.1", warning.id)
        assertEquals(AlertSource.NWS, warning.source)
        assertEquals(place.latitude, warning.locationLat, 0.0)
        assertEquals(place.longitude, warning.locationLon, 0.0)
        assertEquals("Winter Storm Warning issued December 24 at 8:59AM CST until December 24 at 12:00PM CST by NWS Duluth MN", warning.headline)
        assertEquals("Carlton/South St. Louis; Pine", warning.areaDesc)
        assertEquals("2026-12-24T08:59:00-06:00", warning.sent)
        assertEquals("Update", warning.msgType)
        // Two that were current when it was sent and ten that had expired.
        assertEquals(12, warning.references.size)
        assertEquals("urn:oid:2.49.0.1.840.0.38827c0b119b8b43b1cc6aa39a4cec06862c9705.008.1", warning.references.first())
        assertTrue(warning.references.toString(), warning.references.all { it.startsWith("urn:oid:2.49.0.1.840.0.") })
    }

    @Test
    fun theLinesOfAParagraphAreJoined() = assertEquals(
        "* WHAT...Heavy snow. Additional snow accumulations up to two inches. Winds gusting as high as 40 mph.\n\n" +
            "* WHERE...Pine and Carlton and South St. Louis Counties.\n\n" +
            "* WHEN...Until noon CST today.\n\n" +
            "* IMPACTS...Plan on slippery road conditions. Visibilities may drop below 1/4 mile due to falling and blowing snow.",
        alertsIn(NwsRecordings.answer("point_duluth")).single().description
    )

    @Test
    fun listsAndHeadlinesKeepTheirLines() {
        val texts = alertsIn(NwsRecordings.answer("point_newark")).map { it.description.orEmpty() }
        assertTrue(texts[0], texts[0].startsWith("...The Flood Warning continues for the following rivers in New Jersey...\n\nPassaic River At Chatham"))
        assertTrue(
            texts[0],
            "* ADDITIONAL DETAILS...\n- At 10:15 AM EST Thursday the stage was 6.8 feet.\n- Bankfull stage is 6.0 feet.\n" +
                "- Recent Activity...The maximum river stage in the 24 hours ending at 10:15 AM EST Thursday was 6.8 feet.\n- Forecast" in texts[0]
        )
        assertTrue(texts[1], "* WHERE...Mercer County in central New Jersey...\nMiddlesex County in northern New Jersey...\nMorris County" in texts[1])

        val surf = alertsIn(NwsRecordings.answer("point_honolulu")).single().description.orEmpty()
        assertTrue(
            surf,
            surf.startsWith(
                "...MINOR COASTAL FLOODING DURING HIGH TIDE...\n" +
                    "...HIGH SURF WARNING FOR NORTH FACING SHORES OF NIIHAU KAUAI OAHU MOLOKAI AND MAUI...\n" +
                    "...HIGH SURF ADVISORY FOR WEST FACING SHORES OF KAUAI AND OAHU...\n\n.Peak monthly high tides combined with water levels running higher"
            )
        )
    }

    @Test
    fun theInstructionsAreJoinedToo() = assertEquals(
        "Take steps now to protect tender plants from the cold.\n\nTo prevent water pipes from freezing; wrap or drain or allow them to drip slowly.",
        alertsIn(NwsRecordings.answer("point_valdosta"))[1].instruction
    )
}
