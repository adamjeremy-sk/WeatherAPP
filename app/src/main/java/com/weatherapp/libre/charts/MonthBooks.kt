// The finished days of one month: of the thermometer that fits the place, else of the model. Each month has its own file.
package com.weatherapp.libre.charts

import com.weatherapp.libre.ForecastModel
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

private const val MONTHS_BACK = 12L

/** The forecast service keeps a model's past days this far back. */
private const val MODEL_DAYS_BACK = 92L

/** A day's values come or are corrected late; after this they are not asked for again. */
private val SETTLES: Duration = Duration.ofHours(48)

internal class MonthBooks(
    private val cache: DayCache,
    private val store: ChartStore,
    private val source: ChartSource,
    private val stations: () -> Stations,
    private val now: () -> Instant
) {

    /** Null when [month] is not one of the running month and the 12 before, or there is no more any source for it. */
    suspend fun load(place: ChartPlace, month: YearMonth, model: ForecastModel): MonthValues? {
        val today = now().atZone(place.zone).toLocalDate()
        val current = YearMonth.from(today)
        if (month > current || month < current.minusMonths(MONTHS_BACK)) return null
        val dates = (1..month.lengthOfMonth()).map(month::atDay).filter { it < today }
        if (dates.isEmpty()) return MonthValues(month, emptyList(), null)
        return official(place, month, dates) ?: ofModel(place, month, dates, today, model)
    }

    /** Of the nearest fitting station with days in this month, of three at most; null when none has any. */
    private suspend fun official(place: ChartPlace, month: YearMonth, dates: List<LocalDate>): MonthValues? {
        val kind = when {
            place.isCanadian -> StationKind.C
            place.isAmerican -> StationKind.A
            else -> return null
        }
        val near = stations().fitting(kind, place.latitude, place.longitude, place.elevation) {
            kind == StationKind.C || it.isAmerican
        }
        for ((station, distance) in near) {
            val days = stored(place, "$month-${station.id}", dates) { due ->
                if (kind == StationKind.C) {
                    val daily = source.eccc(EcccCharts.dailyUrl(station.id, due.first(), due.last()))
                    EcccCharts.days(daily)
                } else {
                    source.acis(AcisCharts.daysRequest(station.id, due.first(), due.last()))?.let(AcisCharts::days).orEmpty()
                }
            }
            if (days.isNotEmpty()) return MonthValues(month, days, PastSource.Thermometer(station.name, distance))
        }
        return null
    }

    private suspend fun ofModel(
        place: ChartPlace,
        month: YearMonth,
        dates: List<LocalDate>,
        today: LocalDate,
        chosen: ForecastModel
    ): MonthValues? {
        // As for the other parts: the ensemble has no days of its own.
        val model = if (chosen.isEnsemble) ForecastModel.GFS else chosen
        val oldest = today.minusDays(MODEL_DAYS_BACK)
        val days = stored(place, "$month-${model.idKey}", dates) { due ->
            val there = due.filter { it >= oldest }
            if (there.isEmpty()) return@stored emptyMap()
            val pastDays = today.toEpochDay() - there.first().toEpochDay()
            OpenMeteoCharts.days(source.openMeteo(OpenMeteoCharts.pastDaysUrl(place.latitude, place.longitude, model, pastDays)))
        }
        if (days.isEmpty()) return if (dates.last() < oldest) null else MonthValues(month, days, null)
        return MonthValues(month, days, PastSource.ModelAnalysis(model))
    }

    /** The days of [dates] that have values; a day with none is left out. */
    private suspend fun stored(
        place: ChartPlace,
        what: String,
        dates: List<LocalDate>,
        fetch: suspend (List<LocalDate>) -> Map<LocalDate, DayValues>
    ): List<DayValues> {
        val name = store.nameFor(place.latitude, place.longitude, "month-$what")
        val readings = cache.days(name, place.zone, dates, SETTLES, daysKept = null, isLate = { it.isWithoutTemperatures }) { due ->
            fetch(due).filterValues { it != DayValues(it.date) }.mapValues { DayReadings(day = it.value) }
        }
        return dates.mapNotNull { readings[it]?.day }
    }
}
