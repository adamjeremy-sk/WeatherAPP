// Golden test: the Sun's azimuth and altitude from SolarPositionEngine at the published transits, and against SolarPosition.
// Source of the transits: https://aa.usno.navy.mil/api/rstt/oneday, retrieved 2026-12-21 (src/test/resources/golden/usno-rstt/README.md).
// At upper transit the Sun is on the meridian: due south (180 deg) or north (0 deg), at altitude 90 deg - |latitude - declination|.
// Source of the Sun's parallax, 8.794" at 1 au: Jean Meeus, Astronomical Algorithms, 2nd ed., ch. 40.
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.AstroTime
import com.weatherapp.libre.lunar.AstronomyMath
import com.weatherapp.libre.lunar.LunarPosition
import com.weatherapp.libre.lunar.SolarPosition
import com.weatherapp.libre.lunar.TopocentricConverter
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarPositionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.IEEErem
import kotlin.math.abs

class SunTransitAndAzimuthGoldenTest {

    private companion object {
        const val UPPER_TRANSIT = "Upper Transit"
        const val FILE_COUNT = 28
        /** All but the four files of Quito, where the Sun passes near the zenith and the azimuth turns too fast. */
        const val AZIMUTH_COUNT = 24
        // Measured maxima: 0.21, 0.0096 and 2.3e-8 deg. The transit is rounded to a minute; 30 s move the azimuth about 0.6 deg at Sydney in December.
        const val AZIMUTH_TOLERANCE_DEG = 1.5
        const val ALTITUDE_TOLERANCE_DEG = 0.02
        const val SAME_SUN_TOLERANCE_DEG = 0.001
        const val SUN_PARALLAX_AT_ONE_AU_DEG = 8.794 / 3600.0
    }

    /** The Sun's geocentric right ascension and declination from the `lunar/` implementation. */
    private fun sunEquatorial(jdeTT: Double): AstronomyMath.Equatorial {
        val sun = SolarPosition.compute(jdeTT)
        val obliquityDeg = AstronomyMath.nutationAndObliquity(jdeTT).trueObliquityDeg
        return AstronomyMath.eclipticToEquatorial(sun.apparentLongitudeDeg, sun.latitudeDeg, obliquityDeg)
    }

    /** Azimuth from north at transit, or null where it is not checked. */
    private fun azimuthAtTransit(latitudeDegrees: Double): Double? = when {
        latitudeDegrees > 25.0 -> 180.0
        latitudeDegrees < -25.0 -> 0.0
        else -> null
    }

    @Test
    fun azimuthAndAltitude_atPublishedTransits() {
        val misses = mutableListOf<String>()
        var altitudes = 0
        var azimuths = 0

        for (page in UsnoRiseSet.loadAll()) {
            val transit = page.sunEvents.single { it.phenomenon == UPPER_TRANSIT }.instantUtc
            val latitude = page.city.latitudeDegrees
            val sun = SolarPositionEngine.computeTopocentric(transit, Observer(latitude, page.city.longitudeDegrees))

            val declination = sunEquatorial(AstroTime.instantToJdeTT(transit)).decDeg
            val expectedAltitude = 90.0 - abs(latitude - declination)
            val altitudeDifference = sun.trueAltitudeDegrees - expectedAltitude
            val altitudeLine = "${page.city.name} $transit altitude | $expectedAltitude | ${sun.trueAltitudeDegrees} | $altitudeDifference | $ALTITUDE_TOLERANCE_DEG"
            println("GOLDEN | $altitudeLine")
            if (!(abs(altitudeDifference) <= ALTITUDE_TOLERANCE_DEG)) misses.add(altitudeLine)
            altitudes++

            val expectedAzimuth = azimuthAtTransit(latitude) ?: continue
            val azimuthDifference = (sun.azimuthDegrees - expectedAzimuth).IEEErem(360.0)
            val azimuthLine = "${page.city.name} $transit azimuth | $expectedAzimuth | ${sun.azimuthDegrees} | $azimuthDifference | $AZIMUTH_TOLERANCE_DEG"
            println("GOLDEN | $azimuthLine")
            if (!(abs(azimuthDifference) <= AZIMUTH_TOLERANCE_DEG)) misses.add(azimuthLine)
            azimuths++
        }

        assertTrue("Outside the tolerance:\n" + misses.joinToString("\n"), misses.isEmpty())
        assertEquals("Altitudes compared", FILE_COUNT, altitudes)
        assertEquals("Azimuths compared", AZIMUTH_COUNT, azimuths)
    }

    /**
     * Checks the wiring only: both sides now run the same Sun position and topocentric conversion.
     * 13:00 UTC is morning in Ottawa, when the altitude follows the Sun's longitude closely.
     */
    @Test
    fun bothSunImplementations_giveTheSameAltitude() {
        val ottawa = UsnoRiseSet.loadAll().first { it.city.name == "ottawa" }.city
        for (month in 1..12) {
            val instant = LocalDate.of(2026, month, 15).atTime(13, 0).toInstant(ZoneOffset.UTC)
            val fromLunarPackage = trueAltitudeFromSolarPosition(instant, ottawa)
            val fromEngine = SolarPositionEngine
                .computeTopocentric(instant, Observer(ottawa.latitudeDegrees, ottawa.longitudeDegrees))
                .trueAltitudeDegrees
            println("GOLDEN | ottawa $instant two Suns | $fromLunarPackage | $fromEngine | ${fromEngine - fromLunarPackage} | $SAME_SUN_TOLERANCE_DEG")
            assertEquals("True altitude at $instant", fromLunarPackage, fromEngine, SAME_SUN_TOLERANCE_DEG)
        }
    }

    private fun trueAltitudeFromSolarPosition(instant: Instant, city: UsnoRiseSet.City): Double {
        val jdUtc = AstroTime.instantToJdUtc(instant)
        val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
        val equatorial = sunEquatorial(jdeTT)
        // NaN: the conversion must not depend on the fields that only the Moon has.
        val sun = LunarPosition.LunarCoordinates(
            apparentLongitudeDeg = Double.NaN,
            latitudeDeg = Double.NaN,
            distanceKm = Double.NaN,
            horizontalParallaxDeg = SUN_PARALLAX_AT_ONE_AU_DEG / SolarPosition.compute(jdeTT).distanceAu,
            semidiameterDeg = Double.NaN,
            raDeg = equatorial.raDeg,
            decDeg = equatorial.decDeg
        )
        val observer = com.weatherapp.libre.lunar.Observer(city.latitudeDegrees, city.longitudeDegrees)
        return TopocentricConverter.computeTopocentric(sun, observer, jdUtc, jdeTT).trueAltitudeDegrees
    }
}
