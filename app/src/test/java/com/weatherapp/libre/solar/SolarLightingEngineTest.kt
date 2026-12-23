package com.weatherapp.libre.solar

import com.weatherapp.libre.lunar.Observer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SolarLightingEngineTest {

    @Test
    fun testSolarLightingEngineCalculation() {
        val date = LocalDate.of(2026, 3, 20)
        val zoneId = ZoneId.systemDefault()
        val observer = Observer(45.4215, -75.6972)

        val lighting = SolarLightingEngine.calculateSolarLightingPhases(date, zoneId, observer)

        assertNotNull(lighting.sunrise)
        assertNotNull(lighting.sunset)
        assertTrue(lighting.sunrise!!.azimuthDegrees in 0.0..360.0)
        assertTrue(lighting.sunset!!.azimuthDegrees in 0.0..360.0)
    }

    @Test
    fun testDynamicTimelineMidLatitude() {
        val date = LocalDate.of(2026, 3, 20)
        val observer = Observer(45.0, -75.0)
        val zoneId = ZoneId.of("America/Toronto")

        val phases = SolarLightingEngine.calculateChronologicalSolarPhases(
            date = date,
            zoneId = zoneId,
            observer = observer
        )

        assertEquals("Expected exactly 15 phases for mid-latitude equinox", 15, phases.size)

        val dayStartInstant = date.atStartOfDay(zoneId).toInstant()
        val dayEndInstant = date.plusDays(1).atStartOfDay(zoneId).toInstant()

        assertEquals("First phase must start at dayStartInstant", dayStartInstant, phases.first().startInstant)
        assertEquals("Last phase must end at dayEndInstant", dayEndInstant, phases.last().endInstant)
    }

    @Test
    fun testPolarEdgeCaseNoAstroTwilight() {
        val date = LocalDate.of(2026, 6, 21)
        val observer = Observer(65.0, -18.0)
        val zoneId = ZoneId.of("Atlantic/Reykjavik")

        val phases = SolarLightingEngine.calculateChronologicalSolarPhases(
            date = date,
            zoneId = zoneId,
            observer = observer
        )

        for (phase in phases) {
            assertFalse("Phase ${phase.name} should not have '——' in timeRangeText", phase.timeRangeText.contains("——"))
            assertFalse("Phase ${phase.name} should not have '——' in durationText", phase.durationText.contains("——"))
        }

        // Here the Sun sets after midnight, on 2026-06-21 at 00:14:45 and on 2026-06-22 at 00:14:56 (independent model,
        // docs/sources/r2-reference/oracle/oracle.py): the evening of a date ends there, and the next list starts there.
        val sunsetBefore = Instant.parse("2026-06-21T00:14:45Z").epochSecond.toDouble()
        val sunsetAfter = Instant.parse("2026-06-22T00:14:56Z").epochSecond.toDouble()

        assertEquals("First phase must start at the sunset before", sunsetBefore, phases.first().startInstant!!.epochSecond.toDouble(), 60.0)
        assertEquals("Last phase must end at the sunset after", sunsetAfter, phases.last().endInstant!!.epochSecond.toDouble(), 60.0)
    }

    @Test
    fun test2359BugFix() {
        val date = LocalDate.of(2026, 3, 20)
        val observer = Observer(45.0, -75.0)
        val zoneId = ZoneId.of("America/Toronto")

        val phases = SolarLightingEngine.calculateChronologicalSolarPhases(
            date = date,
            zoneId = zoneId,
            observer = observer
        )

        val lastPhase = phases.last()
        assertFalse("Final phase timeRangeText '${lastPhase.timeRangeText}' must NOT contain '23:59'", lastPhase.timeRangeText.contains("23:59"))
    }
}
