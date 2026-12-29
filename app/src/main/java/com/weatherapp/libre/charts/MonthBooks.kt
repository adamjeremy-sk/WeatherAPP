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
private val SETTLING = Settling(Duration.ofHours(48)) { it.isWithoutTemperatures }

internal class MonthBooks(
    private val cache: DayCache,
    private val store: ChartStore,
    private val source: ChartSource,
    private val stations: () -> Stations,
    private val now: () -> Instant
) {

    /** Null when [month] is not one of the running month and the 12 before, or there is no more any source for it. [onLate]: a station's book lets wait for itself. */
    suspend fun load(place: ChartPlace, month: YearMonth, model: ForecastModel, onLate: () -> Unit): MonthValues? {
        val today = now().atZone(place.zone).toLocalDate()
        val current = YearMonth.from(today)
        if (month > current || month < current.minusMonths(MONTHS_BACK)) return null
        val dates = (1..month.lengthOfMonth()).map(month::atDay).filter { it < today }
        if (dates.isEmpty()) return MonthValues(month, emptyList(), null)
        return official(place, month, dates, onLate) ?: ofModel(place, month, dates, today, model)
    }

    /** Of the nearest fitting station with days in this month, of three at most; null when none has any. */
    private suspend fun official(place: ChartPlace, month: YearMonth, dates: List<LocalDate>, onLate: () -> Unit): MonthValues? {
        for ((station, distance) in stations().withDays(place)) {
            val days = stored(place, "$month-${station.id}", dates) { due -> source.daysOf(station, due, onLate) }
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
        val model = chosen.withDays
        val oldest = today.minusDays(MODEL_DAYS_BACK)
        // The service has nothing of such a month any more, but the phone may have kept it
        if (dates.last() < oldest) return keptOf(place, "month-$month-${model.idKey}", dates).ifEmpty { null }?.let { MonthValues(month, it, PastSource.ModelAnalysis(model)) }
        val days = stored(place, "$month-${model.idKey}", dates) { due ->
            val there = due.filter { it >= oldest }
            if (there.isEmpty()) return@stored emptyMap()
            val pastDays = today.toEpochDay() - there.first().toEpochDay()
            OpenMeteoCharts.days(source.openMeteo(OpenMeteoCharts.pastDaysUrl(place.latitude, place.longitude, model, pastDays)))
        }
        return MonthValues(month, days, PastSource.ModelAnalysis(model).takeIf { days.isNotEmpty() })
    }

    /** What the phone holds of [model]'s own past days in [month], to stand in for a station's book; there is no request for it. */
    fun ofModelOnThePhone(place: ChartPlace, month: YearMonth, model: ForecastModel): List<DayValues> {
        val dates = (1..month.lengthOfMonth()).map(month::atDay)
        return (keptOf(place, "month-$month-${model.withDays.idKey}", dates) + keptOf(place, "model-${model.withDays.idKey}", dates)).distinctBy { it.date }
    }

    /** Only days that were over when they came: of the others the file has what was forecast for them. */
    private fun keptOf(place: ChartPlace, what: String, dates: List<LocalDate>): List<DayValues> {
        val kept = cache.look(store.nameFor(place.latitude, place.longitude, what), place.zone, dates, Settling(Duration.ZERO))
        return dates.filter { it !in kept.due }.mapNotNull { kept.readings[it]?.day }.filter { it != DayValues(it.date) }
    }

    /** The days of [dates] that have values; a day with none is left out. */
    private suspend fun stored(
        place: ChartPlace,
        what: String,
        dates: List<LocalDate>,
        fetch: suspend (List<LocalDate>) -> Map<LocalDate, DayValues>
    ): List<DayValues> {
        val name = store.nameFor(place.latitude, place.longitude, "month-$what")
        val readings = cache.days(name, place.zone, dates, SETTLING, daysKept = null) { due ->
            fetch(due).filterValues { it != DayValues(it.date) }.mapValues { DayReadings(day = it.value) }
        }
        return dates.mapNotNull { readings[it]?.day }
    }
}
