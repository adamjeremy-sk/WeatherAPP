// Says whether the Moon stands before the Sun, as a place on the Earth sees it.
package com.weatherapp.libre.globe

import com.weatherapp.libre.lunar.AstroTime
import com.weatherapp.libre.lunar.LunarPosition
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.lunar.SolarPosition
import com.weatherapp.libre.lunar.TopocentricConverter
import com.weatherapp.libre.solar.LightingDefinitions
import java.time.Instant

/** The Sun's radius at 1 au, 959.63 arcseconds (Meeus, Astronomical Algorithms, 2nd ed., ch. 55). */
private const val SUN_RADIUS_AT_ONE_AU_DEGREES = 959.63 / 3600

/** Whether at [epochMillis] the Sun is up at [place] and the discs of the Sun and the Moon overlap there, by the smallest part. */
internal fun isMoonOnSun(place: EarthPoint, epochMillis: Long): Boolean {
    val jdUtc = AstroTime.instantToJdUtc(Instant.ofEpochMilli(epochMillis))
    val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
    val observer = Observer(place.latitudeDegrees, place.longitudeDegrees)
    val sun = SolarPosition.compute(jdeTT)
    val moon = LunarPosition.compute(jdeTT)
    val seenSun = TopocentricConverter.computeTopocentric(sun.raDeg, sun.decDeg, sun.horizontalParallaxDeg, observer, jdUtc, jdeTT)
    if (seenSun.trueAltitudeDegrees < LightingDefinitions.DEFAULT.sunriseSunsetAltitudeDegrees) return false
    val seenMoon = TopocentricConverter.computeTopocentric(moon, observer, jdUtc, jdeTT)
    val apart = distanceDegrees(
        EarthPoint(seenSun.topocentricDecDeg, seenSun.topocentricRaDeg), EarthPoint(seenMoon.topocentricDecDeg, seenMoon.topocentricRaDeg)
    )
    return apart < SUN_RADIUS_AT_ONE_AU_DEGREES / sun.distanceAu + moon.semidiameterDeg
}
