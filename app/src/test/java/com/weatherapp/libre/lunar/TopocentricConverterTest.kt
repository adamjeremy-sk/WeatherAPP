package com.weatherapp.libre.lunar

import com.weatherapp.libre.solar.SolarPositionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.cos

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

    // Geometry: an observer h metres higher along the vertical sees a body at distance d lower by about
    // h * cos(altitude) / d radians. With sin(parallax) = R / d, R = 6378140 m, that is parallax * cos(altitude) * h / R.
    @Test
    fun testElevationLowersTheMoonByItsParallax() {
        val instant = Instant.parse("2026-12-24T00:00:00Z")
        val jdUtc = AstroTime.instantToJdUtc(instant)
        val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
        val lunar = LunarPosition.compute(jdeTT)
        fun trueAltitudeAt(elevationMeters: Double) = TopocentricConverter
            .computeTopocentric(lunar, Observer(45.4215, -75.6972, elevationMeters), jdUtc, jdeTT)
            .trueAltitudeDegrees

        val atSeaLevel = trueAltitudeAt(0.0)
        val expectedDrop = lunar.horizontalParallaxDeg * cos(Math.toRadians(atSeaLevel)) * 1000.0 / 6378140.0

        assertEquals(expectedDrop, atSeaLevel - trueAltitudeAt(1000.0), 0.02 * expectedDrop)
    }

    // Meeus ch. 16: refraction is proportional to the pressure.
    @Test
    fun testObserverPressureReachesTheRefractionOfTheMoon() {
        val instant = Instant.parse("2026-12-24T00:00:00Z")
        val jdUtc = AstroTime.instantToJdUtc(instant)
        val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
        val lunar = LunarPosition.compute(jdeTT)

        assertRefractionFollowsPressure { pressureHpa ->
            val observer = Observer(45.4215, -75.6972, pressureHpa = pressureHpa)
            val moon = TopocentricConverter.computeTopocentric(lunar, observer, jdUtc, jdeTT)
            moon.trueAltitudeDegrees to moon.apparentAltitudeDegrees
        }
    }

    @Test
    fun testObserverPressureReachesTheRefractionOfTheSun() {
        val instant = Instant.parse("2026-06-21T17:00:00Z")

        assertRefractionFollowsPressure { pressureHpa ->
            val observer = Observer(45.4215, -75.6972, pressureHpa = pressureHpa)
            val sun = SolarPositionEngine.computeTopocentric(instant, observer)
            sun.trueAltitudeDegrees to sun.apparentAltitudeDegrees
        }
    }

    /** [altitudesAt] gives the true and the apparent altitude of a body above the horizon, at a pressure in hPa. */
    private fun assertRefractionFollowsPressure(altitudesAt: (Double) -> Pair<Double, Double>) {
        fun refractionAt(pressureHpa: Double) = altitudesAt(pressureHpa).let { (trueAlt, apparent) -> apparent - trueAlt }
        assertTrue("The body must be above the horizon", altitudesAt(1010.0).first > 0.0)

        val full = refractionAt(1010.0)

        assertTrue("There must be refraction at 1010 hPa", full > 0.0)
        assertEquals(0.0, refractionAt(0.0), 1e-12)
        assertEquals(full / 2.0, refractionAt(505.0), 0.01 * full / 2.0)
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
