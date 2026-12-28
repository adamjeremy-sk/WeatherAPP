// Writes the values, days and hours of the charts in the user's units and language, and what one hour was and was to be.
package com.weatherapp.libre.charts.screen

import android.content.Context
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.R
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.UnitUtils
import com.weatherapp.libre.charts.HourValues
import com.weatherapp.libre.hourFormatter
import com.weatherapp.libre.timeFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/** A part of a sentence about an hour or a day; the [isStrong] ones say the most, the [isExtra] ones can be left out where there is no room. */
class Word(val text: String, val isStrong: Boolean = false, val isExtra: Boolean = false)

class ChartWords(private val context: Context, private val units: UnitSystem, private val zone: ZoneId, private val today: LocalDate) {

    private val hours = hourFormatter(context)
    private val times = timeFormatter(context)
    private val dates = DateTimeFormatter.ofPattern(context.getString(R.string.date_pattern_short), Locale.getDefault())

    private fun text(id: Int, vararg values: Any) = context.getString(id, *values)

    private fun number(value: Double, decimals: Int): String = String.format(Locale.getDefault(), "%.${decimals}f", value).let {
        // "-0" is no number
        if (it.any { digit -> digit.isDigit() && Character.digit(digit, 10) > 0 }) it else it.removePrefix("-")
    }

    // Values

    fun inUnits(measure: Measure, value: Double): Double = when (measure) {
        Measure.TEMPERATURE -> UnitUtils.temperatureInUnit(value, units)
        Measure.PRECIPITATION -> UnitUtils.precipitationInUnit(value, units)
        Measure.WIND -> UnitUtils.speedInUnit(value, units)
    }

    /** The least height of the scale: a drizzle does not fill the chart. */
    fun leastRange(measure: Measure): Double = when (measure) {
        Measure.TEMPERATURE -> 5.0
        Measure.PRECIPITATION -> if (units == UnitSystem.US_CUSTOMARY) 0.05 else 1.0
        Measure.WIND -> 10.0
    }

    /** At a line of the scale. */
    fun onAxis(measure: Measure, value: Double, step: Double): String {
        val decimals = if (step >= 1) 0 else if (step >= 0.1) 1 else 2
        return number(value, decimals) + if (measure == Measure.TEMPERATURE) "°" else ""
    }

    /** The unit above the scale; degrees have their sign at each number. */
    fun unit(measure: Measure): String = if (measure == Measure.TEMPERATURE) "" else text(unitText(measure), "").trim()

    /** On the chart, beside its point: without a unit. A thermometer that reads whole degrees is not given a decimal. */
    fun onChart(measure: Measure, value: Double, isWhole: Boolean): String = when (measure) {
        Measure.TEMPERATURE -> number(inUnits(measure, value), if (isWhole) 0 else 1) + "°"
        Measure.PRECIPITATION -> number(inUnits(measure, value), if (units == UnitSystem.US_CUSTOMARY) 2 else 1)
        Measure.WIND -> number(inUnits(measure, value), 0)
    }

    /** The text of the app that has the number in it knows whether a space belongs between; it does not part them at the end of a line. */
    private fun withUnit(measure: Measure, number: String): String = text(unitText(measure), number).unbroken()

    private fun unitText(measure: Measure): Int {
        val isAmerican = units == UnitSystem.US_CUSTOMARY
        return if (measure == Measure.WIND) (if (isAmerican) R.string.speed_mph else R.string.speed_kmh)
        else (if (isAmerican) R.string.precipitation_in else R.string.precipitation_mm)
    }

    private fun withUnit(measure: Measure, values: HourValues): String? {
        val value = values.of(measure) ?: return null
        return when (measure) {
            Measure.TEMPERATURE -> temperature(value, values.isWholeDegrees)
            Measure.PRECIPITATION -> UnitUtils.formatPrecipitation(context, value, units)
            Measure.WIND -> UnitUtils.formatWindSpeed(context, value, units, values.windDirection)
        }
    }

    private fun temperature(celsius: Double, isWhole: Boolean): String =
        if (isWhole) UnitUtils.formatTemp(context, celsius, units) else UnitUtils.formatTempPrecise(context, celsius, units)

    fun distance(km: Double): String = UnitUtils.formatVisibility(context, km * 1000, units)

    // Days and hours

    private fun nameOf(date: LocalDate): String? = when (date) {
        today.minusDays(1) -> text(R.string.chart_yesterday)
        today -> text(R.string.label_today)
        today.plusDays(1) -> text(R.string.option_tomorrow)
        else -> null
    }

    /** "Yesterday, Sat, Dec 26", and the date alone for the other days. */
    fun day(date: LocalDate): String = nameOf(date)?.let { text(R.string.chart_name_and_date, it, date.format(dates)) } ?: date.format(dates)

    /** "Yesterday", or where there is no such name "Tue, Dec 29". */
    fun shortDay(date: LocalDate): String = nameOf(date) ?: date.format(dates)

    private val months = DateTimeFormatter.ofPattern(context.getString(R.string.date_pattern_month_year), Locale.getDefault())

    /** "December 2026", standing alone. */
    fun month(date: LocalDate): String = date.format(months).replaceFirstChar { it.titlecase(Locale.getDefault()) }

