// The nights behind the hours of a chart, from sunset to sunrise, and the light of one hour in words.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.R
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.globe.EarthLight
import com.weatherapp.libre.globe.LightAtPlace
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.LightingDefinitions
import com.weatherapp.libre.solar.SolarPositionEngine
import java.time.Duration
import java.time.Instant

/** From [start], a sunset, to [end], a sunrise, or as far as the chart goes. */
class Night(val start: Instant, val end: Instant) {
    operator fun contains(moment: Instant) = moment >= start && moment < end
}

object Nights {

    private val STEP: Duration = Duration.ofMinutes(15)
    private val EXACT: Duration = Duration.ofMinutes(1)

    /** In the polar summer there are none, in the polar winter it is one. */
    fun between(place: ChartPlace, start: Instant, end: Instant): List<Night> {
        val nights = mutableListOf<Night>()
        var isNight = isNightAt(place, start)
        var nightStart = start
        var moment = start
        while (moment < end) {
            val next = minOf(moment + STEP, end)
            if (isNightAt(place, next) != isNight) {
                val change = changeBetween(place, moment, next, isNight)
                if (isNight) nights += Night(nightStart, change) else nightStart = change
                isNight = !isNight
            }
            moment = next
        }
        return if (isNight) nights + Night(nightStart, end) else nights
    }

    /** The first moment, to the minute, at which it is no longer as at [from]. */
    private fun changeBetween(place: ChartPlace, from: Instant, to: Instant, isNight: Boolean): Instant {
        var before = from
        var after = to
        while (Duration.between(before, after) > EXACT) {
            val middle = before + Duration.between(before, after).dividedBy(2)
            if (isNightAt(place, middle) == isNight) before = middle else after = middle
        }
        return after
    }

    private fun altitude(place: ChartPlace, moment: Instant) =
        SolarPositionEngine.computeTopocentric(moment, Observer(place.latitude, place.longitude, place.elevation ?: 0.0)).trueAltitudeDegrees

    private fun isNightAt(place: ChartPlace, moment: Instant) = altitude(place, moment) < LightingDefinitions.DEFAULT.sunriseSunsetAltitudeDegrees

    /** The name that the page of the natural light has for it. */
    fun nameOfTheLight(place: ChartPlace, moment: Instant): Int {
        val altitude = altitude(place, moment)
        return when (EarthLight.at(altitude)) {
            LightAtPlace.DAY -> R.string.phase_daytime
            LightAtPlace.GOLDEN_HOUR -> R.string.phase_golden_hour
            LightAtPlace.BLUE_HOUR -> R.string.phase_blue_hour
            LightAtPlace.TWILIGHT ->
                if (altitude >= LightingDefinitions.DEFAULT.nauticalTwilightDegrees) R.string.phase_nautical_twilight else R.string.phase_astronomical_twilight
            LightAtPlace.NIGHT -> R.string.phase_night
        }
    }
}
