// Gives a sun or moon instant the minute it is shown with and handed to other apps with.
package com.weatherapp.libre

import java.time.Instant
import java.time.temporal.ChronoUnit

object AstroDisplayTime {

    const val HALF_MINUTE_SECONDS = 30L

    /** The nearest whole minute, as almanacs print it: 18:20:48 is 18:21, and 23:59:40 is 00:00 of the next day. */
    fun nearestMinute(instant: Instant): Instant =
        instant.plusSeconds(HALF_MINUTE_SECONDS).truncatedTo(ChronoUnit.MINUTES)

    /** The moment to ask what is current in the minute of [now]: whatever is shown with this minute, up to its half, has come. */
    fun momentOfTheMinute(now: Instant): Instant =
        now.truncatedTo(ChronoUnit.MINUTES).plusSeconds(HALF_MINUTE_SECONDS).minusNanos(1)
}
