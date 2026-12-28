// Says in sentences what the globe shows, for a screen reader: the light at the place, where the Sun and the Moon stand, and what comes next.
package com.weatherapp.libre

import android.content.Context
import android.view.View
import androidx.annotation.StringRes
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.weatherapp.libre.globe.EarthPoint
import com.weatherapp.libre.globe.GlobeView
import com.weatherapp.libre.globe.LightAtPlace
import com.weatherapp.libre.globe.lightAt
import com.weatherapp.libre.globe.nextLight
import com.weatherapp.libre.lunar.LunarCalculator
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarPositionEngine
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/** Without a [zone], which only a forecast tells, no time is named. */
fun globeInWords(context: Context, name: String, place: EarthPoint, zone: ZoneId?, moment: Instant): String {
    val observer = Observer(place.latitudeDegrees, place.longitudeDegrees)
    val sun = SolarPositionEngine.computeTopocentric(moment, observer)
    val moon = LunarCalculator.topocentricHorizontalState(moment, observer)

    /** [texts]: above the horizon, at it and below it. */
    fun position(altitude: Double, azimuth: Double, texts: List<Int>): String {
        val degrees = altitude.roundToInt()
        val direction = context.resources.getStringArray(R.array.compass_in_words)[(azimuth / 45).roundToInt() % 8]
        return context.getString(texts[if (degrees > 0) 0 else if (degrees == 0) 1 else 2], direction, abs(degrees))
    }

    return listOfNotNull(
        context.getString(lightAt(place, moment).nowRes(), name),
        position(sun.apparentAltitudeDegrees, sun.azimuthDegrees, listOf(R.string.globe_sun_above, R.string.globe_sun_at_horizon, R.string.globe_sun_below)),
        position(moon.altitudeDegrees, moon.azimuthDegrees, listOf(R.string.globe_moon_above, R.string.globe_moon_at_horizon, R.string.globe_moon_below)),
        zone?.let { nextLight(place, moment)?.let { next -> context.getString(next.light.nextRes(), timeOfDay(context, next.at, zone)) } }
    ).joinToString(" ")
}

@StringRes
private fun LightAtPlace.nowRes(): Int = when (this) {
    LightAtPlace.DAY -> R.string.globe_now_day
    LightAtPlace.GOLDEN_HOUR -> R.string.globe_now_golden_hour
    LightAtPlace.BLUE_HOUR -> R.string.globe_now_blue_hour
    LightAtPlace.TWILIGHT -> R.string.globe_now_twilight
    LightAtPlace.NIGHT -> R.string.globe_now_night
}

@StringRes
private fun LightAtPlace.nextRes(): Int = when (this) {
    LightAtPlace.DAY -> R.string.globe_next_day
    LightAtPlace.GOLDEN_HOUR -> R.string.globe_next_golden_hour
    LightAtPlace.BLUE_HOUR -> R.string.globe_next_blue_hour
    LightAtPlace.TWILIGHT -> R.string.globe_next_twilight
    LightAtPlace.NIGHT -> R.string.globe_next_night
}

/** The sentences are made when a screen reader asks for them, so that they cost nothing without one. */
class GlobeSpeech(private val zone: () -> ZoneId?) : AccessibilityDelegateCompat() {
    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
        super.onInitializeAccessibilityNodeInfo(host, info)
        val globe = host as GlobeView
        val place = globe.place ?: return
        info.contentDescription = globeInWords(globe.context, globe.name, place, zone(), Instant.ofEpochMilli(globe.epochMillis))
    }
}
