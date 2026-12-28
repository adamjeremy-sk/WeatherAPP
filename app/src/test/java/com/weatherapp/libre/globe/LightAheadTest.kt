// Tests when the next light begins against the golden and blue hours of the app's own lists, and where none does.
package com.weatherapp.libre.globe

import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarLightingEngine
import com.weatherapp.libre.solar.SolarPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class LightAheadTest {

    private fun assertNext(what: String, expected: LightAtPlace, at: Instant, change: LightChange?) {
        assertEquals(what, expected, change!!.light)
        assertTrue("$what: $at, ${change.at}", Duration.between(at, change.at).abs().seconds <= 3)
    }

    /** `SolarLightingEngine` finds the same limits in another way; it is held by `GoldenBlueHourGoldenTest`. */
    @Test
    fun theHoursBeginWhenNaturalLightSaysSo() {
        val places = listOf(
            EarthPoint(39.74, -104.99) to "America/Denver", EarthPoint(-33.87, 151.21) to "Australia/Sydney",
            EarthPoint(64.15, -21.94) to "Atlantic/Reykjavik", EarthPoint(-0.18, -78.47) to "America/Guayaquil"
        )
        for ((place, zone) in places) for (date in listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 11, 12))) {
            val day = SolarLightingEngine.calculateSolarLightingPhases(date, ZoneId.of(zone), Observer(place.latitudeDegrees, place.longitudeDegrees))
            fun start(phase: SolarPhase?) = phase!!.startInstantUtc
            fun end(phase: SolarPhase?) = phase!!.endInstantUtc
            fun next(after: Instant) = nextLight(place, after.plusSeconds(60))
            val noon = day.solarNoon!!.instantUtc
            assertNext("$zone, noon", LightAtPlace.GOLDEN_HOUR, start(day.eveningGoldenHour), next(noon))
            assertNext("$zone, golden", LightAtPlace.BLUE_HOUR, end(day.eveningGoldenHour), next(start(day.eveningGoldenHour)))
            assertNext("$zone, blue", LightAtPlace.TWILIGHT, end(day.eveningBlueHour), next(end(day.eveningGoldenHour)))
            assertNext("$zone, twilight", LightAtPlace.NIGHT, end(day.eveningAstronomicalTwilight), next(end(day.eveningBlueHour)))
            assertNext("$zone, night", LightAtPlace.TWILIGHT, start(day.morningAstronomicalTwilight), nextLight(place, start(day.morningAstronomicalTwilight).minusSeconds(1800)))
            assertNext("$zone, morning", LightAtPlace.DAY, end(day.morningGoldenHour), next(start(day.morningGoldenHour)))
        }
    }

    /** Longyearbyen: day without an end in June; in December the brightest that comes is the twilight. */
    @Test
    fun nearThePolesNoneMayCome() {
        val longyearbyen = EarthPoint(78.22, 15.63)
        assertEquals(LightAtPlace.DAY, lightAt(longyearbyen, Instant.parse("2026-06-21T22:00:00Z")))
        assertEquals(null, nextLight(longyearbyen, Instant.parse("2026-06-21T22:00:00Z")))
        assertEquals(LightAtPlace.TWILIGHT, nextLight(longyearbyen, Instant.parse("2026-12-21T00:00:00Z"))!!.light)
        assertEquals(null, nextLight(EarthPoint(-90.0, 0.0), Instant.parse("2026-12-21T00:00:00Z")))
    }
}
