package com.weatherapp.libre.almanac

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.lunar.EclipseType
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MoonAlmanacManagerTest {

    private val testLocation = LocationItem(
        id = 1L,
        name = "Ottawa",
        admin1 = "Ontario",
        country = "Canada",
        latitude = 45.4215,
        longitude = -75.6972,
        elevationMeters = 70.0
    )

    @Test
    fun testGetMoonAlmanac_RangeWithBloodMoon() {
        val startDate = LocalDate.of(2025, 3, 10)
        val daysForward = 7
        val almanac = MoonAlmanacManager.getMoonAlmanac(startDate, daysForward, testLocation, ZoneId.of("UTC"))

        assertEquals(7, almanac.size)

        val bloodMoonDay = almanac.find { it.date == LocalDate.of(2025, 3, 14) }
        assertNotNull("March 14, 2025 should be in almanac", bloodMoonDay)
        assertNotNull("March 14, 2025 should have eclipse info", bloodMoonDay!!.eclipseInfo)
        assertEquals(EclipseType.TOTAL, bloodMoonDay.eclipseInfo?.type)
        assertTrue(bloodMoonDay.isBloodMoon)
    }

    /**
     * docs/sources/r2-reference/usno_moon_phases_2026.json: the full moons of 1 May 17:23 UTC and 31 May 08:45 UTC are
     * the only two of 2026 in one month of Ottawa.
     */
    @Test
    fun testGetMoonAlmanac_BlueMoonIsTheSecondFullMoonOfTheMonth() {
        val year = MoonAlmanacManager.getMoonAlmanac(LocalDate.of(2026, 1, 1), 365, testLocation, ZoneId.of("America/Toronto"))

        assertNotNull("1 May has a full moon", year.single { it.date == LocalDate.of(2026, 5, 1) }.exactPhasePeakTime)
        assertEquals(listOf(LocalDate.of(2026, 5, 31)), year.filter { it.isBlueMoon }.map { it.date })
    }

    @Test
    fun testGetMoonAlmanac_NormalDays() {
        val startDate = LocalDate.of(2025, 2, 1)
        val daysForward = 5
        val almanac = MoonAlmanacManager.getMoonAlmanac(startDate, daysForward, testLocation, ZoneId.of("UTC"))

        assertEquals(5, almanac.size)
        almanac.forEach { day ->
            assertTrue(day.distanceKm > 350000.0 && day.distanceKm < 410000.0)
        }
    }
}
