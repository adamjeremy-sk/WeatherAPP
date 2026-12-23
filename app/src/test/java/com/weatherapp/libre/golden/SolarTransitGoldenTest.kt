// Golden test: solar noon is the Sun's upper transit, against the times published by the U.S. Naval Observatory.
// Source: https://aa.usno.navy.mil/api/rstt/oneday, retrieved 2026-12-21 (src/test/resources/golden/usno-rstt/README.md).
// Tolerance: 90 s = 30 s of rounding in the published times + the app's claim of 1 minute.
package com.weatherapp.libre.golden

import com.weatherapp.libre.SolarPhaseKind
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarLightingEngine
import com.weatherapp.libre.solar.SolarPositionEngine
import com.weatherapp.libre.solar.SolarRiseSetSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

class SolarTransitGoldenTest {

    private companion object {
        const val UPPER_TRANSIT = "Upper Transit"
        const val FILE_COUNT = 28
        const val TOLERANCE_SECONDS = 90.0
        const val HOUR_ANGLE_TOLERANCE_DEGREES = 0.001
    }

    @Test
    fun solarNoon_matchesNavalObservatory_in28Files() {
        val misses = mutableListOf<String>()
        val differences = mutableListOf<Double>()

        for (page in UsnoRiseSet.loadAll()) {
            val observer = Observer(page.city.latitudeDegrees, page.city.longitudeDegrees)
            val published = page.sunEvents.single { it.phenomenon == UPPER_TRANSIT }.instantUtc
            // The file covers a UT day, the solver a local day: solve the local day of the published time.
            val localDate = published.atZone(page.city.zone).toLocalDate()
            val actual = SolarRiseSetSolver.solve(localDate, page.city.zone, observer).solarNoon?.instantUtc
            val difference = actual?.let { Duration.between(published, it).toMillis() / 1000.0 }
            val line = "${page.city.name} $localDate $UPPER_TRANSIT | $published | $actual | $difference s | $TOLERANCE_SECONDS s"
            println("GOLDEN | $line")
            if (difference == null || abs(difference) > TOLERANCE_SECONDS) misses.add(line)
            if (difference != null) differences.add(abs(difference))
        }

        println("GOLDEN | largest transit difference (s) | ${differences.maxOrNull()}")
        assertTrue("Outside the tolerance:\n" + misses.joinToString("\n"), misses.isEmpty())
        assertEquals("Transits compared", FILE_COUNT, differences.size)
    }

    /** Near the pole in March the Sun is still climbing at its transit, so its highest altitude comes minutes later. */
    @Test
    fun solarNoon_isTheTransit_atAlertInMarch() {
        val alert = Observer(82.5018, -62.3481)
        val noon = SolarRiseSetSolver.solve(LocalDate.of(2026, 3, 20), ZoneId.of("America/Toronto"), alert).solarNoon!!
        val hourAngle = SolarPositionEngine.computeTopocentric(noon.instantUtc, alert).hourAngleDegrees
        println("GOLDEN | alert ${noon.instantUtc} hour angle (deg) | 0.0 | $hourAngle | $HOUR_ANGLE_TOLERANCE_DEGREES")
        assertEquals("Hour angle at ${noon.instantUtc}", 0.0, hourAngle, HOUR_ANGLE_TOLERANCE_DEGREES)
    }

    /**
     * McMurdo's zone is about 12 hours off longitude 0, and this date has 23 hours (summer time begins), so no transit
     * falls between its midnights. Noon is then the one nearest to its middle, and the day is still one of midnight sun.
     */
    @Test
    fun solarNoon_isTheNearestTransit_onADateWithoutOne() {
        val southPole = Observer(-90.0, 0.0)
        val zone = ZoneId.of("Antarctica/McMurdo")
        val date = LocalDate.of(2026, 9, 27)

        val noon = SolarRiseSetSolver.solve(date, zone, southPole).solarNoon!!.instantUtc
        val start = date.atStartOfDay(zone).toInstant()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant()
        println("GOLDEN | south pole $date | $start | $end | noon $noon")
        assertTrue("$noon is outside the date", noon.isBefore(start) || !noon.isBefore(end))
        // Transits are 24 h apart, up to 30 s more or less, so the nearest one is at most half of that away.
        val middle = start.plusSeconds(Duration.between(start, end).seconds / 2)
        assertTrue("$noon is not the transit nearest to $middle", Duration.between(noon, middle).abs() <= Duration.ofSeconds(12 * 3600L + 15))
        assertEquals("Hour angle", 0.0, SolarPositionEngine.computeTopocentric(noon, southPole).hourAngleDegrees, HOUR_ANGLE_TOLERANCE_DEGREES)

        val phases = SolarLightingEngine.calculateChronologicalSolarPhases(date, zone, southPole, nowInstant = start)
        assertEquals(listOf(SolarPhaseKind.MIDNIGHT_SUN), phases.map { it.kind })
    }
}
