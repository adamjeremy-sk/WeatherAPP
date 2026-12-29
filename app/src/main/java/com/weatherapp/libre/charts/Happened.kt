// Puts together what happened in the last days: the hours of the thermometers, the station's book of days, and the model where there is neither.
package com.weatherapp.libre.charts

import java.time.Instant
import java.time.LocalDate

/**
 * [days] are of [daysSource], null when there are none; with [daysFromHours] they are the highest and lowest of the hourly
 * readings. Of the [hours] those [fromAirports] are from the airport service, by their times. For the [missing] days a service is
 * late or has failed: there the model stands in for what was not measured.
 */
data class Happened(
    val source: PastSource,
    val hours: List<HourValues>,
    val days: List<DayValues>,
    val daysSource: PastSource?,
    val daysFromHours: Boolean = false,
    val fromAirports: Set<Instant> = emptySet(),
    val missing: Set<LocalDate> = emptySet()
)

/**
 * The days before today of [hours] and [book], null while nothing is known of either. In Canada the days are the climate station's,
 * in the United States the climate centers', elsewhere, and where the service of the book is late or fails, from the hours. A Canadian or
 * U.S. place that has no such book gets the days of [series], and a place without any thermometer its hours too.
 */
fun happenedOf(
    place: ChartPlace,
    now: Instant,
    dates: List<LocalDate>,
    hours: ChartPart<PastHours>?,
    book: ChartPart<PastDays>?,
    series: ModelSeries?
): ChartPart<Happened>? {
    val today = now.atZone(place.zone).toLocalDate()
    val parts = listOf(hours, book)
    val past = hours.valueOrNull()
    val days = book.valueOrNull()
    val source = past?.source ?: days?.source
    val missing = when {
        hours == ChartPart.Failed || book.needsBackup -> dates.toSet()
        else -> past?.missing.orEmpty()
    }
    val happened = when {
        source != null -> ofThermometers(place, today, dates, source, past, days, book, series).copy(missing = missing)
        parts.all { it == ChartPart.NotAvailable } -> series?.let { ofModel(place, now, today, dates, it) }
        else -> null
    }
    return when {
        parts.any { it == null || it is ChartPart.Coming || (it is ChartPart.Stored && it.isOnItsWay) } ->
            if (parts.all { it == null }) null else ChartPart.Coming(happened, isLate = parts.any { it.needsBackup })
        happened == null -> if (parts.any { it.hasFailed }) ChartPart.Failed else ChartPart.NotAvailable
        parts.none { it.hasFailed } -> ChartPart.Loaded(happened)
        parts.any { it is ChartPart.Loaded } -> ChartPart.Loaded(happened, isIncomplete = true)
        else -> ChartPart.Stored(happened, parts.filterIsInstance<ChartPart.Stored<*>>().minOf { it.asOf })
    }
}

private fun ofModel(place: ChartPlace, now: Instant, today: LocalDate, dates: List<LocalDate>, series: ModelSeries): Happened {
    val wanted = (dates + today).toSet()
    val hours = series.hours.filter { it.time <= now && it.time.atZone(place.zone).toLocalDate() in wanted }
    val source = PastSource.ModelAnalysis(series.model)
    return Happened(source, hours, series.days.filter { it.date in dates }, source)
}

private fun ofThermometers(
    place: ChartPlace,
    today: LocalDate,
    dates: List<LocalDate>,
    source: PastSource,
    past: PastHours?,
    days: PastDays?,
    book: ChartPart<PastDays>?,
    series: ModelSeries?
): Happened {
    val happened = Happened(source, past?.hours.orEmpty(), days?.days.orEmpty(), days?.source, fromAirports = past?.fromAirports.orEmpty())
    if (days != null) return happened
    val hasNoBook = (place.isCanadian || place.isAmerican) && book == ChartPart.NotAvailable
    if (hasNoBook) {
        if (series == null) return happened
        return happened.copy(days = series.days.filter { it.date in dates }, daysSource = PastSource.ModelAnalysis(series.model))
    }
    val byDate = happened.hours.groupBy { it.time.atZone(place.zone).toLocalDate() }
    val fromHours = dates.filter { it < today }.mapNotNull { AirportReadings.fromHours(it, byDate[it].orEmpty()) }
    return happened.copy(days = fromHours, daysSource = source.takeIf { fromHours.isNotEmpty() }, daysFromHours = true)
}
