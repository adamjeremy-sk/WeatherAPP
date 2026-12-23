package com.weatherapp.libre.solar

import com.weatherapp.libre.lunar.AstroTime
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.lunar.SolarPosition
import com.weatherapp.libre.lunar.TopocentricConverter
import java.time.Instant
import kotlin.math.IEEErem

object SolarPositionEngine {

    data class TopocentricSolarPosition(
        val instantUtc: Instant,
        val azimuthDegrees: Double,         // True North = 0.0°, Clockwise
        val trueAltitudeDegrees: Double,    // Geometric altitude
        val apparentAltitudeDegrees: Double, // Refracted altitude
        val hourAngleDegrees: Double        // 0.0° at upper transit, negative before it, -180.0° to 180.0°
    )

    /**
     * Calculates the topocentric apparent position of the Sun for a given Instant UTC and Observer.
     * Uses Meeus Ch. 25 & WGS84 topocentric conversion.
     */
    fun computeTopocentric(instant: Instant, observer: Observer): TopocentricSolarPosition {
        val jdUtc = AstroTime.instantToJdUtc(instant)
        val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
        val sun = SolarPosition.compute(jdeTT)
        val topo = TopocentricConverter.computeTopocentric(
            sun.raDeg, sun.decDeg, sun.horizontalParallaxDeg, observer, jdUtc, jdeTT
        )

        return TopocentricSolarPosition(
            instantUtc = instant,
            azimuthDegrees = topo.azimuthDegrees,
            trueAltitudeDegrees = topo.trueAltitudeDegrees,
            apparentAltitudeDegrees = topo.apparentAltitudeDegrees,
            hourAngleDegrees = topo.hourAngleDeg.IEEErem(360.0)
        )
    }
}
