// Golden test: the sun phases of a date follow its solar noon, also where the evening ends after midnight or the morning begins before it.
// Source: the independent model docs/sources/r2-reference/oracle/oracle.py; how it was called is in src/test/resources/golden/evenings/README.md.
// Tolerance: 60 s, from the prompt of gate R2.12.
package com.weatherapp.libre.golden

import com.weatherapp.libre.DarkSkyManager
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.NightVisibilityManager
import com.weatherapp.libre.SolarPhaseDetail
import com.weatherapp.libre.SolarPhaseKind
import com.weatherapp.libre.WeatherRepository
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarLightingEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class EveningPastMidnightGoldenTest {

    private companion object {
        const val TOLERANCE_SECONDS = 60.0
        const val HORIZON_DEGREES = -0.8333
        const val FULL_DAY_MINUTES = 1440L
        val EVENTS = setOf(SolarPhaseKind.SUNRISE, SolarPhaseKind.SUNSET)
        /** Not in the reference file; the nights are checked in SolarPhaseContinuityTest. */
        val NOT_IN_FILE = setOf(
            SolarPhaseKind.NIGHT_MORNING, SolarPhaseKind.NIGHT_EVENING,
            SolarPhaseKind.BLUE_HOUR_MORNING, SolarPhaseKind.BLUE_HOUR_EVENING,
            SolarPhaseKind.GOLDEN_HOUR_MORNING, SolarPhaseKind.GOLDEN_HOUR_EVENING
        )
    }

    private class Day(line: String) {
        private val cells = line.split(" ")
        val city = cells[0]
        val latitude = cells[1].toDouble()
        val longitude = cells[2].toDouble()
        val zone: ZoneId = ZoneId.of(cells[3])
        val date: LocalDate = LocalDate.parse(cells[4])
        val noonAltitude = cells[5].toDouble()
        val sunrise = time(7)
        val sunset = time(8)
        val dawn6 = time(9)
        val dusk6 = time(10)
        val dawn12 = time(11)
        val dusk12 = time(12)
        val dawn18 = time(13)
        val dusk18 = time(14)
        val name = "$city $date"
        val observer = Observer(latitude, longitude)
        val location = LocationItem(id = 1L, name = city, admin1 = "", country = "", latitude = latitude, longitude = longitude)
        val midnight: Instant = date.atStartOfDay(zone).toInstant()
        val nextMidnight: Instant = date.plusDays(1).atStartOfDay(zone).toInstant()

        private fun time(index: Int): Instant? = cells[index].takeIf { it != "-" }?.let { Instant.parse(it) }

        fun phases(now: Instant): List<SolarPhaseDetail> =
            SolarLightingEngine.calculateChronologicalSolarPhases(date, zone, observer, nowInstant = now)
    }

    private val days: List<Day> = javaClass.getResource("/golden/evenings/evenings.txt")!!.readText().lines()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .map { Day(it) }

    private fun next(day: Day): Day? = days.find { it.city == day.city && it.date == day.date.plusDays(1) }

    private fun previous(day: Day): Day? = days.find { it.city == day.city && it.date == day.date.minusDays(1) }

    private fun differs(expected: Instant?, actual: Instant?): Boolean {
        if (expected == null || actual == null) return expected != actual
        return Math.abs(Duration.between(expected, actual).toMillis() / 1000.0) > TOLERANCE_SECONDS
    }

    private fun assertNone(misses: List<String>) =
        assertTrue("${misses.size} outside the tolerance:\n" + misses.joinToString("\n"), misses.isEmpty())

    @Test
    fun phaseList_hasEveryPhaseOfTheDatesNoon() {
        val misses = mutableListOf<String>()
        var compared = 0
        for (day in days.filter { it.sunrise != null || it.sunset != null }) {
            fun span(start: Instant?, end: Instant?) = if (start != null && end != null) start to end else null
            val expected = mapOf(
                SolarPhaseKind.ASTRONOMICAL_TWILIGHT_MORNING to span(day.dawn18, day.dawn12),
                SolarPhaseKind.NAUTICAL_TWILIGHT_MORNING to span(day.dawn12, day.dawn6),
                SolarPhaseKind.CIVIL_TWILIGHT_MORNING to span(day.dawn6, day.sunrise),
                SolarPhaseKind.SUNRISE to span(day.sunrise, day.sunrise),
                // Without a sunrise or a sunset the Sun is up from the first or until the second midnight.
                SolarPhaseKind.DAYTIME to span(day.sunrise ?: day.midnight, day.sunset ?: day.nextMidnight),
                SolarPhaseKind.SUNSET to span(day.sunset, day.sunset),
                SolarPhaseKind.CIVIL_TWILIGHT_EVENING to span(day.sunset, day.dusk6),
                SolarPhaseKind.NAUTICAL_TWILIGHT_EVENING to span(day.dusk6, day.dusk12),
                SolarPhaseKind.ASTRONOMICAL_TWILIGHT_EVENING to span(day.dusk12, day.dusk18)
            )
            val rows = day.phases(day.midnight).filter { it.kind !in NOT_IN_FILE }
            for (kind in expected.keys + rows.map { it.kind }) {
                val times = expected[kind]
                val row = rows.singleOrNull { it.kind == kind }
                if (differs(times?.first, row?.startInstant) || differs(times?.second, row?.endInstant)) {
                    misses.add("${day.name} $kind | $times | ${row?.startInstant}, ${row?.endInstant}")
                }
                compared++
            }
        }
        assertNone(misses)
        assertTrue("Only $compared phases compared", compared > 500)
    }

    @Test
    fun summary_hasTheSunriseBeforeAndTheSunsetAfterNoon() {
        val misses = mutableListOf<String>()
        for (day in days) {
            val summary = WeatherRepository().calculateSolarSummary(day.latitude, day.longitude, 0.0, day.date, day.zone.id)
            if (differs(day.sunrise, summary.sunrise)) misses.add("${day.name} sunrise | ${day.sunrise} | ${summary.sunrise}")
            if (differs(day.sunset, summary.sunset)) misses.add("${day.name} sunset | ${day.sunset} | ${summary.sunset}")

            val expected = when {
                day.sunrise != null && day.sunset != null -> Duration.between(day.sunrise, day.sunset).toMinutes()
                day.sunrise != null || day.sunset != null -> null
                else -> if (day.noonAltitude > HORIZON_DEGREES) FULL_DAY_MINUTES else 0L
            }
            val actual = summary.daylightDurationMinutes
            val isRight = if (expected == null || actual == null) expected == actual else Math.abs(expected - actual) <= 1L
            if (!isRight) misses.add("${day.name} daylight minutes | $expected | $actual")
        }
        assertNone(misses)
    }

    @Test
    fun darkSky_isDarkFromTheEveningsEndToTheMorningsBegin() = runBlocking {
        val misses = mutableListOf<String>()
        var darkNights = 0
        for (day in days) {
            val nextDay = next(day) ?: continue
            if (day.sunrise == null && day.sunset == null) continue // Polar days have a note of their own.
            val windows = DarkSkyManager().calculateDarkSkyWindows(listOf(day.date), day.zone, day.location).single().windows
            val isDark = day.dusk18 != null && nextDay.dawn18 != null
            val start = if (isDark) day.dusk18 else null
            val end = if (isDark) nextDay.dawn18 else null
            if (differs(start, windows.firstOrNull()?.startUtc) || differs(end, windows.lastOrNull()?.endUtc)) {
                misses.add("${day.name} | $start, $end | ${windows.firstOrNull()?.startUtc}, ${windows.lastOrNull()?.endUtc}")
            }
            if (isDark) darkNights++
        }
        assertNone(misses)
        assertTrue("Only $darkNights dark nights compared", darkNights > 20)
    }

    @Test
    fun nightVisibility_runsFromSunsetToTheNextSunrise() = runBlocking {
        val misses = mutableListOf<String>()
        for (day in days) {
            val sunset = day.sunset ?: continue
            val sunrise = next(day)?.sunrise ?: continue
            val periods = NightVisibilityManager().calculateVisibilityPeriods(listOf(day.date), day.zone, day.location).single().periods
            if (differs(sunset, periods.firstOrNull()?.startUtc) || differs(sunrise, periods.lastOrNull()?.endUtc)) {
                misses.add("${day.name} | $sunset, $sunrise | ${periods.firstOrNull()?.startUtc}, ${periods.lastOrNull()?.endUtc}")
            }
        }
        assertNone(misses)
    }

    /**
     * At 00:01 the Sun of the day before is still up while its sunset is later than 00:01: then its daytime is current. It is
     * at -0.722 to -0.792 degrees on these dates (the model of golden-blue-hours/README.md), so the golden hour is current too.
     */
    @Test
    fun reykjavik_currentPhase_atOneMinutePastMidnightAndAtNoon() {
        for (day in days.filter { it.city == "reykjavik" && it.date.dayOfMonth in 18..24 }) {
            fun current(list: Day, now: Instant) =
                list.phases(now).filter { it.isCurrentActivePhase && it.kind !in EVENTS }.map { it.kind }

            val yesterday = previous(day)!!
            val afterMidnight = day.date.atTime(LocalTime.of(0, 1)).atZone(day.zone).toInstant()
            assertTrue("${day.name}: the Sun is up at 00:01", yesterday.sunset!!.isAfter(afterMidnight))
            assertEquals("${day.name} 00:01, list of the day before", listOf(SolarPhaseKind.DAYTIME, SolarPhaseKind.GOLDEN_HOUR_EVENING), current(yesterday, afterMidnight))
            assertEquals("${day.name} 00:01, own list", emptyList<SolarPhaseKind>(), current(day, afterMidnight))

            val noon = day.date.atTime(LocalTime.NOON).atZone(day.zone).toInstant()
            assertEquals("${day.name} 12:00, own list", listOf(SolarPhaseKind.DAYTIME), current(day, noon))
            assertEquals("${day.name} 12:00, list of the day before", emptyList<SolarPhaseKind>(), current(yesterday, noon))
        }
    }
}
