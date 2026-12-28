// The days of a chart as one table: what happened, what is forecast, the normal values and the records, joined by date.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.charts.AirportReadings
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.DayValues
import com.weatherapp.libre.charts.Happened
import com.weatherapp.libre.charts.ModelSeries
import com.weatherapp.libre.charts.MonthValues
import com.weatherapp.libre.charts.NormalDay
import com.weatherapp.libre.charts.NormalRange
import com.weatherapp.libre.charts.PastSource
import com.weatherapp.libre.charts.RangeBasis
import com.weatherapp.libre.charts.RecordDay
import com.weatherapp.libre.charts.Records
import java.time.LocalDate
import java.time.MonthDay

/** Whose a value is: a station's, the model's own for a day that has passed, or forecast. */
enum class Origin { MEASURED, FROM_HOURS, OF_MODEL, FORECAST }

/** A day of a chart. What is null is not known, never 0. [ofModel]: what the model has for a day that has passed. */
class ChartDay(
    val date: LocalDate,
    private val values: DayValues?,
    /** Whose the temperatures are. */
    val origin: Origin,
    private val ofModel: DayValues?,
    val normal: NormalDay?,
    val record: RecordDay?,
    private val isRangeOfStations: Boolean
) {
    val isForecast get() = origin == Origin.FORECAST
    val high: Double? get() = values?.temperatureMax
    val low: Double? get() = values?.temperatureMin

    private val isMeasured get() = origin == Origin.MEASURED || origin == Origin.FROM_HOURS

    /** A sum of rain and snow or a wind that no station measured is the model's, and is named as that. */
    fun origin(measure: Measure): Origin = when {
        measure == Measure.TEMPERATURE || !isMeasured -> origin
        (if (measure == Measure.WIND) values?.windMaxKmh else values?.precipitationMm) != null -> origin
        else -> Origin.OF_MODEL
    }

    private fun of(measure: Measure) = if (isMeasured && origin(measure) == Origin.OF_MODEL) ofModel else values

    val precipitationMm: Double? get() = of(Measure.PRECIPITATION)?.precipitationMm
    val snowCm: Double? get() = of(Measure.PRECIPITATION)?.snowCm
    val windKmh: Double? get() = of(Measure.WIND)?.windMaxKmh
    val gustKmh: Double? get() = of(Measure.WIND)?.gustMaxKmh

    /** The height of the day's bar. */
    fun bar(measure: Measure): Double? = if (measure == Measure.WIND) windKmh else precipitationMm

    /**
     * How much warmer the day was than normal, the mean of its high and low. Null where that is not to be said: a range
     * that does not fit the thermometers here, or a past day that none of them measured.
     */
    val fromNormal: Double?
        get() {
            if (!isRangeOfStations || origin == Origin.OF_MODEL) return null
            return ((high ?: return null) + (low ?: return null) - (normal ?: return null).meanMax - normal.meanMin) / 2
        }
}

/** [days] have no gaps between their dates; [isComplete] when none of the parts with their values is still on its way. */
class DaysTable(val today: LocalDate, val days: List<ChartDay>, val isComplete: Boolean = true) {

    val todayIndex: Int = days.indexOfFirst { it.date == today }

    /** Whether a day that has passed is without a value of the station's own book of days. */
    fun lacksMeasuredDays(measure: Measure): Boolean = days.any { day ->
        !day.isForecast && (day.origin != Origin.MEASURED || day.high == null || (measure == Measure.WIND && day.origin(measure) != Origin.MEASURED))
    }

