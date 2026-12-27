// Gives the localized texts of a sun phase: its time range and its duration.
package com.weatherapp.libre

import android.content.Context
import java.time.Instant
import java.time.ZoneId

object SolarPhaseText {

    /**
     * The engine cuts the times of its range text to the minute; this writes them again from the instants, as the
     * nearest minute in [zoneId], with 24 hours or with AM and PM. A polar day or night has no range text and stays as it is.
     */
    fun withShownMinutes(item: SolarPhaseDetail, zoneId: ZoneId, is24Hour: Boolean): SolarPhaseDetail {
        val start = item.startInstant
        val end = item.endInstant
        if (item.timeRangeText.isEmpty() || start == null || end == null) return item
        val formatter = timeFormatter(is24Hour)
        fun shown(instant: Instant): String = unbroken(AstroDisplayTime.nearestMinute(instant).atZone(zoneId).format(formatter))
        val isEvent = item.kind == SolarPhaseKind.SUNRISE || item.kind == SolarPhaseKind.SUNSET
        return item.copy(timeRangeText = if (isEvent) shown(start) else "${shown(start)} – ${shown(end)}")
    }

    /** The start and end times, or the polar label when the sun does not rise or set that day. */
    fun timeRange(context: Context, item: SolarPhaseDetail): String = when (item.kind) {
        SolarPhaseKind.MIDNIGHT_SUN -> context.getString(R.string.solar_label_midnight_sun)
        SolarPhaseKind.POLAR_NIGHT -> context.getString(R.string.solar_label_polar_night)
        else -> item.timeRangeText
    }

    /** The duration, or the "event" label for sunrise and sunset, which are instants. */
    fun duration(context: Context, item: SolarPhaseDetail): String = when (item.kind) {
        SolarPhaseKind.SUNRISE, SolarPhaseKind.SUNSET -> context.getString(R.string.solar_duration_event)
        else -> engineDuration(context, item.durationText)
    }
}
