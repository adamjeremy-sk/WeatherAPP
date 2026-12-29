// The records of the days of the year: of a Canadian area, of a U.S. station, else the extremes of the stored range.
package com.weatherapp.libre.charts

import kotlinx.coroutines.currentCoroutineContext
import java.time.Duration
import java.time.Instant
import java.time.MonthDay

private const val KEPT_DAYS = 30L

internal class RecordBooks(
    private val store: ChartStore,
    private val source: ChartSource,
    private val stations: () -> Stations,
    private val now: () -> Instant
) {

    /** The records of [wanted] from the official book that fits [place]; null when none does or it has none of them. */
    suspend fun official(place: ChartPlace, wanted: Set<MonthDay>): Records? {
        val kind = when {
            place.isCanadian -> StationKind.R
            place.isAmerican -> StationKind.A
            else -> return null
        }
        val near = stations().fitting(kind, place.latitude, place.longitude, place.elevation) { kind == StationKind.R || it.isAmerican }
        for ((station, distance) in near) {
            val days = book(place, station).filterKeys { it in wanted }
            if (days.isEmpty()) continue
            val source = if (kind == StationKind.R) {
                RecordSource.Area(station.name, station.extra)
            } else {
                RecordSource.Station(station.name, distance)
            }
            return Records(source, days)
        }
        return null
    }

    /** All days of the year, asked for again after 30 days: a record can be broken. */
    private suspend fun book(place: ChartPlace, station: Station): Map<MonthDay, RecordDay> {
        val name = store.nameFor(place.latitude, place.longitude, "records-${station.id}")
        val lines = store.read(name)?.lines().orEmpty()
        val fetched = lines.firstOrNull()?.toLongOrNull()
        val storedOnly = currentCoroutineContext()[StoredOnly]
        if (fetched != null && Duration.between(Instant.ofEpochMilli(fetched), now()).toDays() < KEPT_DAYS) {
            return lines.drop(1).map { it.split('\t') }.filter { it.size == 5 }.associate { c ->
                MonthDay.parse(c[0]) to RecordDay(c[1].toDoubleOrNull(), c[2].toIntOrNull(), c[3].toDoubleOrNull(), c[4].toIntOrNull())
            }
        }
        if (storedOnly != null) storedOnly.note(emptyList(), isDue = true)
        val records = if (station.kind == StationKind.R) {
            EcccCharts.records(source.eccc(EcccCharts.recordsUrl(station.id)))
        } else {
            source.acis(AcisCharts.recordsRequest(station.id))?.let(AcisCharts::records).orEmpty()
        }
        val rows = records.map { (day, r) -> "$day\t${r.high ?: ""}\t${r.highYear ?: ""}\t${r.low ?: ""}\t${r.lowYear ?: ""}" }
        store.write(name, (listOf(now().toEpochMilli().toString()) + rows).joinToString("\n"))
        return records
    }
}
