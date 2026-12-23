package com.weatherapp.libre.lunar

import com.weatherapp.libre.solar.SolarRiseSetSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ObserverTest {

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

    @Test(expected = IllegalArgumentException::class)
    fun testInvalidLatitude_south() {
        Observer(-91.0, -75.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testInvalidLongitude_west() {
        Observer(45.0, -181.0)
    }

    /** Sea level, the standard atmosphere's pressure and 10 °C, as both former Observer classes had them. */
    @Test
    fun testDefaults() {
        val observer = Observer(45.0, -75.0)
        assertEquals(0.0, observer.elevationMeters, 0.0)
        assertEquals(1013.25, observer.pressureHpa, 0.0)
        assertEquals(10.0, observer.temperatureCelsius, 0.0)
    }

    @Test
    fun testBoundaryValues() {
        val obs1 = Observer(-90.0, -180.0)
        assertNotNull(obs1)

        val obs2 = Observer(90.0, 180.0)
        assertNotNull(obs2)
    }

    @Test
    fun testElevationDoesNotMoveMoonrise() {
        assertEquals(eventSeconds(MoonEventType.MOONRISE, 0.0), eventSeconds(MoonEventType.MOONRISE, 1000.0), 1.0)
    }

    @Test
    fun testElevationDoesNotMoveMoonset() {
        assertEquals(eventSeconds(MoonEventType.MOONSET, 0.0), eventSeconds(MoonEventType.MOONSET, 1000.0), 1.0)
    }

    @Test
    fun testBelowSeaLevelDoesNotMoveMoonrise() {
        assertEquals(eventSeconds(MoonEventType.MOONRISE, 0.0), eventSeconds(MoonEventType.MOONRISE, -50.0), 1.0)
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

    private fun eventSeconds(type: MoonEventType, elevationMeters: Double): Double {
        val observer = Observer(45.0, -75.0, elevationMeters = elevationMeters)
        val events = MoonRiseSetCalculator.moonEventsForLocalDate(LocalDate.of(2026, 6, 21), ZoneId.of("America/Toronto"), observer)
        return events.single { it.type == type }.instantUtc.toEpochMilli() / 1000.0
    }
}
