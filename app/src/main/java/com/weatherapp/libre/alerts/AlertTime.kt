// Reads the timestamps of alert messages and names the form in which an expiry is shown.
package com.weatherapp.libre.alerts

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException

object AlertTime {

    /** For an expiry shown to the user: the zone's short name says whose clock it is. */
    const val EXPIRY_PATTERN = "EEE, MMM d • h:mm a z"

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
