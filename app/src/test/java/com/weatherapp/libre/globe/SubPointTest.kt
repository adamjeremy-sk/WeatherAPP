// The points under the Sun and the Moon against the app's own altitudes, against the Naval Observatory's sunrises, and at the seasons.
package com.weatherapp.libre.globe

import com.weatherapp.libre.golden.UsnoRiseSet
import com.weatherapp.libre.lunar.AstroTime
import com.weatherapp.libre.lunar.LunarPosition
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.lunar.TopocentricConverter
import com.weatherapp.libre.solar.SolarPositionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.random.Random

class SubPointTest {

    /** 40 places and moments: the poles, the 180th meridian and 36 by chance, between 2026 and 2030. */
    private val cases: List<Pair<EarthPoint, Instant>> = Random(78).let { random ->
        val fixed = listOf(EarthPoint(90.0, 0.0), EarthPoint(-90.0, 0.0), EarthPoint(-18.14, 180.0), EarthPoint(51.9, -180.0))
        val places = fixed + List(36) { EarthPoint(random.nextDouble(-85.0, 85.0), random.nextDouble(-180.0, 180.0)) }
        places.map { it to Instant.parse("2026-01-01T00:00:00Z").plusSeconds(random.nextLong(4 * 365 * 86_400L)) }
    }

    private fun observer(place: EarthPoint) = Observer(place.latitudeDegrees, place.longitudeDegrees)

    /** The tolerance is that of the gate R7.8; the Sun's parallax, 0.0024°, is a part of it. */
    @Test
    fun theSunStandsAt90DegreesLessTheDistance() {
        for ((place, moment) in cases) {
            val altitude = SolarPositionEngine.computeTopocentric(moment, observer(place)).trueAltitudeDegrees
            assertEquals("$place $moment", altitude, 90 - distanceDegrees(place, pointUnderSun(moment)), 0.01)
        }
    }

    /** From the ground the Moon is lower than from the middle of the Earth, by its parallax: at most 1.03° (Meeus ch. 40 and 47). */
    @Test
    fun theMoonStandsThereWithinItsParallax() {
        for ((place, moment) in cases) {
            val jdUtc = AstroTime.instantToJdUtc(moment)
            val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
            val seen = TopocentricConverter.computeTopocentric(LunarPosition.compute(jdeTT), observer(place), jdUtc, jdeTT).trueAltitudeDegrees
            val lower = 90 - distanceDegrees(place, pointUnderMoon(moment)) - seen
            // Near the zenith the parallax is nil, and as the Earth is not a ball, it can be a little less than nil there.
            assertTrue("$place $moment: $lower", lower in -0.2..1.03)
        }
    }

    /**
     * Sunrise and sunset are at a zenith distance of 90°50' (USNO, "Rise, Set, and Twilight Definitions"). The published times are
     * rounded to the minute; in one minute the Sun goes 0.25°.
     */
    @Test
    fun atThePublishedSunrisesAndSunsetsTheSunIsAtTheHorizon() {
        var events = 0
        for (page in UsnoRiseSet.loadAll()) {
            val place = EarthPoint(page.city.latitudeDegrees, page.city.longitudeDegrees)
            for (event in page.sunEvents.filter { it.phenomenon == UsnoRiseSet.RISE || it.phenomenon == UsnoRiseSet.SET }) {
                assertEquals("${page.city.name} $event", 90.833, distanceDegrees(place, pointUnderSun(event.instantUtc)), 0.25)
                events++
            }
        }
        assertTrue("Only $events events", events >= 50)
    }

    /**
     * The seasons of 2026 in UT from the U.S. Naval Observatory's "Earth's Seasons" (aa.usno.navy.mil/api/seasons?year=2026,
     * read 2026-12-27). The declination is then the obliquity of the ecliptic, 23.44° (Meeus ch. 22), or 0; at an equinox it changes
     * by 0.016° an hour.
     */
    @Test
    fun atTheSeasonsTheSunIsOverTheTropicsAndTheEquator() {
        assertEquals(0.0, pointUnderSun(Instant.parse("2026-03-20T14:46:00Z")).latitudeDegrees, 0.01)
        assertEquals(23.44, pointUnderSun(Instant.parse("2026-06-21T08:24:00Z")).latitudeDegrees, 0.01)
        assertEquals(0.0, pointUnderSun(Instant.parse("2026-09-23T00:05:00Z")).latitudeDegrees, 0.01)
        assertEquals(-23.44, pointUnderSun(Instant.parse("2026-12-21T20:50:00Z")).latitudeDegrees, 0.01)
    }

    @Test
    fun distancesOfKnownPairs() {
        assertEquals(90.0, distanceDegrees(EarthPoint(90.0, 0.0), EarthPoint(0.0, 77.0)), 1e-9)
        assertEquals(180.0, distanceDegrees(EarthPoint(30.0, 20.0), EarthPoint(-30.0, -160.0)), 1e-6)
        assertEquals(1.0, distanceDegrees(EarthPoint(0.0, 179.5), EarthPoint(0.0, -179.5)), 1e-9)
        assertEquals(0.0, distanceDegrees(EarthPoint(50.45, -104.62), EarthPoint(50.45, -104.62)), 1e-9)
    }

    /** Between the points that were worked out the ways are still right: within 0.005°, a fiftieth of a minute of time. */
    @Test
    fun theWaysFollowTheSunAndTheMoon() {
        val now = Instant.parse("2026-12-27T19:03:21Z").toEpochMilli()
        val tracks = SkyTracks.around(now)
        val direction = FloatArray(3)
        val expected = FloatArray(3)
        val random = Random(5)
        repeat(200) {
            val moment = now + random.nextLong(-42 * 3_600_000L, 42 * 3_600_000L)
            for ((track, point) in listOf(tracks.sun to ::pointUnderSun, tracks.moon to ::pointUnderMoon)) {
                track.directionAt(moment, direction)
                point(Instant.ofEpochMilli(moment)).let { writeDirection(it.latitudeDegrees, it.longitudeDegrees, expected, 0) }
                for (k in 0..2) assertEquals(expected[k], direction[k], Math.toRadians(0.005).toFloat())
            }
        }
    }

    @Test
    fun theWaysServeForADayBackAndForth() {
        val now = Instant.parse("2026-12-27T19:03:21Z").toEpochMilli()
        val tracks = SkyTracks.around(now)
        assertTrue(tracks.coversDayAround(now) && tracks.coversDayAround(now + 5 * 3_600_000L))
        assertTrue(!tracks.coversDayAround(now + 7 * 3_600_000L))
        assertTrue(tracks.covers(now + 24 * 3_600_000L) && tracks.covers(now - 24 * 3_600_000L) && !tracks.covers(now + 31 * 3_600_000L))
    }
}
