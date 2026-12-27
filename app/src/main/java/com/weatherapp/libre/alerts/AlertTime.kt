// Reads the timestamps of alert messages and gives the form in which they are shown.
package com.weatherapp.libre.alerts

import android.content.Context
import com.weatherapp.libre.dateAndTimeFormatter
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.util.Locale

object AlertTime {

    /**
     * For a time shown to the user, in the phone's language. With [withZone] the zone's short name says whose clock
     * it is, as for an expiry.
     */
    fun formatter(context: Context, withZone: Boolean): DateTimeFormatter {
        val formatter = DateTimeFormatterBuilder().append(dateAndTimeFormatter(context))
        if (withZone) formatter.appendPattern(" z")
        return formatter.toFormatter(Locale.getDefault())
    }

    /** The moment [text] names, or null when it is missing or does not parse. */
    fun parseOrNull(text: String?): Instant? {
        val trimmed = text?.trim()
        if (trimmed.isNullOrEmpty()) return null
        return attempt { OffsetDateTime.parse(trimmed).toInstant() }
            ?: attempt { Instant.parse(trimmed) }
            ?: attempt { ZonedDateTime.parse(trimmed).toInstant() }
    }

    private inline fun attempt(parse: () -> Instant): Instant? = try {
        parse()
    } catch (_: DateTimeParseException) {
        null
    }
}