    /** "December". */
    fun monthAlone(date: LocalDate): String =
        date.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) }

    fun hourOnAxis(hour: ChartHour): String = hour.time.atZone(zone).format(hours)

    /** "Yesterday, 3:00 PM", at the place. */
    fun dayAndTime(moment: Instant): String {
        val time = moment.atZone(zone)
        return text(R.string.chart_name_and_date, shortDay(time.toLocalDate()), time.format(times))
    }

    // An hour in words

    /** What the hour was, what was forecast for it and how far that was off; or what is forecast. */
    fun about(hour: ChartHour, measure: Measure): List<Word> {
        val was = hour.happened?.takeIf { measure != Measure.PRECIPITATION || hour.isMeasured }?.let { withUnit(measure, it) }
        val modelPrecipitation = hour.modelPrecipitation?.takeIf { measure == Measure.PRECIPITATION }
        val words = mutableListOf<Word>()
        when {
            was != null -> words += Word(text(if (hour.isMeasured) R.string.chart_it_was else R.string.chart_model_says, was))
            modelPrecipitation != null -> words += Word(text(R.string.chart_model_says, UnitUtils.formatPrecipitation(context, modelPrecipitation, units)))
            hour.forecast != null -> withUnit(measure, hour.forecast)?.let { words += Word(text(R.string.chart_forecast, it)) }
        }
        val source = if (was != null) hour.happened else if (modelPrecipitation != null) hour.ofModel ?: hour.happened else hour.forecast
        if (words.isNotEmpty()) words += extras(measure, source, isToCome = hour.forecast != null) else words += Word(text(R.string.chart_no_value))
        hour.before?.let { withUnit(measure, it) }?.let { before ->
            words += Word(text(R.string.chart_forecast_before, before))
            difference(measure, hour)?.let { words += Word(it, isStrong = true) }
        }
        return words
    }

    private fun extras(measure: Measure, values: HourValues?, isToCome: Boolean): List<Word> = when (measure) {
        Measure.TEMPERATURE -> emptyList()
        Measure.WIND -> listOfNotNull(
            values?.let { UnitUtils.formatWindGusts(context, it.windKmh, it.gustKmh, units) }?.let { Word(text(R.string.gusts_secondary_format, it)) }
        )
        Measure.PRECIPITATION -> listOfNotNull(values?.precipitationProbability?.takeIf { isToCome }?.let { Word(text(R.string.chart_chance, it.toInt())) })
    }

    /** Null where nothing was measured: a model is not held against itself. */
    private fun difference(measure: Measure, hour: ChartHour): String? {
        val was = hour.happened?.of(measure)?.takeIf { hour.isMeasured } ?: return null
        val before = hour.before?.of(measure) ?: return null
        val decimals = when (measure) {
            Measure.TEMPERATURE -> if (hour.happened.isWholeDegrees) 0 else 1
            Measure.PRECIPITATION -> if (units == UnitSystem.US_CUSTOMARY) 2 else 1
            Measure.WIND -> 0
        }
        val tenths = Math.pow(10.0, decimals.toDouble())
        // As shown: the two numbers above it are rounded, and so is what is between them
        val between = round((inUnits(measure, was) - inUnits(measure, before)) * tenths) / tenths
        if (between == 0.0) return text(R.string.chart_as_forecast)
        val amount = number(abs(between), decimals)
        return when (measure) {
            Measure.TEMPERATURE -> text(if (between > 0) R.string.chart_warmer else R.string.chart_colder, "$amount°")
            Measure.PRECIPITATION -> text(if (between > 0) R.string.chart_more_rain else R.string.chart_less_rain, withUnit(measure, amount))
            Measure.WIND -> text(if (between > 0) R.string.chart_more_wind else R.string.chart_less_wind, withUnit(measure, amount))
        }
    }

    /** What a screen reader says of the chart: the range of yesterday, today and tomorrow. */
    fun summary(table: HoursTable, measure: Measure): String {
        val byDate = table.hours.groupBy(table::dateOf)
        return (-1L..1L).map(today::plusDays).mapNotNull { date ->
            val hours = byDate[date].orEmpty()
            val values = hours.mapNotNull { if (measure == Measure.PRECIPITATION) it.value(measure) ?: it.modelPrecipitation else it.value(measure) }
            if (values.isEmpty()) return@mapNotNull null
            when (measure) {
                Measure.TEMPERATURE -> text(R.string.chart_day_range, shortDay(date), temperature(values.min(), true), temperature(values.max(), true))
                Measure.WIND -> text(R.string.chart_day_up_to, shortDay(date), UnitUtils.formatWindSpeed(context, values.max(), units))
                Measure.PRECIPITATION ->
                    if (values.sum() > 0) text(R.string.chart_day_total, shortDay(date), UnitUtils.formatPrecipitation(context, values.sum(), units))
                    else text(R.string.chart_day_dry, shortDay(date))
            }
        }.joinToString(". ")
    }

    companion object {
        private const val NO_BREAK_SPACE = '\u00A0'

        /** A number and its unit stay on one line. */
        fun String.unbroken(): String = replace(' ', NO_BREAK_SPACE)

        /** "CMA-GFS": the short names of the models are the same in every language. */
        fun shortName(model: ForecastModel): String = model.idKey.replace('_', '-')
    }
}
