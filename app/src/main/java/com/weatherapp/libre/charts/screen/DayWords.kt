// What one day was or is to be, held against the 30-year averages and the records, in words.
package com.weatherapp.libre.charts.screen

import android.content.Context
import com.weatherapp.libre.R
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.UnitUtils
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.NormalRange
import com.weatherapp.libre.charts.PastSource
import com.weatherapp.libre.charts.RangeBasis
import com.weatherapp.libre.charts.RecordSource
import com.weatherapp.libre.charts.Records
import com.weatherapp.libre.charts.screen.ChartWords.Companion.unbroken
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/** [units] and [words] as the user has them. */
class DayWords(private val context: Context, private val units: UnitSystem, private val words: ChartWords, private val range: NormalRange?, private val records: Records?) {

    private fun text(id: Int, vararg values: Any) = context.getString(id, *values)
    private fun degrees(celsius: Double) = UnitUtils.formatTempPrecise(context, celsius, units)

    fun about(day: ChartDay, measure: Measure): List<Word> = when (measure) {
        Measure.TEMPERATURE -> temperature(day)
        Measure.PRECIPITATION -> day.precipitationMm?.let { listOfNotNull(Word(named(day.origin(measure), amount(it))), snow(day.snowCm)) } ?: noValue()
        Measure.WIND -> day.windKmh?.let { wind ->
            val gusts = UnitUtils.formatWindGusts(context, wind, day.gustKmh, units)?.let { Word(text(R.string.gusts_secondary_format, it)) }
            listOfNotNull(Word(named(day.origin(measure), text(R.string.chart_up_to, UnitUtils.formatWindSpeed(context, wind, units)))), gusts)
        } ?: noValue()
    }

    private fun noValue() = listOf(Word(text(R.string.chart_no_value_day)))
    private fun amount(mm: Double) = UnitUtils.formatPrecipitation(context, mm, units)

    /** "Actual" is a thermometer's word. */
    private fun named(origin: Origin, value: String): String = when (origin) {
        Origin.MEASURED, Origin.FROM_HOURS -> text(R.string.chart_it_was, value)
        Origin.OF_MODEL -> text(R.string.chart_model_says, value)
        Origin.FORECAST -> text(R.string.chart_forecast, value)
    }

    private fun snow(cm: Double?): Word? {
        if (cm == null || cm <= 0) return null
        val isAmerican = units == UnitSystem.US_CUSTOMARY
        val amount = String.format(Locale.getDefault(), "%.1f", if (isAmerican) cm / CM_PER_INCH else cm)
        return Word(text(R.string.chart_snow, text(if (isAmerican) R.string.precipitation_in else R.string.snow_cm, amount).unbroken()))
    }

    private fun highAndLow(high: Double, low: Double, format: (Double) -> String = ::degrees) = text(R.string.chart_high_and_low, format(high), format(low))

    private fun temperature(day: ChartDay): List<Word> {
        val high = day.high
        val low = day.low
        val list = if (high == null || low == null) noValue().toMutableList() else mutableListOf(Word(named(day.origin, highAndLow(high, low))))
        if (day.origin == Origin.FROM_HOURS) list += Word(text(R.string.chart_from_hours))
        day.fromNormal?.let { list += Word(fromNormal(it), isStrong = true) }
        day.normal?.let { list += Word(text(normalName(), highAndLow(it.meanMax, it.meanMin)), isExtra = true) }
        val source = records?.source ?: return list
        // Extremes that were moved with the range were read by no thermometer
        val isMoved = (source as? RecordSource.ThirtyYears)?.isMoved == true
        fun value(celsius: Double) = if (isMoved) text(R.string.chart_about, UnitUtils.formatTemp(context, celsius, units)) else degrees(celsius)
        val (highest, lowest) = if (source is RecordSource.ThirtyYears) R.string.chart_warmest to R.string.chart_coldest else R.string.chart_record_high to R.string.chart_record_low
        day.record?.run {
            if (this.high != null && highYear != null) list += Word(text(highest, value(this.high), highYear.toString()), isExtra = true)
            if (this.low != null && lowYear != null) list += Word(text(lowest, value(this.low), lowYear.toString()), isExtra = true)
        }
        return list
    }

    private fun normalName() = when (range?.basis) {
        RangeBasis.Estimate -> R.string.chart_normal_estimate
        RangeBasis.NotAdjusted -> R.string.chart_normal_not_adjusted
        else -> R.string.chart_normal
    }

    /** "2.3° warmer than average", or "About average" where the shown number would be 0. */
    fun fromNormal(celsius: Double): String {
        val shown = round(inUnits(celsius) * 10) / 10
        if (shown == 0.0) return text(R.string.chart_as_normal)
        return text(if (shown > 0) R.string.chart_warmer_than_normal else R.string.chart_colder_than_normal, tenths(abs(shown)))
    }

    /** A difference of temperatures, which has no zero to be moved. */
    private fun inUnits(difference: Double) = if (units == UnitSystem.US_CUSTOMARY) difference * 9 / 5 else difference

    private fun tenths(value: Double) = String.format(Locale.getDefault(), "%.1f°", value)

    /** How far off a forecast was. */
    fun error(celsius: Double) = tenths(inUnits(celsius))

    fun averages(high: Double, low: Double) = text(R.string.chart_average, highAndLow(high, low))

    // Where it is from

    /** The station of the days, or that there is none. */
    fun station(source: PastSource?): String? = when (source) {
        is PastSource.Thermometer -> text(R.string.chart_station, source.stationName, words.distance(source.distanceKm))
        is PastSource.ModelAnalysis -> text(R.string.chart_no_station_days, ChartWords.shortName(source.model))
        null -> null
    }

    /** What the 30-year averages are made of and can be held against, whose the records are, and [more]; also while they are on their way. */
    fun normals(part: ChartPart<NormalRange>?, vararg more: String?): AboutSection? = sectionOf(
        context, R.string.chart_part_normal,
        when (part) {
            null, is ChartPart.Coming -> text(R.string.chart_range_loading)
            ChartPart.NotAvailable -> text(R.string.chart_range_tomorrow)
            else -> null
        },
        when (val basis = range?.basis) {
            is RangeBasis.Adjusted -> text(R.string.chart_basis_adjusted, basis.stationName)
            is RangeBasis.Official -> text(R.string.chart_basis_official, basis.stationName)
            RangeBasis.NotAdjusted -> text(R.string.chart_basis_not_adjusted)
            RangeBasis.Estimate -> text(R.string.chart_basis_estimate)
            null -> null
        },
        when (val source = records?.source) {
            is RecordSource.Area -> text(R.string.chart_records_of, if (Locale.getDefault().language == Locale.FRENCH.language) source.frenchName else source.name)
            is RecordSource.Station -> text(R.string.chart_records_of, source.name)
            is RecordSource.ThirtyYears, null -> null
        },
        *more
    )

    /** A picked day with all that is known of it: under the chart there is not always room. */
    fun allOf(day: ChartDay, measure: Measure) = AboutSection(words.day(day.date), about(day, measure).map { it.text })

    /** The day and what it was, for the line under a chart. */
    fun footOf(day: ChartDay, measure: Measure): List<FootWord> =
        listOf(FootWord(words.day(day.date), isStrong = true)) + about(day, measure).map { FootWord(it.text, it.isStrong, isExtra = it.isExtra) }

    private companion object {
        const val CM_PER_INCH = 2.54
    }
}
