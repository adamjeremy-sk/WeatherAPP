// Tests that the phase lists of successive dates join without a gap and without a phase twice, midnights and polar days included.
package com.weatherapp.libre.solar

import com.weatherapp.libre.SolarPhaseDetail
import com.weatherapp.libre.SolarPhaseKind
import com.weatherapp.libre.lunar.Observer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SolarPhaseContinuityTest {

    private companion object {
        const val DAYS_IN_2026 = 365
        /** Sunrise and sunset are instants, golden and blue hours lie on top of the other phases. */
        val OUTSIDE_THE_CHAIN = setOf(
            SolarPhaseKind.SUNRISE, SolarPhaseKind.SUNSET,
            SolarPhaseKind.GOLDEN_HOUR_MORNING, SolarPhaseKind.GOLDEN_HOUR_EVENING,
            SolarPhaseKind.BLUE_HOUR_MORNING, SolarPhaseKind.BLUE_HOUR_EVENING
        )

        class City(val name: String, val observer: Observer, zone: String) {
            val zone: ZoneId = ZoneId.of(zone)
        }

        val cities = listOf(
            City("Ottawa", Observer(45.4215, -75.6972), "America/Toronto"),
            City("London", Observer(51.5074, -0.1278), "Europe/London"),
            City("Reykjavik", Observer(64.1466, -21.9426), "Atlantic/Reykjavik"),
            City("Utqiagvik", Observer(71.2906, -156.7886), "America/Anchorage"),
            City("Tromso", Observer(69.6492, 18.9553), "Europe/Oslo"),
            City("Heihe", Observer(50.2446, 127.5284), "Asia/Shanghai"),
            City("Ushuaia", Observer(-54.8019, -68.3030), "America/Argentina/Ushuaia"),
            City("McMurdo", Observer(-77.8460, 166.6760), "Antarctica/McMurdo"),
            City("Alert", Observer(82.5018, -62.3481), "America/Toronto"),
            City("South Pole", Observer(-90.0, 0.0), "Antarctica/McMurdo"),
            // A place without a time zone is shown in the phone's: here the noon is at about 03:00
            City("Ottawa in Sydney's zone", Observer(45.4215, -75.6972), "Australia/Sydney")
        )

        val dates = (0 until DAYS_IN_2026).map { LocalDate.of(2026, 1, 1).plusDays(it.toLong()) }

        /** Every phase of the year with the date on whose list it is; computed once, because it takes seconds. */
        val year: Map<City, List<Pair<LocalDate, SolarPhaseDetail>>> by lazy {
            cities.associateWith { city ->
                dates.flatMap { date ->
                    SolarLightingEngine.calculateChronologicalSolarPhases(date, city.zone, city.observer).map { date to it }
                }
            }
        }
    }

    @Test
    fun everyInstantOfTheYearIsInExactlyOnePhase() {
        val breaks = mutableListOf<String>()
        for ((city, phases) in year) {
            val chain = phases.filter { it.second.kind !in OUTSIDE_THE_CHAIN }
            for ((date, phase) in chain) {
                if (!phase.startInstant!!.isBefore(phase.endInstant)) breaks.add("${city.name} $date ${phase.kind} ends before it starts")
            }
            for ((left, right) in chain.zipWithNext()) {
                if (left.second.endInstant != right.second.startInstant) {
                    breaks.add(
                        "${city.name} ${left.first} ${left.second.kind} ends ${left.second.endInstant}, " +
                            "${right.first} ${right.second.kind} starts ${right.second.startInstant}"
                    )
                }
            }
        }
        assertTrue("${breaks.size} breaks:\n" + breaks.take(40).joinToString("\n"), breaks.isEmpty())
    }

    @Test
    fun everyPhaseIsOnOneDateOnly() {
        for ((city, phases) in year) {
            val rows = phases.map { it.second.kind to it.second.startInstant }
            assertEquals("${city.name}: phases on two dates", emptyList<Any>(), rows.groupBy { it }.filter { it.value.size > 1 }.keys.toList())
        }
    }

    /** What the widget shows: at both sides of midnight and at noon there is a phase, and it is the one of that moment. */
    @Test
    fun currentPhase_isFoundAroundEveryMidnight() {
        for (city in cities) {
            for (date in dates.filter { it.dayOfMonth in setOf(1, 11, 21) }) {
                val midnight = date.atStartOfDay(city.zone).toInstant()
                for (minutes in listOf(-20L, -1L, 1L, 20L, 720L)) {
                    val now = midnight.plusSeconds(minutes * 60)
                    val phase = SolarLightingEngine.currentSolarPhase(city.zone, city.observer, now)
                    assertNotNull("${city.name} $now: no current phase", phase)
                    if (phase!!.startInstant != phase.endInstant) {
                        assertTrue("${city.name} $now in ${phase.kind}", now >= phase.startInstant!! && now < phase.endInstant!!)
                    }
                }
            }
        }
    }

    /**
     * Reykjavik, 2026-06-20 00:01: the Sun sets at 00:03:25 (golden/evenings/evenings.txt) and is at -0.744 degrees by the
     * independent model of golden/golden-blue-hours/README.md. So it is still up, but in the evening's golden hour, which
     * is narrower than daytime.
     */
    @Test
    fun currentPhase_isGoldenHourWhileTheSunIsUpAndLowAfterMidnight() {
        val now = Instant.parse("2026-06-20T00:01:00Z")
        val phase = SolarLightingEngine.currentSolarPhase(ZoneId.of("Atlantic/Reykjavik"), Observer(64.1466, -21.9426), now)
        assertEquals(SolarPhaseKind.GOLDEN_HOUR_EVENING, phase!!.kind)
    }

    /** Ottawa in Sydney's zone, 2026-06-20 00:01: it is 10:01 in Ottawa and the Sun is at 47.069 degrees by the same model. */
    @Test
    fun currentPhase_isDaytimeWhileTheSunIsHighAfterMidnight() {
        val now = Instant.parse("2026-06-19T14:01:00Z")
        val phase = SolarLightingEngine.currentSolarPhase(ZoneId.of("Australia/Sydney"), Observer(45.4215, -75.6972), now)
        assertEquals(SolarPhaseKind.DAYTIME, phase!!.kind)
    }

    /** Where every day and night lies inside its dates as usual, the noon's sunrise and sunset are the calendar's. */
    @Test
    fun bothPairsAgree_inOttawaQuitoAndSydney() {
        val ordinary = listOf(
            City("Ottawa", Observer(45.4215, -75.6972), "America/Toronto"),
            City("Quito", Observer(-0.1807, -78.4678), "America/Guayaquil"),
            City("Sydney", Observer(-33.8688, 151.2093), "Australia/Sydney")
        )
        for (city in ordinary) {
            for (date in dates) {
                val day = SolarRiseSetSolver.solve(date, city.zone, city.observer)
                assertNotNull("${city.name} $date sunrise", day.sunrise)
                assertNotNull("${city.name} $date sunset", day.sunset)
                assertEquals("${city.name} $date sunrise", day.sunrise, day.sunriseBeforeNoon)
                assertEquals("${city.name} $date sunset", day.sunset, day.sunsetAfterNoon)
            }
        }
    }
}
