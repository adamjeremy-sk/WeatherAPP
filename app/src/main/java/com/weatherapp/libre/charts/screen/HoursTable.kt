// The hours of the chart as one table: what happened, what was forecast the day before and what is forecast, joined by time.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.R
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.HourValues
import com.weatherapp.libre.charts.ModelSeries
import com.weatherapp.libre.charts.PastHours
import com.weatherapp.libre.charts.valueOrNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What a chart is of. */
enum class Measure(val title: Int) {
    TEMPERATURE(R.string.chart_temperature),
    PRECIPITATION(R.string.chart_rain_and_snow),
    WIND(R.string.chart_wind)
}

/**
 * An hour of the chart. A null is not known, never 0. [happened] was measured, or is the model's own value where no
 * thermometer is near or its readings do not come: then not [isMeasured]. [ofModel]: what the model has for an hour that has passed.
 */
class ChartHour(
    val time: Instant,
    val happened: HourValues?,
    val isMeasured: Boolean,
    val ofModel: HourValues?,
    val before: HourValues?,
    val forecast: HourValues?
) {
    /** The value that was measured, or for the coming hours the one that is forecast. */
    fun value(measure: Measure): Double? = happened?.of(measure) ?: forecast?.of(measure)

    val measuredPrecipitation: Double? get() = happened?.precipitationMm?.takeIf { isMeasured }

    /** Rain and snow that no station measured in an hour that has passed, by the model: it is always named as that. */
    val modelPrecipitation: Double?
        get() = if (forecast == null && measuredPrecipitation == null) ofModel?.precipitationMm ?: happened?.precipitationMm else null
}

fun HourValues.of(measure: Measure): Double? = when (measure) {
    Measure.TEMPERATURE -> temperature
    Measure.PRECIPITATION -> precipitationMm
    Measure.WIND -> windKmh
}

/** [hours] are one hour apart; [isComplete] when no part is still on its way. In the charts the first begins the day two days before today at the place. */
class HoursTable(val place: ChartPlace, val now: Instant, val hours: List<ChartHour>, val isComplete: Boolean = true) {

    val start: Instant = hours.first().time
    val today: LocalDate = now.atZone(place.zone).toLocalDate()

    /** Where a moment is, in hours from [start]. */
    fun positionOf(moment: Instant): Float = Duration.between(start, moment).toMillis() / MILLIS_AN_HOUR

    fun dateOf(hour: ChartHour): LocalDate = hour.time.atZone(place.zone).toLocalDate()

    /** The dates of the table with the position at which each begins, and at the end that of the day after. */
    val dayStarts: List<Pair<LocalDate, Float>> = generateSequence(dateOf(hours.first())) { it.plusDays(1) }
        .map { it to positionOf(it.atStartOfDay(place.zone).toInstant()) }
        .takeWhile { it.second <= hours.size }
        .toList()

    /** Whether an hour is without its temperature that a thermometer should have by now. */
    val lacksReadings: Boolean get() = hours.any { it.time <= now - READINGS_ARE_LATE && (!it.isMeasured || it.happened?.temperature == null) }

    companion object {
        const val DAYS_BACK = 2L
        private const val MILLIS_AN_HOUR = 3_600_000f

        /** Readings are up to this late: the hours between the last one and now are the model's, shown as forecast. */
        private val READINGS_ARE_LATE: Duration = Duration.ofHours(3)

        /**
         * Each part is null until it is there; the hours of the others stand without it. An hour that passed without a reading is a gap,
         * but where the readings are late or have failed, or where there is no thermometer at all: there it is the model's.
         */
        fun of(
            place: ChartPlace,
            now: Instant,
            past: ChartPart<PastHours>?,
            before: List<HourValues>?,
            series: ModelSeries?,
            isComplete: Boolean = true
        ): HoursTable {
            val today = now.atZone(place.zone).toLocalDate()
            val start = today.minusDays(DAYS_BACK).atStartOfDay(place.zone).toInstant()
            val endOfToday = today.plusDays(1).atStartOfDay(place.zone).toInstant()
            val end = maxOf(endOfToday, series?.hours?.lastOrNull()?.time?.plus(1, ChronoUnit.HOURS) ?: endOfToday)

            val readings = past.valueOrNull()
            val measured = readings?.hours.orEmpty().associateBy { it.time }
            val isWithoutReadings = past == ChartPart.NotAvailable || past == ChartPart.Failed
            val ofBefore = before.orEmpty().associateBy { it.time }
            val ofModel = series?.hours.orEmpty().associateBy { it.time }
            val lastRead = readings?.hours?.lastOrNull { it.temperature != null }?.time
            val firstForecast = maxOf(now - READINGS_ARE_LATE, lastRead ?: now)

            val hours = generateSequence(start) { it.plus(1, ChronoUnit.HOURS) }.takeWhile { it < end }.map { time ->
                val isForecast = time > firstForecast
                val values = ofModel[time]
                val reading = measured[time]
                val isOfModel = reading == null && !isForecast &&
                    (isWithoutReadings || time.atZone(place.zone).toLocalDate() in readings?.missing.orEmpty())
                ChartHour(time, reading ?: values.takeIf { isOfModel }, !isOfModel, values.takeUnless { isForecast }, ofBefore[time].takeIf { time <= now }, values.takeIf { isForecast })
            }.toList()
            return HoursTable(place, now, hours, isComplete)
        }
    }
}
