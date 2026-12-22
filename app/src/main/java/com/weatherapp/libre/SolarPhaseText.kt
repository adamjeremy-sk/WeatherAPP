// Gives the localized texts of a sun phase: its time range and its duration.
package com.weatherapp.libre

import android.content.Context

object SolarPhaseText {

    /** The start and end times, or the polar label when the sun does not rise or set that day. */
    fun timeRange(context: Context, item: SolarPhaseDetail): String = when (item.kind) {
        SolarPhaseKind.MIDNIGHT_SUN -> context.getString(R.string.solar_label_midnight_sun)
        SolarPhaseKind.POLAR_NIGHT -> context.getString(R.string.solar_label_polar_night)
        else -> item.timeRangeText
    }

    /** The duration, or the "event" label for sunrise and sunset, which are instants. */
    fun duration(context: Context, item: SolarPhaseDetail): String = when (item.kind) {
        SolarPhaseKind.SUNRISE, SolarPhaseKind.SUNSET -> context.getString(R.string.solar_duration_event)
        else -> item.durationText
    }
}
