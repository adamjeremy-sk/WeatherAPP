// Tests that the one root finder of the Sun and the Moon finds every crossing of a target altitude once, short ones included.
package com.weatherapp.libre.lunar

import com.weatherapp.libre.solar.SolarPositionEngine
import com.weatherapp.libre.solar.SolarRiseSetSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class AltitudeCrossingsTest {

    /**
     * The grazing Sun and Moon come from the independent model docs/sources/r2-reference/oracle/oracle.py. For the date and
     * the longitude of Tromso, the latitude at which the day's highest altitude just reaches the limit was found by
     * bisection; the place is a little south of it. The times are those of `cross(f, j0, j0 + 1, 1 / 1440)`, with
     * f = sunalt + 0.8333 for the Sun and f = moonf(…, 'std') for the Moon.
     */
    private companion object {
        const val ROOT_TOLERANCE_SECONDS = 0.5
        const val MODEL_TOLERANCE_SECONDS = 60.0
        const val HORIZON_DEGREES = -0.8333
        const val SUN_STEP_SECONDS = 600L
        const val LONGITUDE = 18.9553

        const val SUN_LATITUDE = 69.571
        val SUN_DATE: LocalDate = LocalDate.of(2026, 1, 14)
        val SUNRISE: Instant = Instant.parse("2026-01-14T10:50:34.71Z")
        val SUNSET: Instant = Instant.parse("2026-01-14T10:56:33.66Z")

        const val MOON_LATITUDE = 71.44367
        val MOON_DATE: LocalDate = LocalDate.of(2026, 2, 16)
        val MOONRISE: Instant = Instant.parse("2026-02-16T10:20:17.82Z")
        val MOONSET: Instant = Instant.parse("2026-02-16T10:21:54.63Z")
    }

    private val start: Instant = Instant.parse("2026-01-01T00:00:00Z")
    private val osloZone = ZoneId.of("Europe/Oslo")

    private fun secondsAfter(origin: Instant, instant: Instant): Double = Duration.between(origin, instant).toMillis() / 1000.0

    /** The crossings, over two days in steps of ten minutes, of an altitude given by the seconds since [start]. */
    private fun crossings(target: Double = 0.0, altitude: (Double) -> Double): List<AltitudeCrossings.Crossing> =
        AltitudeCrossings(start, start.plusSeconds(2 * 86_400L), SUN_STEP_SECONDS) { altitude(secondsAfter(start, it)) }.of(target)

    private fun assertCrossings(name: String, expected: List<Pair<Double, Boolean>>, actual: List<AltitudeCrossings.Crossing>) {
        assertEquals("$name: rising or falling, in order", expected.map { it.second }, actual.map { it.isRising })
        expected.zip(actual).forEach { (root, crossing) ->
            assertEquals(name, root.first, secondsAfter(start, crossing.instantUtc), ROOT_TOLERANCE_SECONDS)
        }
    }

    /** 10° sin(angle), one turn a day from second 1234 on: 0° at every half turn, 5° at 1/12 and 5/12 of a turn. */
    @Test
    fun sine_rootsAreFound() {
        val sine = { seconds: Double -> 10.0 * sin(2.0 * PI * (seconds - 1234.0) / 86_400.0) }
        assertCrossings(
            "0°",
            listOf(1234.0 to true, 44_434.0 to false, 87_634.0 to true, 130_834.0 to false),
            crossings(altitude = sine)
        )
        assertCrossings(
            "5°",
            listOf(8434.0 to true, 37_234.0 to false, 94_834.0 to true, 123_634.0 to false),
            crossings(target = 5.0, altitude = sine)
        )
    }

    /** From the first sample of the step (offset 0) to the last one (offset 360). */
    @Test
    fun twoRootsFourMinutesApart_insideOneStep_areBothFound() {
        for (offset in listOf(0.0, 1.0, 100.0, 180.0, 300.0, 360.0)) {
            val first = 36_000.0 + offset
            val second = first + 240.0
            val hill = { seconds: Double -> (seconds - first) * (second - seconds) * 1e-7 }
            assertCrossings("Hill at $offset s", listOf(first to true, second to false), crossings(altitude = hill))
            assertCrossings("Valley at $offset s", listOf(first to false, second to true), crossings { -hill(it) })
        }
    }

    @Test
    fun touchingWithoutCrossing_betweenSamples_givesNone() {
        for (touch in listOf(36_100.0, 36_300.0, 36_517.3)) {
            val hill = { seconds: Double -> 10.0 * (cos(2.0 * PI * (seconds - touch) / 172_800.0) - 1.0) }
            assertEquals("From below at $touch s", emptyList<AltitudeCrossings.Crossing>(), crossings(altitude = hill))
            assertEquals("From above at $touch s", emptyList<AltitudeCrossings.Crossing>(), crossings { -hill(it) })
        }
    }

    @Test
    fun touchingWithoutCrossing_onASample_givesNone() {
        val hill = { seconds: Double -> -(seconds - 36_000.0) * (seconds - 36_000.0) * 1e-7 }
        assertEquals("From below", emptyList<AltitudeCrossings.Crossing>(), crossings(altitude = hill))
        assertEquals("From above", emptyList<AltitudeCrossings.Crossing>(), crossings { -hill(it) })
    }

    @Test
    fun rootOnASample_isFoundOnce() {
        val line = { seconds: Double -> (seconds - 36_000.0) / 240.0 }
        assertCrossings("Rising", listOf(36_000.0 to true), crossings(altitude = line))
        assertCrossings("Falling", listOf(36_000.0 to false), crossings { -line(it) })
    }

    /** The Sun is up for 6 minutes, all of them between the samples of 10:50 and 11:00. */
    @Test
    fun grazingSun_betweenTwoSamples_isFound() {
        val observer = Observer(SUN_LATITUDE, LONGITUDE)
        val midnight = SUN_DATE.atStartOfDay(osloZone).toInstant()
        val found = AltitudeCrossings(midnight, midnight.plusSeconds(86_400L), SUN_STEP_SECONDS) {
            SolarPositionEngine.computeTopocentric(it, observer).trueAltitudeDegrees
        }.of(HORIZON_DEGREES)

        assertEquals("One sunrise, then one sunset", listOf(true, false), found.map { it.isRising })
        assertEquals("Sunrise", 0.0, secondsAfter(SUNRISE, found[0].instantUtc), MODEL_TOLERANCE_SECONDS)
        assertEquals("Sunset", 0.0, secondsAfter(SUNSET, found[1].instantUtc), MODEL_TOLERANCE_SECONDS)
    }

    @Test
    fun grazingSun_hasASunriseAndASunset() {
        val day = SolarRiseSetSolver.solve(SUN_DATE, osloZone, Observer(SUN_LATITUDE, LONGITUDE))
        assertEquals("Sunrise", 0.0, secondsAfter(SUNRISE, day.sunrise!!.instantUtc), MODEL_TOLERANCE_SECONDS)
        assertEquals("Sunset", 0.0, secondsAfter(SUNSET, day.sunset!!.instantUtc), MODEL_TOLERANCE_SECONDS)
    }

    /** The Moon is up for 97 seconds, all of them between the samples of 10:20 and 10:22. */
    @Test
    fun grazingMoon_hasAMoonriseAndAMoonset() {
        val events = MoonRiseSetCalculator.moonEventsForLocalDate(MOON_DATE, osloZone, Observer(MOON_LATITUDE, LONGITUDE))
        assertEquals("One moonrise, then one moonset", listOf(MoonEventType.MOONRISE, MoonEventType.MOONSET), events.map { it.type })
        assertEquals("Moonrise", 0.0, secondsAfter(MOONRISE, events[0].instantUtc), MODEL_TOLERANCE_SECONDS)
        assertEquals("Moonset", 0.0, secondsAfter(MOONSET, events[1].instantUtc), MODEL_TOLERANCE_SECONDS)
        assertTrue("The Moon is up in between", events[0].instantUtc.isBefore(events[1].instantUtc))
    }
}
