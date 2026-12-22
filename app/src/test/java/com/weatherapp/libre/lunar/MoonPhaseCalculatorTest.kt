package com.weatherapp.libre.lunar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MoonPhaseCalculatorTest {

    @Test
    fun testQuarterPhaseWCorrection() {
        // Expected times: U.S. Naval Observatory, https://aa.usno.navy.mil/api/moon/phases/year?year=2000, read 2026-12-21,
        // in UT and rounded to the minute.
        // k = 0.25 corresponds to First Quarter of Jan 2000
        val firstQuarter = AstroTime.jdeTTToInstant(MoonPhaseCalculator.computeMeeusPhaseJde(0.25))
        assertEquals(Instant.parse("2000-01-14T13:34:00Z").epochSecond.toDouble(), firstQuarter.toEpochMilli() / 1000.0, 60.0)

        // k = 0.75 corresponds to Last Quarter of Jan 2000
        val lastQuarter = AstroTime.jdeTTToInstant(MoonPhaseCalculator.computeMeeusPhaseJde(0.75))
        assertEquals(Instant.parse("2000-01-28T07:57:00Z").epochSecond.toDouble(), lastQuarter.toEpochMilli() / 1000.0, 60.0)
    }

    @Test
    fun testPrecedingNewMoonRobustness() {
        val startUtc = Instant.parse("2026-06-01T00:00:00Z")
        val endUtc = Instant.parse("2026-07-01T00:00:00Z")
        val phaseEvents = MoonPhaseCalculator.phaseEventsBetween(startUtc, endUtc)

        val newMoonEvent = phaseEvents.find { it.type == MoonPhaseName.NEW_MOON }
        assertTrue("New Moon event must be present in June 2026", newMoonEvent != null)

        val newMoonInstant = newMoonEvent!!.instantUtc

        // 1 second after New Moon -> age should be ~0 days
        val infoAfter = MoonPhaseCalculator.phaseAt(newMoonInstant.plusSeconds(1))
        assertTrue("Age 1 sec after New Moon (${infoAfter.ageDays}) should be ~0.0 days", infoAfter.ageDays < 0.05)

        // 1 second before New Moon -> age should be ~29.53 days (falls back to previous synodic month)
        val infoBefore = MoonPhaseCalculator.phaseAt(newMoonInstant.minusSeconds(1))
        assertTrue("Age 1 sec before New Moon (${infoBefore.ageDays}) should be near ~29.5 days", (infoBefore.ageDays >= 29.0) && (infoBefore.ageDays <= 30.0))
    }

    @Test
    fun testIntervalIncludesItsStartAndNotItsEnd() {
        val yearStart = Instant.parse("2026-01-01T00:00:00Z")
        val event = MoonPhaseCalculator.phaseEventsBetween(yearStart, yearStart.plusSeconds(10 * 86400L)).first()

        assertEquals(listOf(event), MoonPhaseCalculator.phaseEventsBetween(event.instantUtc, event.instantUtc.plusSeconds(86400L)))
        assertTrue(MoonPhaseCalculator.phaseEventsBetween(event.instantUtc.minusSeconds(86400L), event.instantUtc).isEmpty())
        assertEquals(listOf(event), MoonPhaseCalculator.phaseEventsBetween(event.instantUtc.minusSeconds(86400L), event.instantUtc.plusNanos(1)))
    }
}
