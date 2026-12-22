package com.weatherapp.libre.solar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SolarObserverTest {

    @Test
    fun testValidConstruction() {
        val observer = Observer(45.0, -75.0)
        assertNotNull(observer)
        assertEquals(45.0, observer.latitudeDegrees, 1e-12)
        assertEquals(-75.0, observer.longitudeDegrees, 1e-12)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testInvalidLatitude() {
        Observer(91.0, -75.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testInvalidLongitude() {
        Observer(45.0, 181.0)
    }

    @Test
    fun testElevationDoesNotMoveSunset() {
        assertEquals(sunsetSeconds(elevationMeters = 0.0), sunsetSeconds(elevationMeters = 1000.0), 1.0)
    }

    @Test
    fun testBelowSeaLevelDoesNotMoveSunset() {
        assertEquals(sunsetSeconds(elevationMeters = 0.0), sunsetSeconds(elevationMeters = -50.0), 1.0)
    }

    private fun sunsetSeconds(elevationMeters: Double): Double {
        val observer = Observer(45.0, -75.0, elevationMeters = elevationMeters)
        val day = SolarRiseSetSolver.solve(LocalDate.of(2026, 6, 21), ZoneId.of("America/Toronto"), observer)
        return day.sunset!!.instantUtc.toEpochMilli() / 1000.0
    }
}
