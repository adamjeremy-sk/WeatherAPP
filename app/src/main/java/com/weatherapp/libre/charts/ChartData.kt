// What the charts draw: plain values in metric units, where they are from, and whether they arrived.
package com.weatherapp.libre.charts

import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.WeatherResponse
import com.weatherapp.libre.placeZone
import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.time.ZoneId

/** A place as the charts see it. [elevation] and [zone] come from the forecast that the app holds for it. */
data class ChartPlace(
    val latitude: Double,
    val longitude: Double,
    val countryCode: String?,
    val elevation: Double?,
    val zone: ZoneId
) {
    val isCanadian: Boolean get() = countryCode.equals("CA", ignoreCase = true)

    /** The United States and its territories. */
    val isAmerican: Boolean get() = countryCode?.uppercase() in AMERICAN_CODES

    companion object {
        internal val AMERICAN_CODES = setOf("US", "PR", "GU", "VI", "AS", "MP")

        fun of(location: LocationItem, forecast: WeatherResponse) =
            ChartPlace(location.latitude, location.longitude, location.countryCode, forecast.elevation, forecast.placeZone())
    }
}

/** The model whose hours and days are shown for this one: the ensemble has none of its own, GFS serves for it. */
val ForecastModel.withDays: ForecastModel get() = if (isEnsemble) ForecastModel.GFS else this

/** The values of an hour; null is "not known", never 0. Precipitation is that of the hour before [time]. */
data class HourValues(
    val time: Instant,
    val temperature: Double? = null,
    val precipitationMm: Double? = null,
    val rainMm: Double? = null,
    val snowCm: Double? = null,
    val precipitationProbability: Double? = null,
    val windKmh: Double? = null,
    val gustKmh: Double? = null,
    val windDirection: Double? = null,
    /** The temperature was reported in whole degrees, so it is not to be written with a decimal. */
    val isWholeDegrees: Boolean = false
)

data class DayValues(
    val date: LocalDate,
    val temperatureMax: Double? = null,
    val temperatureMin: Double? = null,
    val precipitationMm: Double? = null,
    val rainMm: Double? = null,
    val snowCm: Double? = null,
    val windMaxKmh: Double? = null,
    val gustMaxKmh: Double? = null,
    val isWholeDegrees: Boolean = false
)

/** Where values of the past are from. The screen has to say which it is. */
sealed interface PastSource {
    data class Thermometer(val stationName: String, val distanceKm: Double) : PastSource

    /** No thermometer: the newest values of the model itself for the days that have passed. */
    data class ModelAnalysis(val model: ForecastModel) : PastSource
}

/**
 * What thermometers measured in the hours of some days, oldest first. [source] is null while nothing is there. In Canada the hours
 * are Environment Canada's but for those [fromAirports], by their times. [missing]: the days whose requests are late or have
 * failed, so that something else has to stand in for the hours that are not there.
 */
data class PastHours(
    val source: PastSource.Thermometer?,
    val hours: List<HourValues>,
    val fromAirports: Set<Instant> = emptySet(),
    val missing: Set<LocalDate> = emptySet()
)

/** The days that a station's book has of those asked for, oldest first. */
data class PastDays(val source: PastSource.Thermometer, val days: List<DayValues>)

/** The finished days of a month, those that are there, oldest first. [source] is null when there are none. */
data class MonthValues(val month: YearMonth, val days: List<DayValues>, val source: PastSource?)

/** A model's days: 7 that have passed, today and 15 ahead. [model] is the one that was asked, GFS in place of GEFS. */
data class ModelSeries(val model: ForecastModel, val hours: List<HourValues>, val days: List<DayValues>)

/** How far the forecast of the day before was from the thermometer. [meanDifference] is positive when it was warmer. */
data class ModelError(val model: ForecastModel, val meanAbsolute: Double, val meanDifference: Double)

/** [hours] of [possibleHours] were compared. The models in [closest] are too near to each other to name a best one. */
data class Score(
    val days: Int,
    val hours: Int,
    val possibleHours: Int,
    val models: List<ModelError>,
    val closest: Set<ForecastModel>
)

