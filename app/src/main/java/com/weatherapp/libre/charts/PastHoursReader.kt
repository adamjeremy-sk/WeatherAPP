// What thermometers measured in the past hours of a place: in Canada Environment Canada's readings with the airport service as their backup, elsewhere the airports'.
package com.weatherapp.libre.charts

import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import java.time.Instant
import java.time.LocalDate

internal class PastHoursReader(
    private val requests: HourRequests,
    private val services: HourServices,
    private val stations: () -> Stations,
    private val now: () -> Instant
) {
    /** The hours of [dates] as they come. The last one is what there is in the end: not available where no thermometer has any. */
    fun read(place: ChartPlace, dates: List<LocalDate>, steps: Steps): Flow<ChartPart<PastHours>> = channelFlow {
        if (place.isCanadian) CanadianHours(place, dates, steps, ::search, now, this).read() else elsewhere(place, dates, steps)
    }

    /** Whether any thermometer fits [place]. */
    fun isThereAny(place: ChartPlace): Boolean = StationKind.entries.filter { it == StationKind.A || (it == StationKind.C && place.isCanadian) }
        .any { stations().fitting(it, place.latitude, place.longitude, place.elevation).isNotEmpty() }

    private fun search(which: (HourServices) -> HourService, place: ChartPlace, dates: List<LocalDate>): HourSearch {
        val service = which(services)
        val near = if (dates.isEmpty()) emptyList() else stations().fitting(service.stations, place.latitude, place.longitude, place.elevation)
        return HourSearch(service, place, dates, near, requests)
    }

    private suspend fun ProducerScope<ChartPart<PastHours>>.elsewhere(place: ChartPlace, dates: List<LocalDate>, steps: Steps) {
        val airports = search(HourServices::airports, place, dates)
        val wanted = dates.toSet()
        fun hours() = PastHours(
            airports.station?.thermometer(), airports.hours.sortedBy { it.time },
            fromAirports = airports.hours.map { it.time }.toSet(), missing = airports.missing intersect wanted
        )
        val planned = airports.plan()
        if (planned > 0) send(ChartPart.Coming(hours()))
        steps.plan(planned)
        airports.run(steps) { send(ChartPart.Coming(hours())) }
        airports.endSteps(steps)
        send(resultOf(hours(), hasFailed = airports.hasFailed, hasNew = airports.hasNew, airports.asOf))
    }
}

/** With a failure it is incomplete, or old when nothing else is new. */
internal fun resultOf(hours: PastHours, hasFailed: Boolean, hasNew: Boolean, asOf: Instant?): ChartPart<PastHours> = when {
    hours.hours.isEmpty() -> if (hasFailed) ChartPart.Failed else ChartPart.NotAvailable
    !hasFailed -> ChartPart.Loaded(hours)
    hasNew || asOf == null -> ChartPart.Loaded(hours, isIncomplete = true)
    else -> ChartPart.Stored(hours, asOf)
}

internal fun NearStation.thermometer() = PastSource.Thermometer(station.name, distanceKm)
