// Writes a duration in hours and minutes in the app's language.
package com.weatherapp.libre

import android.content.Context
import java.util.Locale

/** "8h 05m", the length of a day: always with hours, and with two digits for the minutes. */
fun daylightDuration(context: Context, minutes: Long): String =
    context.getString(R.string.duration_hours_minutes, "${minutes / 60}", String.format(Locale.getDefault(), "%02d", minutes % 60))

/** "6h 5m", or "27m" when it is under an hour. */
fun shortDuration(context: Context, minutes: Int): String = shortDuration(context, "${minutes / 60}", "${minutes % 60}")

private fun shortDuration(context: Context, hours: String, minutes: String): String =
    if (hours == "0") context.getString(R.string.duration_minutes, minutes) else context.getString(R.string.duration_hours_minutes, hours, minutes)

/** The durations of `SolarLightingEngine`: "4h 51m", "58m", and "24h 00m" where the sun does not rise or set. */
private val ENGINE_DURATION = Regex("""(?:(\d+)h )?(\d+)m""")

/** The duration that the engine wrote as [engineText], in the app's language; dashes when it wrote none. */
fun engineDuration(context: Context, engineText: String): String {
    val (hours, minutes) = ENGINE_DURATION.matchEntire(engineText)?.destructured ?: return "——"
    return shortDuration(context, hours.ifEmpty { "0" }, minutes)
}
