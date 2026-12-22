// Gives a Moon phase the minute it is shown with, and the limits of the day that minute belongs to.
package com.weatherapp.libre.almanac

import java.time.Instant
import java.time.temporal.ChronoUnit

object MoonPhaseDisplayTime {

    private const val HALF_MINUTE_SECONDS = 30L

    /** The nearest whole minute, as almanacs print it: 18:20:48 is 18:21, and 23:59:40 is 00:00 of the next day. */
    fun nearestMinute(instant: Instant): Instant =
        instant.plusSeconds(HALF_MINUTE_SECONDS).truncatedTo(ChronoUnit.MINUTES)

    /** The first instant whose [nearestMinute] is not before [midnight]: phases from here on are shown on the new day. */
    fun firstShownFrom(midnight: Instant): Instant = midnight.minusSeconds(HALF_MINUTE_SECONDS)
}
