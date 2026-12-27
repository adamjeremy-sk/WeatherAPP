// Says whether it is night at a place, for the condition icons that show the Sun by day and the Moon by night.
package com.weatherapp.libre

import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.LightingDefinitions
import com.weatherapp.libre.solar.SolarPositionEngine
import java.time.Instant

/** Whether the Sun is down at [place] at [moment]: below the altitude at which the app has it rise and set. */
fun isNightAt(place: LocationItem, moment: Instant): Boolean {
    val observer = Observer(place.latitude, place.longitude, place.elevationMeters)
    val altitude = SolarPositionEngine.computeTopocentric(moment, observer).trueAltitudeDegrees
    return altitude < LightingDefinitions.DEFAULT.sunriseSunsetAltitudeDegrees
}
