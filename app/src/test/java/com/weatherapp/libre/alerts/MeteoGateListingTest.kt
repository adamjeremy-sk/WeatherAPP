// Tests how a country's warnings are listed (pages, language) and how the exact area is matched, on made-up warnings.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.ring
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.square
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.providers.MeteoAlarmProvider
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailMemo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLiveLinks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeteoGateListingTest {

    private val elsewhere = square(8.0, 47.0, 8.5, 47.5)

    private fun service(pageSize: Int = 100) = FakeMeteoGate({ T0 }, pageSize)

    private fun fetch(service: FakeMeteoGate, location: LocationItem = BERLIN): AlertFetchResult = runBlocking {
        MeteoAlarmProvider(
            api = service,
            detailMemo = MeteoGateDetailMemo(),
            nowMillis = { T0 },
            liveLinks = MeteoGateLiveLinks(),
            phoneLanguage = { "en" }
        ).fetchAlertsForLocation(location)
    }

    private fun idsOf(result: AlertFetchResult): List<String> {
        assertTrue("Expected Success, got $result", result is AlertFetchResult.Success)
        return (result as AlertFetchResult.Success).alerts.map { it.id }
    }

    private fun at(latitude: Double, longitude: Double) = BERLIN.copy(latitude = latitude, longitude = longitude)

    /** The first [count] requests as "level language page"; a window of several pages is first checked against the level filter. */
    private fun sequence(service: FakeMeteoGate, count: Int): List<String> = service.listRequests.take(count).map {
        val level = when (it.level?.first()) {
            null -> "all"
            '1' -> "green"
            else -> "warnings"
        }
        "$level ${it.language} ${it.page}"
    }

    private val filterCheck = listOf("all null 1", "warnings null 1", "green null 1")

    @Test
    fun warningOnlyOnPageThreeIsFound() {
        val service = service()
        repeat(200) { service.addWarning("other$it", T0 - HOUR, shape = elsewhere) }
        service.addWarning("berlin", T0 - HOUR)

        assertEquals(listOf("cap.berlin"), idsOf(fetch(service)))
        assertEquals(3, service.listRequests.maxOf { it.page })
    }

    @Test
    fun oneLanguageIsReadWhenEveryWarningIsInIt() {
        val service = service(pageSize = 10)
        repeat(29) { service.addWarning("other$it", T0 - HOUR, shape = elsewhere, languages = listOf("de", "en")) }
        service.addWarning("berlin", T0 - HOUR, languages = listOf("de", "en"))

        assertEquals(listOf("cap.berlin"), idsOf(fetch(service)))
        // The window that holds them: the check, page 1 of 6 in both languages, the total of English, then the 3 pages of German alone.
        assertEquals(filterCheck + listOf("warnings de 1", "warnings en 1", "warnings de 2", "warnings de 3"), sequence(service, 7))
        assertEquals("Four empty windows follow", 11, service.listRequests.size)
    }

    @Test
    fun languageFilterIsRefusedWhenItWouldHideAWarning() {
        val service = service(pageSize = 10)
        repeat(30) { service.addWarning("other$it", T0 - HOUR, shape = elsewhere, languages = listOf("de")) }
        service.addWarning("berlin", T0 - HOUR, languages = listOf("fr"))

        assertEquals(listOf("cap.berlin"), idsOf(fetch(service)))
        assertEquals(
            filterCheck + listOf("warnings de 1", "warnings null 2", "warnings null 3", "warnings null 4"),
            sequence(service, 7)
        )
    }

    // 120 features in German and 90 in English, of which 10 warnings are in English only: 120 x 2 is not 210.
    @Test
    fun warningsInTheOtherLanguageOnlyAreRead() {
        val service = service()
        repeat(40) { service.addWarning("german$it", T0 - HOUR, languages = listOf("de")) }
        repeat(80) { service.addWarning("both$it", T0 - HOUR, languages = listOf("de", "en")) }
        repeat(10) { service.addWarning("english$it", T0 - HOUR, languages = listOf("en")) }

        val ids = idsOf(fetch(service))

        assertEquals(130, ids.toSet().size)
        assertEquals(10, ids.count { it.startsWith("cap.english") })
        assertEquals(filterCheck + listOf("warnings de 1", "warnings null 2", "warnings null 3"), sequence(service, 6))
    }

    // 60 warnings in German and English, one in German only and the red one in French only, both on page 2: 61 x 2 is the
    // whole total of 122, and page 1 is all in the German listing.
    @Test
    fun warningOfALanguageThatPageOneDoesNotShowIsRead() {
        val service = service()
        repeat(60) { service.addWarning("both$it", T0 - HOUR, shape = elsewhere, languages = listOf("de", "en")) }
        service.addWarning("german", T0 - HOUR, shape = elsewhere, languages = listOf("de"))
        service.addWarning("red", T0 - HOUR, languages = listOf("fr"), level = "4; red; Extreme")

        assertEquals(listOf("cap.red"), idsOf(fetch(service)))
        assertEquals(filterCheck + listOf("warnings de 1", "warnings en 1", "warnings null 2"), sequence(service, 6))
        assertEquals("Four empty windows follow", 10, service.listRequests.size)
    }

    // 50 warnings in German only, 50 in English only and 50 in both: 100 x 2 is the whole total, by coincidence.
    @Test
    fun coincidenceOfTheTotalsHidesNoWarning() {
        val service = service()
        repeat(25) { service.addWarning("both$it", T0 - HOUR, languages = listOf("de", "en")) }
        repeat(1) { service.addWarning("english$it", T0 - HOUR, languages = listOf("en")) }
        repeat(50) { service.addWarning("german$it", T0 - HOUR, languages = listOf("de")) }
        repeat(25) { service.addWarning("bothToo$it", T0 - HOUR, languages = listOf("de", "en")) }
        repeat(49) { service.addWarning("englishToo$it", T0 - HOUR, languages = listOf("en")) }

        assertEquals(150, idsOf(fetch(service)).toSet().size)
    }

    private val north = square(13.0, 52.5, 14.0, 53.0)
    private val south = square(13.0, 52.0, 14.0, 52.5)

    // One message: yellow for the south, red for the north, both in English and both "area 0" of their block.
    @Test
    fun blocksOfOneLanguageKeepTheirOwnAreaAndLevel() {
        val service = service()
        service.addBlocks("mixed", T0 - HOUR, listOf(FakeMeteoGate.Block("en", YELLOW, south), FakeMeteoGate.Block("en", RED, north)))

        val inNorth = (fetch(service, at(52.7, 13.4)) as AlertFetchResult.Success).alerts.single()
        assertEquals("Block 1 (en), Area of block 1, RED", "${inNorth.eventNative}, ${inNorth.areaDesc}, ${inNorth.severity}")
        val inSouth = (fetch(service, at(52.3, 13.4)) as AlertFetchResult.Success).alerts.single()
        assertEquals("Block 0 (en), Area of block 0, YELLOW", "${inSouth.eventNative}, ${inSouth.areaDesc}, ${inSouth.severity}")
    }

    @Test
    fun mostSevereBlockThatHoldsThePlaceIsShown() {
        val wide = square(13.0, 52.0, 14.0, 53.0)
        for (red in listOf(north, wide)) {
            val service = service()
            service.addBlocks("mixed", T0 - HOUR, listOf(FakeMeteoGate.Block("en", YELLOW, wide), FakeMeteoGate.Block("en", RED, red)))

            assertEquals("Block 1 (en)", (fetch(service, at(52.7, 13.4)) as AlertFetchResult.Success).alerts.single().eventNative)
        }
    }

    // One message whose red part is over while its yellow part goes on.
    @Test
    fun blockInForceIsShownThoughAMoreSevereOneHasExpired() {
        val wide = square(13.0, 52.0, 14.0, 53.0)
        val red = FakeMeteoGate.Block("en", RED, wide, expiresMillis = T0 - 60_000L)
        val yellow = FakeMeteoGate.Block("en", YELLOW, wide)
        for (blocks in listOf(listOf(red, yellow), listOf(yellow, red))) {
            val service = service()
            service.addBlocks("mixed", T0 - 2 * HOUR, blocks)
            service.alwaysActive += "mixed"

            assertEquals(listOf("YELLOW"), (fetch(service) as AlertFetchResult.Success).alerts.map { it.severity.name })
        }
    }

    // Only German was read, and the phone is English: the English block of the same area is known by its place in the message.
    @Test
    fun textsOfAnUnreadLanguageAreStillFound() {
        val service = service(pageSize = 4)
        service.addBlocks(
            "mixed", T0 - HOUR,
            listOf(
                FakeMeteoGate.Block("de", YELLOW, south), FakeMeteoGate.Block("de", RED, north),
                FakeMeteoGate.Block("en", YELLOW, south), FakeMeteoGate.Block("en", RED, north)
            )
        )
        repeat(4) { service.addWarning("other$it", T0 - HOUR, shape = elsewhere, languages = listOf("de", "en"), level = YELLOW) }

        val alert = (fetch(service, at(52.7, 13.4)) as AlertFetchResult.Success).alerts.single()
        assertTrue(service.listRequests.any { it.language == "de" && it.page == 2 })
        assertEquals("Block 3 (en), RED", "${alert.eventNative}, ${alert.severity}")
    }

    @Test
    fun moreThanSixtyPagesInAWindowIsAFailure() {
        val service = service(pageSize = 1)
        repeat(61) { service.addWarning("other$it", T0 - HOUR, shape = elsewhere) }

        val result = fetch(service)

        assertTrue("Expected Failure, got $result", result is AlertFetchResult.Failure)
        val firstWindow = service.listRequests.groupBy { it.datetime }.values.first()
        assertEquals(60, firstWindow.size)
    }

    @Test
    fun warningSentFourDaysAgoIsFound() {
        val service = service()
        service.addWarning("berlin", T0 - 4 * 24 * HOUR)

        assertEquals(listOf("cap.berlin"), idsOf(fetch(service)))
    }

    @Test
    fun supersededWarningIsNotReturned() {
        val service = service()
        service.addWarning("old", T0 - 2 * HOUR)
        service.addWarning("new", T0 - HOUR)
        service.supersede("old")

        assertEquals(listOf("cap.new"), idsOf(fetch(service)))
    }

    @Test
    fun pointInAHoleDoesNotMatch() {
        val withHole = "[${ring(13.0, 52.0, 14.0, 53.0)},${ring(13.3, 52.4, 13.6, 52.6)}]"
        val inline = service().apply { addWarning("hole", T0 - HOUR, shape = withHole) }
        val linked = service().apply { addWarning("hole", T0 - HOUR, shape = withHole, box = square(13.0, 52.0, 14.0, 53.0)) }

        for (service in listOf(inline, linked)) {
            assertEquals(emptyList<String>(), idsOf(fetch(service)))
            assertEquals(listOf("cap.hole"), idsOf(fetch(service, at(52.2, 13.1))))
        }
    }

    @Test
    fun pointInTheSecondPartOfAMultiPolygonMatches() {
        val twoParts = "[${square(8.0, 47.0, 8.5, 47.5)},${square(13.0, 52.0, 14.0, 53.0)}]"
        val inline = service().apply { addWarning("parts", T0 - HOUR, shape = twoParts, shapeType = "MultiPolygon") }
        val linked = service().apply {
            addWarning("parts", T0 - HOUR, shape = twoParts, shapeType = "MultiPolygon", box = square(8.0, 47.0, 14.0, 53.0))
        }

        for (service in listOf(inline, linked)) {
            assertEquals(listOf("cap.parts"), idsOf(fetch(service)))
            assertEquals("Between the parts", emptyList<String>(), idsOf(fetch(service, at(50.0, 11.0))))
        }
    }

    // The shape reaches past the box here, so only the box test decides at its edge.
    @Test
    fun edgeOfTheBoxBelongsToTheBox() {
        val service = service()
        service.addWarning("edge", T0 - HOUR, shape = square(12.0, 51.0, 15.0, 54.0), box = square(13.0, 52.0, 14.0, 53.0))

        for (corner in listOf(at(52.0, 13.0), at(52.0, 14.0), at(53.0, 13.0), at(53.0, 14.0))) {
            assertEquals(listOf("cap.edge"), idsOf(fetch(service, corner)))
        }
        assertEquals(emptyList<String>(), idsOf(fetch(service, at(52.5, 14.0001))))
    }

    @Test
    fun shapeOfAWarningWhoseBoxIsElsewhereIsNotFetched() {
        val service = service()
        service.addWarning("far", T0 - HOUR, shape = elsewhere, box = elsewhere)

        assertEquals(emptyList<String>(), idsOf(fetch(service)))
        assertEquals(emptyList<String>(), service.shapeRequests + service.messageRequests)
    }

    @Test
    fun areaNameComesFromTheAreaThatHoldsTheLocation() {
        val service = service()
        service.addWarning("areas", T0 - HOUR, shape = elsewhere, area = 0)
        service.addWarning("areas", T0 - HOUR, area = 2)

        val alert = (fetch(service) as AlertFetchResult.Success).alerts.single()
        assertEquals("Area 2", alert.areaDesc)
    }

    @Test
    fun cancelMessageIsPassedOn() {
        val service = service()
        service.addWarning("ended", T0 - HOUR, msgType = "Cancel")

        assertEquals("Cancel", (fetch(service) as AlertFetchResult.Success).alerts.single().msgType)
    }

    private companion object {
        // A fixed clock (AGENTS.md rule 20): 2026-12-15T00:00:00Z.
        const val T0 = 1_797_292_800_000L
        const val HOUR = 3_600_000L
        const val YELLOW = "2; yellow; Moderate"
        const val RED = "4; red; Extreme"
    }
}
