// The light of the place behind the hours of a chart: when it is night, twilight, golden hour and day.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.globe.EarthLight
import com.weatherapp.libre.globe.LightAtPlace
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarPositionEngine
import com.weatherapp.theme.ChartColors
import java.time.Duration
import java.time.Instant

/** A time of one light; the next band begins where it ends. The blue hour counts as twilight. */
class LightBand(val light: LightAtPlace, val start: Instant, val end: Instant)

object LightBands {

    private val STEP: Duration = Duration.ofMinutes(15)
    private val EXACT: Duration = Duration.ofMinutes(1)

    fun between(place: ChartPlace, start: Instant, end: Instant): List<LightBand> {
        val observer = Observer(place.latitude, place.longitude, place.elevation ?: 0.0)
        val bands = mutableListOf<LightBand>()
        var bandStart = start
        var light = lightAt(observer, start)
        var moment = start
        while (moment < end) {
            val next = minOf(moment + STEP, end)
            val nextLight = lightAt(observer, next)
            if (nextLight != light) {
                val change = changeBetween(observer, moment, next, light)
                bands += LightBand(light, bandStart, change)
                bandStart = change
                light = nextLight
            }
            moment = next
        }
        return bands + LightBand(light, bandStart, end)
    }

    /** The first moment, to the minute, that no longer has [light]. */
    private fun changeBetween(observer: Observer, from: Instant, to: Instant, light: LightAtPlace): Instant {
        var before = from
        var after = to
        while (Duration.between(before, after) > EXACT) {
            val middle = before + Duration.between(before, after).dividedBy(2)
            if (lightAt(observer, middle) == light) before = middle else after = middle
        }
        return after
    }

    private fun lightAt(observer: Observer, moment: Instant): LightAtPlace {
        val light = EarthLight.at(SolarPositionEngine.computeTopocentric(moment, observer).trueAltitudeDegrees)
        return if (light == LightAtPlace.BLUE_HOUR) LightAtPlace.TWILIGHT else light
    }
}

fun ChartColors.groundOf(light: LightAtPlace): Int = when (light) {
    LightAtPlace.DAY -> day
    LightAtPlace.GOLDEN_HOUR -> golden
    LightAtPlace.BLUE_HOUR, LightAtPlace.TWILIGHT -> twilight
    LightAtPlace.NIGHT -> night
}
