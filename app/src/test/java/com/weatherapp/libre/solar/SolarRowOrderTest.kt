// Tests the order of the rows on the list of a date.
package com.weatherapp.libre.solar

import com.weatherapp.libre.SolarPhaseDetail
import com.weatherapp.libre.SolarPhaseKind
import com.weatherapp.libre.lunar.Observer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SolarRowOrderTest {

    private class Place(val name: String, latitude: Double, longitude: Double, zone: String) {
        val observer = Observer(latitude, longitude)
        val zone: ZoneId = ZoneId.of(zone)

        fun rows(date: LocalDate): List<SolarPhaseDetail> = SolarLightingEngine.solarPhasesOfDate(date, zone, observer, Instant.EPOCH)
    }

    private companion object {
        /** Set this environment variable to print every row of the year, for a comparison of the lists before and after a change. */
        const val PRINT_VARIABLE = "SOLAR_VALUES"

        val yellowknife = Place("Yellowknife", 62.4540, -114.3718, "America/Edmonton")
        val places = listOf(
            Place("Regina", 50.4452, -104.6189, "America/Regina"),
            Place("London", 51.5074, -0.1278, "Europe/London"),
            Place("Sydney", -33.8688, 151.2093, "Australia/Sydney"),
            Place("Longyearbyen", 78.2232, 15.6267, "Arctic/Longyearbyen"),
            Place("Reykjavik", 64.1466, -21.9426, "Atlantic/Reykjavik"),
            Place("Whitehorse", 60.7212, -135.0568, "America/Whitehorse"),
            yellowknife,
            Place("Tromso", 69.6492, 18.9553, "Europe/Oslo"),
            Place("Inuvik", 68.3607, -133.7230, "America/Inuvik"),
            Place("Rovaniemi", 66.5039, 25.7294, "Europe/Helsinki"),
            Place("Fairbanks", 64.8378, -147.7164, "America/Anchorage"),
            Place("Helsinki", 60.1699, 24.9384, "Europe/Helsinki"),
            Place("Anchorage", 61.2181, -149.9003, "America/Anchorage")
        )

        val dates = (0 until 365L).map { LocalDate.of(2026, 1, 1).plusDays(it) }
    }

    /**
     * The Sun is lowest at 01:39 on June 21 and 22, at about -4.1 degrees (golden/golden-blue-hours/README.md). So civil
     * twilight lasts from sunset on, and the blue hour begins in it.
     */
    @Test
    fun yellowknife_theEveningsBlueHourStandsBelowTheCivilTwilightItBeginsIn() {
        val kinds = yellowknife.rows(LocalDate.of(2026, 6, 21)).map { it.kind }
        val evening = listOf(
            SolarPhaseKind.GOLDEN_HOUR_EVENING, SolarPhaseKind.SUNSET,
            SolarPhaseKind.CIVIL_TWILIGHT_EVENING, SolarPhaseKind.BLUE_HOUR_EVENING
        )
        assertEquals(evening, kinds.drop(kinds.indexOf(SolarPhaseKind.DAYTIME) + 1))
    }

    /** [SolarPhaseKind] names the phases in the order in which they follow one another on an ordinary day. */
    @Test
    fun everyDate_theEveningsRowsStandInTheOrderOfTheDusk() {
        val misses = mutableListOf<String>()
        val isPrinting = System.getenv(PRINT_VARIABLE) != null
        var blueHoursInCivilTwilight = 0
        for (place in places) {
            for (date in dates) {
                val rows = place.rows(date)
                if (isPrinting) {
                    rows.forEach { println("ROWS | ${place.name} $date | ${it.kind} ${it.name} | ${it.startInstant} ${it.endInstant} | ${it.timeRangeText} | ${it.durationText}") }
                }
                assertEquals("${place.name} $date: numbers", rows.indices.map { it + 1 }, rows.map { it.stepIndex })
                val evening = rows.map { it.kind }.dropWhile { it != SolarPhaseKind.DAYTIME }
                if (evening != evening.sorted()) misses.add("${place.name} $date | $evening")
                if (evening.lastOrNull() == SolarPhaseKind.BLUE_HOUR_EVENING) blueHoursInCivilTwilight++
            }
        }
        assertTrue("${misses.size} misses:\n" + misses.take(40).joinToString("\n"), misses.isEmpty())
        assertTrue("Only $blueHoursInCivilTwilight evenings that end with the blue hour", blueHoursInCivilTwilight > 20)
    }
}
