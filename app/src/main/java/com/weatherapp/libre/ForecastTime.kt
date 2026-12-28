// Reads the times of an Open-Meteo answer, and says how long a forecast counts as the present one.
package com.weatherapp.libre

import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Minutes after which a forecast is loaded again when the app comes to the front and the user has caching off. */
private const val LIMIT_WITHOUT_CACHING = 60

/**
 * The place's zone, for showing times; the offset of the answer when it names no zone, and the phone's zone when it has
 * neither. When the phone's rules for the named zone gave another offset at the fetch, its zone data is old, and the
 * offset of the answer is the zone. The moment is that of the fetch, so that an ordinary clock change after it keeps the
 * name; a file that does not say when it was fetched keeps it too.
 *
 * Limits, only on a phone without the update and only for dates far from today: a forecast fetched in the summer half of
 * the year agrees with the old rules and keeps the name, so dates of the next winter are an hour early. While the offset
 * is used, dates before the change of the rules are an hour late.
 */
fun WeatherResponse.placeZone(): ZoneId {
    val named = namedZone()
    val offset = offset()
    val isOutdated = named != null && offset != null && fetchedAtEpochMillis > 0L && named.rules.getOffset(fetchedAt) != offset
    return (if (isOutdated) offset else named) ?: offset ?: ZoneId.systemDefault()
}

/**
 * What the times of the answer are written in. They are local times without an offset, all of them with the one offset
 * that `utc_offset_seconds` gives, also when the clocks of the place change within the forecast. Files of older versions
 * have no offset: then the zone's rules.
 */
fun WeatherResponse.zoneOfTimes(): ZoneId = offset() ?: namedZone() ?: ZoneId.systemDefault()

private fun WeatherResponse.offset(): ZoneOffset? =
    utcOffsetSeconds?.takeIf { it in ZoneOffset.MIN.totalSeconds..ZoneOffset.MAX.totalSeconds }?.let(ZoneOffset::ofTotalSeconds)

private fun WeatherResponse.namedZone(): ZoneId? = zoneNamed(timezone)

/** The zone called [name]; null when there is no such zone or no name. */
fun zoneNamed(name: String?): ZoneId? = try {
    name?.takeIf { it.isNotBlank() }?.let(ZoneId::of)
} catch (e: DateTimeException) {
    null
}

private const val LOCAL_TIME_LENGTH = 16

/** The moment of [text], a local time in [zone] unless it has a `Z` or an offset of its own; null when it is no time. */
fun parseForecastTime(text: String, zone: ZoneId): Instant? = try {
    // "2026-12-28T00:00", as the service writes them, has no room for an offset; to look for one takes many times as long
    val time = if (text.length == LOCAL_TIME_LENGTH) LocalDateTime.parse(text) else DateTimeFormatter.ISO_DATE_TIME.parseBest(text, OffsetDateTime::from, LocalDateTime::from)
    when (time) {
        is OffsetDateTime -> time.toInstant()
        is LocalDateTime -> time.atZone(zone).toInstant()
        else -> null
    }
} catch (e: DateTimeParseException) {
    null
}

/** When the forecast was fetched. */
val WeatherResponse.fetchedAt: Instant get() = Instant.ofEpochMilli(fetchedAtEpochMillis)

/** The date it is at the place. */
fun WeatherResponse.dateAtPlace(moment: Instant): LocalDate = moment.atZone(placeZone()).toLocalDate()

/** Whether the forecast is older than the time the user set, or was fetched on another date of the place. */
fun WeatherResponse.isOld(preferences: LocationPreferences, now: Instant): Boolean {
    val limit = if (preferences.isCacheTtlEnabled()) preferences.getCacheTtlMinutes() else LIMIT_WITHOUT_CACHING
    val age = Duration.between(fetchedAt, now)
    return age >= Duration.ofMinutes(limit.toLong()) || dateAtPlace(fetchedAt) != dateAtPlace(now)
}

/** Whether the forecast is an hour old or more, whatever time the user set. False when its time is not known. */
fun WeatherResponse.isPastTheHour(now: Instant): Boolean =
    fetchedAtEpochMillis > 0L && Duration.between(fetchedAt, now) >= Duration.ofHours(1)

/** The model it comes from; null for a file that does not say so. */
val WeatherResponse.sourceModel: ForecastModel?
    get() = ForecastModel.entries.find { it.idKey == sourceModelName }
