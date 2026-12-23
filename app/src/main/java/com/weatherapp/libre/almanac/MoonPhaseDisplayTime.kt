// Gives the limits of the day that the shown minute of a Moon phase belongs to.
package com.weatherapp.libre.almanac

import com.weatherapp.libre.AstroDisplayTime
import java.time.Instant

object MoonPhaseDisplayTime {

    /** The first instant whose shown minute is not before [midnight]: phases from here on are shown on the new day. */
    fun firstShownFrom(midnight: Instant): Instant = midnight.minusSeconds(AstroDisplayTime.HALF_MINUTE_SECONDS)
}
