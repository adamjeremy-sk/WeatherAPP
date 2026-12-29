// The three services that have the past hours of a station: what each is asked, for how many days at once, and how long they are kept.
package com.weatherapp.libre.charts

import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** [ask] gives the days of one request; where the service cuts its answer it takes several. */
internal class HourService(
    /** The kind of station whose identifier it knows. */
    val stations: StationKind,
    /** The beginning of its files' names, before the station's identifier. */
    val file: String,
    val settling: Settling,
    /** How many days back it keeps; null means all that are ever asked for. */
    val daysBack: Long?,
    /** So many days a request at most; the requests go out together. */
    val daysARequest: Long,
    val ask: suspend (ChartPlace, Station, List<LocalDate>, onLate: () -> Unit) -> Map<LocalDate, DayReadings>
)

internal class HourServices(private val source: ChartSource, private val now: () -> Instant) {

    /** Environment Canada's finished days, in tenths of a degree. They come a day late, some days only weeks later. */
    val climate = HourService(
        StationKind.C, "station", Settling(Duration.ofHours(48)) { it.isWithoutTemperatures }, daysBack = null, daysARequest = 60
    ) { _, station, dates, onLate -> EcccCharts.hours(source.eccc(EcccCharts.hourlyUrl(station.id, dates.first(), dates.last()), onLate)) }

    /** Environment Canada's readings of today and the last weeks, in tenths of a degree. About 30 days are kept there. */
    val realTime = HourService(StationKind.A, "swob", Settling(Duration.ofHours(6)), daysBack = 29, daysARequest = 7, ask = ::askRealTime)

    /** The airports of the world; about 15 days are kept there. */
    val airports = HourService(StationKind.A, "airport", Settling(Duration.ofHours(6)), daysBack = 14, daysARequest = 3, ask = ::askAirport)

    /** An airport that reports very often fills an answer: then each day is asked for by itself. */
    private suspend fun askRealTime(place: ChartPlace, station: Station, dates: List<LocalDate>, onLate: () -> Unit): Map<LocalDate, DayReadings> {
        val moment = now()
        val from = dates.first().atStartOfDay(place.zone).toInstant() - AirportReadings.NEAR
        val to = minOf(dates.last().plusDays(1).atStartOfDay(place.zone).toInstant(), moment)
        val answer = source.eccc(SwobReadings.url(station.id, from, to), onLate)
        if (SwobReadings.isCut(answer) && dates.size > 1) {
            return dates.fold(emptyMap()) { days, date -> days + askRealTime(place, station, listOf(date), onLate) }
        }
        val messages = SwobReadings.messages(answer)
        return dates.associateWith { SwobReadings.day(messages, it, place.zone, moment) }
    }

    /**
     * The times of the answer are checked: readings after the end asked for mean that the service did not keep to it, and a full
     * answer may lack the oldest, so then each day is asked for by itself.
     */
    private suspend fun askAirport(place: ChartPlace, station: Station, dates: List<LocalDate>, onLate: () -> Unit): Map<LocalDate, DayReadings> {
        val moment = now()
        val from = dates.first().atStartOfDay(place.zone).toInstant() - AirportReadings.NEAR
        val dayEnd = dates.last().plusDays(1).atStartOfDay(place.zone).toInstant()
        val end = minOf(dayEnd, moment)
        val hours = (Duration.between(from, end).toMinutes() + 59) / 60
        val url = AirportReadings.url(station.id, hours, end.takeIf { it < moment })
        val readings = AirportReadings.readings(source.airport(url, onLate))
        if (readings.any { it.time > end + AirportReadings.NEAR }) throw IOException("The answer is not of the time asked for")
        val isCut = readings.size >= AirportReadings.MOST_IN_AN_ANSWER && readings.minOf { it.time } > from + AirportReadings.NEAR
        if (isCut && dates.size > 1) {
            return dates.fold(emptyMap()) { days, date -> days + askAirport(place, station, listOf(date), onLate) }
        }
        return dates.associateWith { AirportReadings.day(readings, it, place.zone, moment) }
    }
}
