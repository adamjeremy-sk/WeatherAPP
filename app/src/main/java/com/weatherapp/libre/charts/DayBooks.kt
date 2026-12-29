// The books of days that weather services keep of their stations: Environment Canada's and that of the U.S. climate centers.
package com.weatherapp.libre.charts

import java.time.Duration
import java.time.LocalDate

/** A day's values come or are corrected late; after this they are not asked for again, but for a day that is still empty. */
private val SETTLING = Settling(Duration.ofHours(48)) { it.isWithoutTemperatures }

/** The nearest stations that fit [place] and have such a book, three at most; none outside Canada and the United States. */
internal fun Stations.withDays(place: ChartPlace): List<NearStation> = when {
    place.isCanadian -> fitting(StationKind.C, place.latitude, place.longitude, place.elevation)
    place.isAmerican -> fitting(StationKind.A, place.latitude, place.longitude, place.elevation) { it.isAmerican }
    else -> emptyList()
}

/** The days from the first to the last of [dates] that [station] has. */
internal suspend fun ChartSource.daysOf(station: Station, dates: List<LocalDate>, onLate: () -> Unit): Map<LocalDate, DayValues> =
    if (station.kind == StationKind.C) EcccCharts.days(eccc(EcccCharts.dailyUrl(station.id, dates.first(), dates.last()), onLate))
    else acis(AcisCharts.daysRequest(station.id, dates.first(), dates.last()), onLate)?.let(AcisCharts::days).orEmpty()

internal class DayBooks(private val cache: DayCache, private val store: ChartStore, private val source: ChartSource, private val stations: () -> Stations) {

    /** The days of the nearest fitting station that has any of [dates]; null when none does. */
    suspend fun load(place: ChartPlace, dates: List<LocalDate>, onLate: () -> Unit): PastDays? {
        for ((station, distance) in stations().withDays(place)) {
            val name = store.nameFor(place.latitude, place.longitude, "days-${station.id}")
            val book = cache.days(name, place.zone, dates, SETTLING) { due ->
                source.daysOf(station, due, onLate).mapValues { DayReadings(day = it.value) }
            }
            val days = dates.mapNotNull { book[it]?.day }
            if (days.isNotEmpty()) return PastDays(PastSource.Thermometer(station.name, distance), days)
        }
        return null
    }
}