/** A score is null when fewer than three quarters of its hours are there. [hasAirports]: some hours are from the airport service; [isOnlyAirports]: all are. */
data class Scores(val station: PastSource.Thermometer, val week: Score?, val month: Score?, val hasAirports: Boolean, val isOnlyAirports: Boolean)

/**
 * One day of the year. From the archive: means over the 15 days around it and the extremes of the day itself, 1996 to
 * 2025. For a U.S. station the two mean temperatures are its official normals.
 */
data class NormalDay(
    val meanMax: Double,
    val meanMin: Double,
    val meanPrecipitationMm: Double?,
    val warmest: Double,
    val warmestYear: Int,
    val coldest: Double,
    val coldestYear: Int
)

data class NormalRange(val days: Map<MonthDay, NormalDay>, val basis: RangeBasis) {
    /** The extremes were moved with the range: no thermometer read them, so the screen writes "about". */
    val areExtremesMoved: Boolean get() = basis is RangeBasis.Adjusted
}

/** How far the 30-year averages can be held against what happened. The screen has to say it. */
sealed interface RangeBasis {
    /** A Canadian range, moved by the difference between this station and the archive. */
    data class Adjusted(val stationName: String, val distanceKm: Double) : RangeBasis

    /** The official normals of a U.S. station. */
    data class Official(val stationName: String, val distanceKm: Double) : RangeBasis

    /** Canada or the United States without a station to go by: nothing is warmer or colder than it against a thermometer. */
    data object NotAdjusted : RangeBasis

    /** Elsewhere: the model's own past, an estimate. */
    data object Estimate : RangeBasis
}

data class RecordDay(val high: Double?, val highYear: Int?, val low: Double?, val lowYear: Int?)

sealed interface RecordSource {
    /** The official records of an area, from all its years. */
    data class Area(val name: String, val frenchName: String) : RecordSource

    /** All the years of a U.S. station. */
    data class Station(val name: String, val distanceKm: Double) : RecordSource

    /** No official records: the extremes of the averages' years, 1996 to 2025; [isMoved] as in the range. */
    data class ThirtyYears(val isMoved: Boolean) : RecordSource
}

data class Records(val source: RecordSource, val days: Map<MonthDay, RecordDay>)

/** When something slow will be there, reckoned from [since] on. */
data class Expected(val since: Instant, val at: Instant)

/** Each part of the charts arrives or fails alone. */
sealed interface ChartPart<out T> {
    /** On its way: what there is of it so far, if anything. With [isLate] there was no answer in time, so a backup stands in. */
    data class Coming<T>(val value: T?, val isLate: Boolean = false, val end: Expected? = null) : ChartPart<T>

    /** With [isIncomplete] one of several services did not answer, and what it has is missing or old. */
    data class Loaded<T>(val value: T, val isIncomplete: Boolean = false) : ChartPart<T>

    /** What was stored before, as of [asOf]: the service did not answer, or, with [isOnItsWay], has not answered yet. */
    data class Stored<T>(val value: T, val asOf: Instant, val isOnItsWay: Boolean = false) : ChartPart<T>

    /** There is nothing to have: not for this place or model, or not today. */
    data object NotAvailable : ChartPart<Nothing>

    data object Failed : ChartPart<Nothing>
}

/** What a part has to show, also when it is old or not whole. */
fun <T> ChartPart<T>?.valueOrNull(): T? = when (this) {
    is ChartPart.Loaded -> value
    is ChartPart.Stored -> value
    is ChartPart.Coming -> value
    ChartPart.NotAvailable, ChartPart.Failed, null -> null
}

/** Whether a service did not answer, so that it is worth another try. */
val ChartPart<*>?.hasFailed: Boolean
    get() = this == ChartPart.Failed || (this is ChartPart.Stored && !isOnItsWay) || (this is ChartPart.Loaded && isIncomplete)

/** Whether something stands in for what this part does not have: it is late or has failed. */
val ChartPart<*>?.needsBackup: Boolean get() = hasFailed || (this is ChartPart.Coming && isLate)
