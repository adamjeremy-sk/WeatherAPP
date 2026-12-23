// Tests that sunrise and sunset exist exactly on the days the Sun crosses the horizon, polar days and nights included.
package com.weatherapp.libre.solar

import com.weatherapp.libre.lunar.Observer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class PolarSunriseTest {

    private companion object {
        /** True altitude of the Sun's centre at sunrise and sunset: 34' of refraction + 16' of semidiameter (U.S. Naval Observatory). */
        const val HORIZON_DEGREES = -0.8333
        const val ALTITUDE_TOLERANCE_DEGREES = 0.001
        const val SAMPLE_SECONDS = 60L
    }

    private val alert = Observer(82.5018, -62.3481)
    private val alertZone = ZoneId.of("America/Toronto")
    private val osloZone = ZoneId.of("Europe/Oslo")

    @Test
    fun alert_hasNoSunriseOrSunset_onAnyDayOfJune() {
        for (dayOfMonth in 1..30) {
            val date = LocalDate.of(2026, 6, dayOfMonth)
            val day = SolarRiseSetSolver.solve(date, alertZone, alert)
            assertNull("$date sunrise", day.sunrise)
            assertNull("$date sunset", day.sunset)
            assertTrue("$date: the Sun is up at noon", trueAltitude(day.solarNoon!!.instantUtc, alert) > HORIZON_DEGREES)
        }
    }

    @Test
    fun alert_hasNoSunriseOrSunset_onAnyDayOfDecember() {
        for (dayOfMonth in 1..31) {
            val date = LocalDate.of(2026, 12, dayOfMonth)
            val day = SolarRiseSetSolver.solve(date, alertZone, alert)
            assertNull("$date sunrise", day.sunrise)
            assertNull("$date sunset", day.sunset)
            assertTrue("$date: the Sun is down at noon", trueAltitude(day.solarNoon!!.instantUtc, alert) < HORIZON_DEGREES)
        }
    }

    @Test
    fun tromso_losesNoSunrise_aroundThePolarNight() {
        val daysWithSunrise = checkDays(Observer(69.6492, 18.9553), LocalDate.of(2026, 11, 1), days = 92)
        // One polar night: the days without a sunrise are one unbroken block, with sunrises before and after it.
        assertTrue("Sunrise on the first day", daysWithSunrise.first())
        assertTrue("Sunrise on the last day", daysWithSunrise.last())
        assertEquals("Changes between sunrise and none", 2, daysWithSunrise.zipWithNext().count { (a, b) -> a != b })
    }

    /** Many latitudes, so that some first or last day of the year's sunrises is only minutes long. */
    @Test
    fun arcticLatitudes_loseNoSunrise_onTheEdgesOfThePolarNight() {
        for (step in 0..24) {
            val observer = Observer(67.6 + step * 0.1, 18.9553)
            checkDays(observer, LocalDate.of(2026, 11, 20), days = 20)
            checkDays(observer, LocalDate.of(2027, 1, 3), days = 20)
        }
    }

    /**
     * The mirror case: around the midnight sun the Sun can be down for only minutes. The longitude is chosen so that one
     * such night (66.1°, 2026-06-11, 7 minutes) falls between two of the solver's 10-minute samples.
     */
    @Test
    fun arcticLatitudes_loseNoSunset_onTheEdgesOfTheMidnightSun() {
        var shortNights = 0
        for (step in 0..24) {
            val observer = Observer(66.0 + step * 0.1, 18.6)
            for (firstDate in listOf(LocalDate.of(2026, 5, 20), LocalDate.of(2026, 6, 25))) {
                for (index in 0 until 25) {
                    val date = firstDate.plusDays(index.toLong())
                    val name = "${observer.latitudeDegrees} $date"
                    val end = date.plusDays(1).atStartOfDay(osloZone).toInstant()
                    val isUp = generateSequence(date.atStartOfDay(osloZone).toInstant()) { it.plusSeconds(SAMPLE_SECONDS) }
                        .takeWhile { !it.isAfter(end) }
                        .map { trueAltitude(it, observer) > HORIZON_DEGREES }
                        .toList()
                    val goesDown = isUp.zipWithNext().any { (a, b) -> a && !b }
                    val comesUp = isUp.zipWithNext().any { (a, b) -> !a && b }

                    val day = SolarRiseSetSolver.solve(date, osloZone, observer)
                    if (goesDown) assertNotNull("$name: the Sun goes down, sunset is missing", day.sunset)
                    if (comesUp) assertNotNull("$name: the Sun comes up, sunrise is missing", day.sunrise)
                    if (goesDown && comesUp && isUp.count { !it } < 10) shortNights++
                }
            }
        }
        assertTrue("No night shorter than 10 minutes among the days checked", shortNights > 0)
    }

    /**
     * Compares the solver with plain samples of the Sun's true altitude, minute by minute, over each local day.
     * Returns for each day whether it has a sunrise.
     */
    private fun checkDays(observer: Observer, firstDate: LocalDate, days: Int): List<Boolean> =
        (0 until days).map { index ->
            val date = firstDate.plusDays(index.toLong())
            val name = "${observer.latitudeDegrees} $date"
            val start = date.atStartOfDay(osloZone).toInstant()
            val end = date.plusDays(1).atStartOfDay(osloZone).toInstant()
            val sunIsUp = generateSequence(start) { it.plusSeconds(SAMPLE_SECONDS) }
                .takeWhile { it.isBefore(end) }
                .any { trueAltitude(it, observer) > HORIZON_DEGREES }

            val day = SolarRiseSetSolver.solve(date, osloZone, observer)
            if (sunIsUp) {
                assertNotNull("$name: the Sun is up for a while, sunrise is missing", day.sunrise)
                assertNotNull("$name: the Sun is up for a while, sunset is missing", day.sunset)
                val sunrise = day.sunrise!!.instantUtc
                val sunset = day.sunset!!.instantUtc
                assertTrue("$name: sunrise $sunrise before sunset $sunset", sunrise.isBefore(sunset))
                assertTrue("$name: noon between them", day.solarNoon!!.instantUtc in sunrise..sunset)
                assertEquals("$name sunrise", HORIZON_DEGREES, trueAltitude(sunrise, observer), ALTITUDE_TOLERANCE_DEGREES)
                assertEquals("$name sunset", HORIZON_DEGREES, trueAltitude(sunset, observer), ALTITUDE_TOLERANCE_DEGREES)
            }
            sunIsUp
        }

    private fun trueAltitude(instant: Instant, observer: Observer): Double =
        SolarPositionEngine.computeTopocentric(instant, observer).trueAltitudeDegrees
}
