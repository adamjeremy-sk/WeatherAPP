// The thermometers of a place: which airport and which climate station serve it for given days, and their readings.
package com.weatherapp.libre.charts

import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** A Canadian climate station's readings come a day late; an airport's are about on time. */
private val CLIMATE_SETTLES: Duration = Duration.ofHours(48)
private val AIRPORT_SETTLES: Duration = Duration.ofHours(6)
private val US_DAYS_SETTLE: Duration = Duration.ofHours(48)

/** The service keeps an airport's readings for about 15 days. */
private const val AIRPORT_DAYS_THERE = 14L

/** No request is for more days, so that an answer is not cut. */
private const val DAYS_A_REQUEST = 3L

/** A finished day of the climate station takes the airport's place when it has this many hours. */
private const val HOURS_TO_REPLACE = 20

internal class StationData(
    val source: PastSource.Thermometer,
    val hours: List<HourValues>,
    val days: List<DayValues>
)

/** The hours of the thermometers together: the airport's, and on [climateDates] those of the [climate] station. */
internal class Observed(
    val airport: StationData?,
    val climate: StationData?,
    val climateDates: Set<LocalDate>,
    val hours: List<HourValues>
)

internal class Readings(
    private val cache: DayCache,
    private val store: ChartStore,
    private val source: ChartSource,
    private val stations: () -> Stations,
    private val now: () -> Instant
) {

    /** What the thermometers of [place] measured on [dates]; null when none fits or none has readings. Of a service that fails [answers] knows. */
    suspend fun observed(place: ChartPlace, dates: List<LocalDate>, answers: Answers): Observed? {
        val airport = answers.ask { airport(place, dates) }
        val today = now().atZone(place.zone).toLocalDate()
        val climate = if (place.isCanadian) answers.ask { climate(place, dates.filter { it < today }) } else null
        if (airport == null && climate == null) return null
        fun byDate(data: StationData?) = data?.hours.orEmpty().groupBy { it.time.atZone(place.zone).toLocalDate() }
        val ofAirport = byDate(airport)
        val ofClimate = byDate(climate)
        val climateDates = ofClimate.filter { (date, hours) ->
            airport == null || (date < today && hours.count { it.temperature != null } >= HOURS_TO_REPLACE)
        }.keys
        val hours = dates.flatMap { (if (it in climateDates) ofClimate[it] else ofAirport[it]).orEmpty() }
        return Observed(airport, climate, climateDates, hours)
    }

    /** The nearest fitting airport with readings for [dates], of three at most. */
    private suspend fun airport(place: ChartPlace, dates: List<LocalDate>): StationData? {
        val oldestThere = now().atZone(place.zone).toLocalDate().minusDays(AIRPORT_DAYS_THERE)
        for ((station, distance) in fitting(StationKind.A, place)) {
            val name = store.nameFor(place.latitude, place.longitude, "airport-${station.id}")
            val readings = cache.days(name, place.zone, dates, AIRPORT_SETTLES) { due ->
                airportDays(place, station, due.filter { it >= oldestThere })
            }
            val hours = dates.flatMap { readings[it]?.hours.orEmpty() }
            if (hours.isNotEmpty()) return StationData(PastSource.Thermometer(station.name, distance), hours, emptyList())
        }
        return null
    }

    /** Asks for [dates] in pieces of three days at most. */
    private suspend fun airportDays(place: ChartPlace, station: Station, dates: List<LocalDate>): Map<LocalDate, DayReadings> {
        val received = mutableMapOf<LocalDate, DayReadings>()
        var left = dates.sorted()
        while (left.isNotEmpty()) {
            val (piece, rest) = left.partition { it < left.first().plusDays(DAYS_A_REQUEST) }
            received += airportPiece(place, station, piece)
            left = rest
        }
        return received
    }

    /**
     * One request. The times of the answer are checked: readings after the end asked for mean that the service did not
     * keep to it, and a full answer may lack the oldest, so then each day is asked for by itself.
     */
    private suspend fun airportPiece(place: ChartPlace, station: Station, dates: List<LocalDate>): Map<LocalDate, DayReadings> {
        val moment = now()
        val from = dates.first().atStartOfDay(place.zone).toInstant() - AirportReadings.NEAR
        val dayEnd = dates.last().plusDays(1).atStartOfDay(place.zone).toInstant()
        val end = minOf(dayEnd, moment)
        val hours = (Duration.between(from, end).toMinutes() + 59) / 60
        val url = AirportReadings.url(station.id, hours, end.takeIf { it < moment })
        val readings = AirportReadings.readings(source.airport(url))
        if (readings.any { it.time > end + AirportReadings.NEAR }) throw IOException("The answer is not of the time asked for")
        val isCut = readings.size >= AirportReadings.MOST_IN_AN_ANSWER && readings.minOf { it.time } > from + AirportReadings.NEAR
        if (isCut && dates.size > 1) {
            return dates.fold(emptyMap()) { days, date -> days + airportPiece(place, station, listOf(date)) }
        }
        return dates.associateWith { AirportReadings.day(readings, it, place.zone, moment) }
    }

    /** The nearest fitting Canadian climate station with readings for [dates], of three at most. */
    private suspend fun climate(place: ChartPlace, dates: List<LocalDate>): StationData? {
        if (dates.isEmpty()) return null
        // The station's days are those of standard time: in summer the first hour of a day is in the station's day before.
        val asked = listOf(dates.first().minusDays(1)) + dates
        for ((station, distance) in fitting(StationKind.C, place)) {
            val name = store.nameFor(place.latitude, place.longitude, "station-${station.id}")
            val readings = cache.days(name, place.zone, asked, CLIMATE_SETTLES, isLate = { it.isWithoutTemperatures }) { due ->
                val hourly = source.eccc(EcccCharts.hourlyUrl(station.id, due.first(), due.last()))
                val daily = source.eccc(EcccCharts.dailyUrl(station.id, due.first(), due.last()))
                EcccCharts.readings(hourly, daily)
            }
            val wanted = dates.toSet()
            val hours = readings.values.flatMap { it.hours }.filter { it.time.atZone(place.zone).toLocalDate() in wanted }
            val days = dates.mapNotNull { readings[it]?.day }
            if (hours.isNotEmpty() || days.isNotEmpty()) {
                return StationData(PastSource.Thermometer(station.name, distance), hours.sortedBy { it.time }, days)
            }
        }
        return null
    }

    /** The days of the nearest fitting U.S. airport that the climate centers know, of three at most. */
    suspend fun usDays(place: ChartPlace, dates: List<LocalDate>): StationData? {
        for ((station, distance) in fitting(StationKind.A, place) { it.isAmerican }) {
            val name = store.nameFor(place.latitude, place.longitude, "days-${station.id}")
            val official = cache.days(name, place.zone, dates, US_DAYS_SETTLE, isLate = { it.isWithoutTemperatures }) { due ->
                val answer = source.acis(AcisCharts.daysRequest(station.id, due.first(), due.last()))
                answer?.let(AcisCharts::days).orEmpty().mapValues { DayReadings(day = it.value) }
            }
            val days = dates.mapNotNull { official[it]?.day }
            if (days.isNotEmpty()) return StationData(PastSource.Thermometer(station.name, distance), emptyList(), days)
        }
        return null
    }

    private fun fitting(kind: StationKind, place: ChartPlace, accept: (Station) -> Boolean = { true }) =
        stations().fitting(kind, place.latitude, place.longitude, place.elevation, accept)
}
