// Writes a time of day the way the phone is set, with 24 hours or with AM and PM.
package com.weatherapp.libre

import android.content.Context
import android.text.format.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** [instant] on the clock of [zoneId], as the nearest minute, like every sun and moon time of the lists. */
fun timeOfDay(context: Context, instant: Instant, zoneId: ZoneId): String {
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    return AstroDisplayTime.nearestMinute(instant).atZone(zoneId).format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}
