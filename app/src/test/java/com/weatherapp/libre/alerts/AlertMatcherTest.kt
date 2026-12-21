package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.CapAlert
import com.weatherapp.libre.alerts.models.CapArea
import com.weatherapp.libre.alerts.models.CapCircle
import com.weatherapp.libre.alerts.models.CapGeocode
import com.weatherapp.libre.alerts.models.CapInfo
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class AlertMatcherTest {

    private val ottawa = LocationItem(id = 1L, name = "Ottawa", admin1 = "Ontario", country = "Canada", latitude = 45.4215, longitude = -75.6972)
    private val vancouver = LocationItem(id = 2L, name = "Vancouver", admin1 = "BC", country = "Canada", latitude = 49.2827, longitude = -123.1207)

    @Test
    fun testCircleRadiusMatchingTrue() {
        val alert = CapAlert(
            identifier = "urn:oid:test:1",
            sender = "cap-pac@ec.gc.ca",
            sent = Instant.now(),
            status = "Actual",
            msgType = "Alert",
            infoList = listOf(
                CapInfo(
                    areaList = listOf(
                        CapArea(
                            areaDesc = "Ottawa Region",
                            circles = listOf(CapCircle(45.4215, -75.6972, 50.0))
                        )
                    )
                )
            )
        )

        val resultOttawa = AlertMatcher.matchesLocation(alert, ottawa)
        assertTrue(resultOttawa.isMatched)
        assertEquals(AlertMatcher.MatchRule.CIRCLE, resultOttawa.rule)

        val resultVancouver = AlertMatcher.matchesLocation(alert, vancouver)
        assertFalse(resultVancouver.isMatched)
        assertEquals(AlertMatcher.MatchRule.NONE, resultVancouver.rule)
    }

    @Test
    fun testPointInPolygonMatchingTrueAndFalse() {
        // Square polygon around Ottawa: lat [45.0, 46.0], lon [-76.0, -75.0]
        val polygon = listOf(
            Pair(45.0, -76.0),
            Pair(46.0, -76.0),
            Pair(46.0, -75.0),
            Pair(45.0, -75.0)
        )

        val alert = CapAlert(
            identifier = "urn:oid:test:2",
            sender = "cap-pac@ec.gc.ca",
            sent = Instant.now(),
            status = "Actual",
            msgType = "Alert",
            infoList = listOf(
                CapInfo(
                    areaList = listOf(
                        CapArea(
                            areaDesc = "Ottawa Polygon Area",
                            polygons = listOf(polygon)
                        )
                    )
                )
            )
        )

        val resultOttawa = AlertMatcher.matchesLocation(alert, ottawa)
        assertTrue(resultOttawa.isMatched)
        assertEquals(AlertMatcher.MatchRule.POLYGON, resultOttawa.rule)

        val resultVancouver = AlertMatcher.matchesLocation(alert, vancouver)
        assertFalse(resultVancouver.isMatched)
        assertEquals(AlertMatcher.MatchRule.NONE, resultVancouver.rule)
    }

    @Test
    fun testPublicCanadaScopeMatching() {
        val alert = CapAlert(
            identifier = "urn:oid:test:3",
            sender = "cap-pac@ec.gc.ca",
            sent = Instant.now(),
            status = "Actual",
            msgType = "Alert",
            scope = "Public",
            infoList = listOf(
                CapInfo(
                    areaList = emptyList() // No specific area info -> applies to all Canada
                )
            )
        )

        val resultOttawa = AlertMatcher.matchesLocation(alert, ottawa)
        assertTrue(resultOttawa.isMatched)
        assertEquals(AlertMatcher.MatchRule.PUBLIC_CANADA, resultOttawa.rule)

        val resultVancouver = AlertMatcher.matchesLocation(alert, vancouver)
        assertTrue(resultVancouver.isMatched)
        assertEquals(AlertMatcher.MatchRule.PUBLIC_CANADA, resultVancouver.rule)
    }

    @Test
    fun testGeocodeMatching() {
        val alert = CapAlert(
            identifier = "urn:oid:test:4",
            sender = "cap-pac@ec.gc.ca",
            sent = Instant.now(),
            status = "Actual",
            msgType = "Alert",
            infoList = listOf(
                CapInfo(
                    areaList = listOf(
                        CapArea(
                            areaDesc = "Ottawa, Ontario",
                            geocodes = listOf(CapGeocode("CLC", "054321"))
                        )
                    )
                )
            )
        )

        val resultOttawa = AlertMatcher.matchesLocation(alert, ottawa)
        assertTrue(resultOttawa.isMatched)
        assertEquals(AlertMatcher.MatchRule.GEOCODE, resultOttawa.rule)

        val resultVancouver = AlertMatcher.matchesLocation(alert, vancouver)
        assertFalse(resultVancouver.isMatched)
    }

    // --- Matching by name: only an area without a shape, only on a whole part ---

    private val winnipeg = LocationItem(name = "Winnipeg", admin1 = "Manitoba", country = "Canada", latitude = 49.8951, longitude = -97.1384)

    private fun named(areaDesc: String, polygons: List<List<Pair<Double, Double>>> = emptyList()) =
        message(
            active(
                "Severe",
                CapArea(areaDesc, polygons = polygons, geocodes = listOf(CapGeocode("CLC", "054321")))
            )
        )

    @Test
    fun nameInsideALongerAreaNameDoesNotMatch() {
        val york = LocationItem(name = "York", admin1 = "Ontario", country = "Canada", latitude = 43.6896, longitude = -79.4871)

        assertFalse(AlertMatcher.matchesLocation(named("North York"), york).isMatched)
    }

    @Test
    fun nameEqualToOnePartOfTheAreaNameMatches() {
        val levis = LocationItem(name = "Lévis", admin1 = "Québec", country = "Canada", latitude = 46.8033, longitude = -71.1779)

        for (location in listOf(levis, levis.copy(name = "lévis"))) {
            val result = AlertMatcher.matchesLocation(named("Lévis - Bellechasse"), location)

            assertTrue(result.isMatched)
            assertEquals(AlertMatcher.MatchRule.GEOCODE, result.rule)
        }
    }

    @Test
    fun polygonElsewhereIsNotOverriddenByTheName() {
        val farAway = listOf(Pair(45.0, -76.0), Pair(46.0, -76.0), Pair(46.0, -75.0), Pair(45.0, -75.0))

        assertFalse(AlertMatcher.matchesLocation(named("Winnipeg", listOf(farAway)), winnipeg).isMatched)
    }

    @Test
    fun polygonAroundTheLocationMatchesByPolygon() {
        val around = listOf(Pair(49.0, -98.0), Pair(50.5, -98.0), Pair(50.5, -96.0), Pair(49.0, -96.0))

        val result = AlertMatcher.matchesLocation(named("Winnipeg", listOf(around)), winnipeg)

        assertTrue(result.isMatched)
        assertEquals(AlertMatcher.MatchRule.POLYGON, result.rule)
    }

    @Test
    fun theWholeNameMustEqualAPartOfTheAreaName() {
        val toronto = LocationItem(name = "Toronto", admin1 = "Ontario", country = "Canada", latitude = 43.6532, longitude = -79.3832)

        assertFalse(AlertMatcher.matchesLocation(named("City of Toronto"), toronto).isMatched)
        assertTrue(AlertMatcher.matchesLocation(named("Toronto"), toronto).isMatched)
    }

    @Test
    fun ecccClcLayerNameIsAClcGeocode() {
        fun winnipegArea(valueName: String) =
            message(active("Severe", CapArea("Winnipeg", geocodes = listOf(CapGeocode(valueName, "054321")))))

        val result = AlertMatcher.matchesLocation(winnipegArea("layer:EC-MSC-SMC:1.0:CLC"), winnipeg)

        assertTrue(result.isMatched)
        assertEquals(AlertMatcher.MatchRule.GEOCODE, result.rule)
        assertFalse(AlertMatcher.matchesLocation(winnipegArea("layer:EC-MSC-SMC:1.1:Newly_Active_Areas"), winnipeg).isMatched)
    }

    @Test
    fun areaNameMatchesAWholePartOnly() {
        assertTrue(AlertMatcher.areaNameMatches("Toronto", "toronto"))
        assertTrue(AlertMatcher.areaNameMatches("Lévis - Bellechasse", " LÉVIS "))
        assertTrue(AlertMatcher.areaNameMatches("Lévis - Bellechasse", "bellechasse"))
        assertTrue(AlertMatcher.areaNameMatches("Brandon,  Neepawa ; Carberry", "Neepawa"))
        assertTrue(AlertMatcher.areaNameMatches("Brandon / Carberry", "Carberry"))
        assertTrue(AlertMatcher.areaNameMatches("Ottawa, Ontario", "Ottawa, Ontario"))
        assertFalse(AlertMatcher.areaNameMatches("North York", "York"))
        assertFalse(AlertMatcher.areaNameMatches("Hope Bay", "Hope"))
        assertFalse(AlertMatcher.areaNameMatches("Lévis - Bellechasse", "Ste"))
        assertFalse(AlertMatcher.areaNameMatches("Lévis - ", ""))
        assertFalse(AlertMatcher.areaNameMatches("", ""))
        assertFalse(AlertMatcher.areaNameMatches("Brandon,, Carberry", "  "))
    }

    // --- Ranking of the blocks of one message, and matchedInfo ---

    private val aroundOttawa = CapArea("Around Ottawa", circles = listOf(CapCircle(45.4215, -75.6972, 50.0)))
    private val aroundVancouver = CapArea("Around Vancouver", circles = listOf(CapCircle(49.2827, -123.1207, 50.0)))

    private fun active(severity: String, area: CapArea? = aroundOttawa) =
        CapInfo(event = "active $severity", severity = severity, areaList = listOfNotNull(area))

    private fun ended(severity: String) = CapInfo(
        event = "ended $severity",
        urgency = "Past",
        severity = severity,
        areaList = listOf(aroundOttawa),
        responseTypes = listOf("AllClear")
    )

    private fun message(vararg blocks: CapInfo) = CapAlert(
        identifier = "urn:oid:test:ranking",
        sender = "cap-pac@ec.gc.ca",
        sent = Instant.parse("2026-12-11T12:00:00Z"),
        status = "Actual",
        msgType = "Update",
        infoList = blocks.toList()
    )

    /** Asserts that [winner] is the matched block whichever of the two comes first. */
    private fun assertWinsInEitherOrder(winner: CapInfo, loser: CapInfo) {
        assertSame(winner, AlertMatcher.matchesLocation(message(winner, loser), ottawa).matchedInfo)
        assertSame(winner, AlertMatcher.matchesLocation(message(loser, winner), ottawa).matchedInfo)
    }

    @Test
    fun matchedInfoIsTheBlockThatCoversTheLocation() {
        val west = active("Extreme", aroundVancouver)
        val east = active("Minor", aroundOttawa)

        val resultOttawa = AlertMatcher.matchesLocation(message(west, east), ottawa)
        assertSame(east, resultOttawa.matchedInfo)
        assertEquals("Around Ottawa", resultOttawa.matchedAreaDesc)
        assertEquals(AlertMatcher.MatchRule.CIRCLE, resultOttawa.rule)
        assertSame(west, AlertMatcher.matchesLocation(message(west, east), vancouver).matchedInfo)
    }

    @Test
    fun blockMatchesByItsSecondArea() {
        val twoAreas = active("Severe").copy(areaList = listOf(aroundVancouver, aroundOttawa))

        val result = AlertMatcher.matchesLocation(message(twoAreas), ottawa)

        assertTrue(result.isMatched)
        assertSame(twoAreas, result.matchedInfo)
        assertEquals("Around Ottawa", result.matchedAreaDesc)
    }

    @Test
    fun matchedInfoIsNullWhenNothingMatches() {
        val result = AlertMatcher.matchesLocation(message(active("Extreme", aroundVancouver)), ottawa)

        assertFalse(result.isMatched)
        assertNull(result.matchedInfo)
    }

    @Test
    fun activeBlockBeatsAnEndedOneEvenWhenLessSevere() {
        assertWinsInEitherOrder(winner = active("Minor"), loser = ended("Extreme"))
    }

    @Test
    fun moreSevereActiveBlockWins() {
        val ranking = listOf("Extreme", "Severe", "Moderate", "Minor", "Unknown")
        for (i in ranking.indices) {
            for (j in i + 1 until ranking.size) {
                assertWinsInEitherOrder(winner = active(ranking[i]), loser = active(ranking[j]))
            }
        }
    }

    @Test
    fun earlierBlockWinsBetweenEqualOnes() {
        val first = active("Severe").copy(event = "first")
        val second = active("Severe").copy(event = "second")

        assertSame(first, AlertMatcher.matchesLocation(message(first, second), ottawa).matchedInfo)
        assertSame(second, AlertMatcher.matchesLocation(message(second, first), ottawa).matchedInfo)
    }

    @Test
    fun blockWithoutAreasIsRankedWithTheOthers() {
        val everywhereMinor = active("Minor", area = null)
        val everywhereExtreme = active("Extreme", area = null)
        val here = active("Severe")

        assertWinsInEitherOrder(winner = here, loser = everywhereMinor)
        assertWinsInEitherOrder(winner = everywhereExtreme, loser = here)
        assertEquals(
            AlertMatcher.MatchRule.PUBLIC_CANADA,
            AlertMatcher.matchesLocation(message(here, everywhereExtreme), ottawa).rule
        )
    }

    @Test
    fun blockWithoutAreasDoesNotEndTheSearchOutsideCanada() {
        val buffalo = LocationItem(name = "Buffalo", admin1 = "New York", country = "United States", latitude = 42.8864, longitude = -78.8784)
        val everywhere = active("Extreme", area = null)
        val here = active("Minor", CapArea("Around Buffalo", circles = listOf(CapCircle(42.8864, -78.8784, 50.0))))

        assertSame(here, AlertMatcher.matchesLocation(message(everywhere, here), buffalo).matchedInfo)
        assertFalse(AlertMatcher.matchesLocation(message(everywhere), buffalo).isMatched)
    }

    // --- Epsilon Boundary Regression (1e-9) ---
    //
    // These tests pin the inclusive boundary semantics of isPointInPolygon.
    // The production ray-casting test was changed from a strict `<` to a
    // `<=` with a 1e-9 epsilon so that a point sitting exactly on a polygon
    // edge (or within floating-point ULP noise of it) is counted as INSIDE,
    // matching the inclusive (<=) semantics of the circle rule. Without the
    // epsilon, floating-point rounding can make the intersection X land a
    // hair below the point's lat and flip the boundary point to OUTSIDE.

    @Test
    fun testEpsilonPointExactlyOnHorizontalEdgeIsInside() {
        // Square polygon: lat [45.0, 46.0], lon [-76.0, -75.0]
        val polygon = listOf(
            Pair(45.0, -76.0),
            Pair(46.0, -76.0),
            Pair(46.0, -75.0),
            Pair(45.0, -75.0)
        )

        // Point exactly on the top horizontal edge: lat == 46.0, lon == -75.5.
        // The 1e-9 epsilon in `lat <= ... + 1e-9` ensures this boundary point
        // is counted as inside despite potential floating point ULP noise.
        val onEdge = AlertMatcher.isPointInPolygon(46.0, -75.5, polygon)
        assertTrue(
            "A point exactly on a polygon edge must be counted as inside (1e-9 epsilon)",
            onEdge
        )
    }

    @Test
    fun testEpsilonPointExactlyOnVertexIsInside() {
        // Square polygon: lat [45.0, 46.0], lon [-76.0, -75.0]
        val polygon = listOf(
            Pair(45.0, -76.0),
            Pair(46.0, -76.0),
            Pair(46.0, -75.0),
            Pair(45.0, -75.0)
        )

        // Point exactly on vertex B (lat == 46.0, lon == -76.0).
        // Mathematically on the boundary; the 1e-9 epsilon keeps it inside.
        val onVertex = AlertMatcher.isPointInPolygon(46.0, -76.0, polygon)
        assertTrue(
            "A point exactly on a polygon vertex must be counted as inside (1e-9 epsilon)",
            onVertex
        )
    }

    @Test
    fun testEpsilonPointClearlyOutsideIsOutside() {
        // Square polygon: lat [45.0, 46.0], lon [-76.0, -75.0]
        val polygon = listOf(
            Pair(45.0, -76.0),
            Pair(46.0, -76.0),
            Pair(46.0, -75.0),
            Pair(45.0, -75.0)
        )

        // Point clearly outside (far to the east of the polygon).
        val outside = AlertMatcher.isPointInPolygon(45.5, -74.0, polygon)
        assertFalse(
            "A point clearly outside the polygon must remain outside",
            outside
        )
    }

    @Test
    fun testEpsilonPointJustInsideEdgeStaysInside() {
        // Square polygon: lat [45.0, 46.0], lon [-76.0, -75.0]
        val polygon = listOf(
            Pair(45.0, -76.0),
            Pair(46.0, -76.0),
            Pair(46.0, -75.0),
            Pair(45.0, -75.0)
        )

        // Point a hair inside the right edge (lon slightly less than -75.0).
        // Guards against the epsilon over-correcting and pushing interior
        // points out; it must remain inside.
        val justInside = AlertMatcher.isPointInPolygon(45.5, -75.0000001, polygon)
        assertTrue(
            "A point just inside the polygon edge must remain inside",
            justInside
        )
    }
}
