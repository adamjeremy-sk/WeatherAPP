// Says what the hours chart is made of: the key to its lines, where the values are from, and what failed.
package com.weatherapp.libre.charts.screen

import android.content.Context
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.PastHours
import com.weatherapp.libre.charts.screen.ChartWords.Companion.shortName
import com.weatherapp.libre.charts.valueOrNull

class HoursNotes(
    private val context: Context,
    private val parts: ChartsParts,
    private val table: HoursTable,
    private val words: ChartWords,
    /** The model that was asked; an ensemble is shown as the model that stands for it. */
    private val chosen: ForecastModel
) {
    private val model = parts.series.valueOrNull()?.model ?: chosen

    private val past: ChartPart<PastHours>? = seenAs(parts.hours, table.lacksReadings)
    private val source = past.valueOrNull()?.source

    private fun text(id: Int, vararg values: Any) = context.getString(id, *values)
    private fun entry(sample: Sample, text: String) = FootWord(text, sample = sample)

    private fun hasPastRainOf(value: (ChartHour) -> Double?) = table.hours.any { it.forecast == null && value(it) != null }

    /** Only what is there. */
    fun key(measure: Measure): List<FootWord> {
        val isRain = measure == Measure.PRECIPITATION
        val entries = mutableListOf<FootWord>()
        if (isRain) {
            if (hasPastRainOf { it.measuredPrecipitation }) entries += entry(Sample.RAIN, text(R.string.chart_key_happened))
        } else {
            if (source != null) entries += entry(Sample.HAPPENED, text(R.string.chart_key_happened))
            if (table.hours.any { !it.isMeasured && it.happened?.of(measure) != null }) {
                entries += entry(Sample.HAPPENED_OF_MODEL, text(R.string.chart_key_of_model, shortName(model)))
            }
        }
        if (isRain && hasPastRainOf { it.modelPrecipitation }) entries += entry(Sample.RAIN_OF_MODEL, text(R.string.chart_key_of_model, shortName(model)))
        if (parts.before.valueOrNull() != null) entries += entry(Sample.BEFORE, text(R.string.chart_key_before))
        if (parts.series.valueOrNull() != null) {
            entries += entry(if (isRain) Sample.RAIN_OF_MODEL else Sample.FORECAST, text(R.string.chart_part_forecast))
        }
        if (measure == Measure.WIND && table.hours.any { (it.happened ?: it.forecast)?.gustKmh != null }) entries += entry(Sample.GUSTS, text(R.string.chart_key_gusts))
        return entries
    }

    /** Which thermometer, or that there is none; what the station does not measure; and who the data are from. */
    fun about(measure: Measure): List<AboutSection> {
        val hasForecast = parts.series.valueOrNull() != null || parts.before.valueOrNull() != null
        val fromAirports = past.valueOrNull()?.fromAirports.orEmpty()
        val measured = table.hours.filter { it.isMeasured && it.happened != null }
        val services = listOfNotNull(
            R.string.source_name_airports.takeIf { measured.any { it.time in fromAirports } },
            R.string.source_name_eccc.takeIf { measured.any { it.time !in fromAirports } }
        )
        return listOfNotNull(
            sectionOf(
                context, R.string.chart_info_values,
                source?.let { text(R.string.chart_station, it.stationName, words.distance(it.distanceKm)) },
                text(R.string.chart_no_station, shortName(model)).takeIf { past == ChartPart.NotAvailable && parts.series.valueOrNull() != null },
                text(R.string.chart_rain_not_measured, shortName(model))
                    .takeIf { measure == Measure.PRECIPITATION && source != null && hasPastRainOf { it.modelPrecipitation } },
                text(R.string.chart_no_record, shortName(chosen)).takeIf { parts.before == ChartPart.NotAvailable }
            ),
            servicesOf(context, services, shortName(model).takeIf { hasForecast })
        )
    }

    /** "Actual" is a thermometer's word: not before it is known that there is one. */
    private fun pastName() = if (source != null) R.string.chart_key_happened else R.string.chart_part_past

    /** What is not there or not new, in a few words for each state: failed, not whole, or stored at the same time. */
    fun troubles(): Troubles = troublesOf(
        context, words, listOf(past to pastName(), parts.before to R.string.chart_key_before, parts.series to R.string.chart_part_forecast)
    )
}
