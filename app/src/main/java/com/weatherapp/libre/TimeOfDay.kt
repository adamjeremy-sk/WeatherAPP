// Writes a time of day the way the phone is set, with 24 hours or with AM and PM; no other code says how a time looks.
package com.weatherapp.libre

import android.content.Context
import android.text.format.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/** 16:18 or 4:18 PM, the words in the phone's language. It cuts to the minute: for an expiry, the age of a forecast, now. */
fun timeFormatter(is24Hour: Boolean): DateTimeFormatter =
    DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", Locale.getDefault())

/** [timeFormatter] as the phone is set. */
fun timeFormatter(context: Context): DateTimeFormatter = timeFormatter(DateFormat.is24HourFormat(context))

/** A full hour where there is little room, as under a chart: 16:00 or 4 PM. */
fun hourFormatter(context: Context): DateTimeFormatter =
    DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h a", Locale.getDefault())

/** [instant] on the clock of [zoneId], as the nearest minute, like every sun and moon time of the lists. */
fun timeOfDay(context: Context, instant: Instant, zoneId: ZoneId): String =
    AstroDisplayTime.nearestMinute(instant).atZone(zoneId).format(timeFormatter(context))

/** The date in the order of the language and, after a "•", the time; cut to the minute like [timeFormatter]. */
fun dateAndTimeFormatter(context: Context): DateTimeFormatter = DateTimeFormatterBuilder()
    .appendPattern(context.getString(R.string.date_pattern_short))
    .appendLiteral(" • ")
    .append(timeFormatter(context))
    .toFormatter(Locale.getDefault())

/** [time] so that no line is broken within it: a range that is too long for its line wraps between its two times. */
fun unbroken(time: String): String = time.replace(' ', '\u00a0')
