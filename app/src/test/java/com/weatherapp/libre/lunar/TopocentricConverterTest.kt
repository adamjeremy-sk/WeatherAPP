package com.weatherapp.libre.lunar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.Instant

class TopocentricConverterTest {

    @Test
    fun testElevationEntersTheParallaxOnly() {
        val seaLevel = Observer(latitudeDegrees = 45.0, longitudeDegrees = -75.0, elevationMeters = 0.0)
        val high = Observer(latitudeDegrees = 45.0, longitudeDegrees = -75.0, elevationMeters = 1000.0)
        val now = Instant.parse("2026-06-21T12:00:00Z")

        val low = TopocentricConverter.topocentricHorizontalState(now, seaLevel).altitudeDegrees
        val raised = TopocentricConverter.topocentricHorizontalState(now, high).altitudeDegrees

        // The parallax of the Moon is about 1 degree for one Earth radius (6378 km), so 1 km changes it by 1/6378 of that;
        // a horizon dip for 1000 m would be about 1 degree.
        assertEquals(low, raised, 1.1 / 6378.0)
    }

    @Test
    fun testAtan2StabilityNorthPole() {
        val northPoleObserver = Observer(latitudeDegrees = 90.0, longitudeDegrees = 0.0)
        val now = Instant.parse("2026-06-21T12:00:00Z")
        val jdUtc = AstroTime.instantToJdUtc(now)
        val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
        val lunar = LunarPosition.compute(jdeTT)

        val topo = TopocentricConverter.computeTopocentric(lunar, northPoleObserver, jdUtc, jdeTT)

        assertNotNull(topo)
        assertFalse("topocentricDecDeg must not be NaN", topo.topocentricDecDeg.isNaN())
        assertFalse("topocentricRaDeg must not be NaN", topo.topocentricRaDeg.isNaN())
        assertFalse("trueAltitudeDegrees must not be NaN", topo.trueAltitudeDegrees.isNaN())
        assertFalse("apparentAltitudeDegrees must not be NaN", topo.apparentAltitudeDegrees.isNaN())
    }
}