    companion object {
        const val DAYS_BACK = 7L

        private fun NormalRange?.isOfStations() = this?.basis is RangeBasis.Adjusted || this?.basis is RangeBasis.Official

        /** The 7 days that have passed, today, and all that the model has. */
        fun of(state: ChartsState): DaysTable {
            val parts = state.parts
            val today = state.today
            val series = parts.series.valueOrNull()
            val last = series?.days?.lastOrNull { it.temperatureMax != null }?.date?.takeIf { it >= today } ?: today
            val dates = generateSequence(today.minusDays(DAYS_BACK)) { it.plusDays(1) }.takeWhile { it <= last }.toList()
            val happened = parts.happened.valueOrNull()
            val past = happened?.let { pastDays(state.place, it, dates.filter { date -> date < today }) }.orEmpty()
            return DaysTable(today, days(dates, today, past, series, parts), isComplete = parts.happened != null && parts.series != null)
        }

        /** All days of a month; the finished ones of [values], and in the running month the coming ones of the model. */
        fun of(state: ChartsState, dates: List<LocalDate>, book: ChartPart<MonthValues>?): DaysTable {
            val values = book.valueOrNull()
            val origin = if (values?.source is PastSource.Thermometer) Origin.MEASURED else Origin.OF_MODEL
            val inTheBook = values?.days.orEmpty().associate { it.date to (it to origin) }
            val past = inTheBook + if (book == null) emptyMap() else notInTheBook(state, dates.filter { it < state.today && it !in inTheBook })
            return DaysTable(state.today, days(dates, state.today, past, state.parts.series.valueOrNull(), state.parts), isComplete = values != null)
        }

        /**
         * The book of a day comes hours after its end, and sometimes not at all: until then it is made of the station's hourly
         * readings, or, where these are known not to be there, it is the model's.
         */
        private fun notInTheBook(state: ChartsState, dates: List<LocalDate>): Map<LocalDate, Pair<DayValues, Origin>> {
            val happened = state.parts.happened.valueOrNull()
            val hours = happened?.takeIf { it.source is PastSource.Thermometer }?.hours.orEmpty().groupBy { it.time.atZone(state.place.zone).toLocalDate() }
            val isKnown = state.parts.happened.let { it is ChartPart.Loaded && !it.isIncomplete }
            val ofModel = state.parts.series.valueOrNull()?.takeIf { isKnown }?.days.orEmpty().associateBy { it.date }
            return dates.mapNotNull { date ->
                AirportReadings.fromHours(date, hours[date].orEmpty())?.let { date to (it to Origin.FROM_HOURS) }
                    ?: ofModel[date]?.let { date to (it to Origin.OF_MODEL) }
            }.toMap()
        }

        private fun days(dates: List<LocalDate>, today: LocalDate, past: Map<LocalDate, Pair<DayValues, Origin>>, series: ModelSeries?, parts: ChartsParts): List<ChartDay> {
            val ofModel = series?.days.orEmpty().associateBy { it.date }
            val range: NormalRange? = parts.range.valueOrNull()
            val records: Records? = parts.records.valueOrNull()
            return dates.map { date ->
                val (values, origin) = if (date < today) past[date] ?: (null to Origin.MEASURED) else ofModel[date] to Origin.FORECAST
                val day = MonthDay.from(date)
                ChartDay(date, values, origin, ofModel[date].takeIf { date < today }, range?.days?.get(day), records?.days?.get(day), range.isOfStations())
            }
        }

        /**
         * A station's days with the wind of its hourly readings, which the daily books leave out. A day that is not in the
         * book yet is made of the hourly readings, and says so.
         */
        private fun pastDays(place: ChartPlace, happened: Happened, dates: List<LocalDate>): Map<LocalDate, Pair<DayValues, Origin>> {
            val days = happened.days.associateBy { it.date }
            if (happened.daysSource !is PastSource.Thermometer) return days.mapValues { it.value to Origin.OF_MODEL }
            val hours = happened.hours.groupBy { it.time.atZone(place.zone).toLocalDate() }
            return dates.mapNotNull { date ->
                val read = AirportReadings.fromHours(date, hours[date].orEmpty())
                val day = days[date] ?: return@mapNotNull read?.let { date to (it to Origin.FROM_HOURS) }
                val origin = if (happened.daysFromHours) Origin.FROM_HOURS else Origin.MEASURED
                date to (day.copy(windMaxKmh = day.windMaxKmh ?: read?.windMaxKmh, gustMaxKmh = day.gustMaxKmh ?: read?.gustMaxKmh) to origin)
            }.toMap()
        }
    }
}
