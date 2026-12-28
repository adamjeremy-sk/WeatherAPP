// The light at a place at a moment, and when the next one begins.
package com.weatherapp.libre.globe

import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarPositionEngine
import java.time.Duration
import java.time.Instant

/** [light] begins at [at]. */
class LightChange(val light: LightAtPlace, val at: Instant)

fun lightAt(place: EarthPoint, moment: Instant): LightAtPlace = EarthLight.at(
    SolarPositionEngine.computeTopocentric(moment, Observer(place.latitudeDegrees, place.longitudeDegrees)).trueAltitudeDegrees
)

/** Steps in which no light is missed: the shortest, the blue hour at the equator, lasts 16 minutes. */
private val STEP = Duration.ofMinutes(5)

/** The next change after [moment], right to the second; null when the light stays the same for 24 hours, as near the poles. */
fun nextLight(place: EarthPoint, moment: Instant): LightChange? {
    val now = lightAt(place, moment)
    var before = moment
    while (before < moment + Duration.ofDays(1)) {
        val after = before + STEP
        if (lightAt(place, after) != now) {
            var (same, other) = before to after
            while (Duration.between(same, other).seconds > 1) {
                val middle = same + Duration.between(same, other).dividedBy(2)
                if (lightAt(place, middle) == now) same = middle else other = middle
            }
            return LightChange(lightAt(place, other), other)
        }
        before = after
    }
    return null
}
