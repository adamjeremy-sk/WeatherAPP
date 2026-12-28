// Says what the hours chart is made of: the key to its lines, where the values are from, and what is still on its way or failed.
package com.weatherapp.libre.charts.screen

import android.content.Context
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.PastSource
import com.weatherapp.libre.charts.screen.ChartWords.Companion.shortName

class HoursNotes(
    private val context: Context,
    private val parts: ChartsParts,
    private val table: HoursTable,
    private val words: ChartWords,
    /** The model that was asked; an ensemble is shown as the model that stands for it. */
    private val chosen: ForecastModel
) {
    private val model = parts.series.valueOrNull()?.model ?: chosen
    private val source = parts.happened.valueOrNull()?.source

    private fun text(id: Int, vararg values: Any) = context.getString(id, *values)
    private fun entry(sample: Sample, text: String) = FootWord(text, sample = sample)

    private fun hasPastRainOf(value: (ChartHour) -> Double?) = table.hours.any { it.forecast == null && value(it) != null }

    /** Only what is there. */
    fun key(measure: Measure): List<FootWord> {
        val isRain = measure == Measure.PRECIPITATION
        val entries = mutableListOf<FootWord>()
        when {
            !isRain && source is PastSource.ModelAnalysis -> entries += entry(Sample.HAPPENED, text(R.string.chart_key_of_model, shortName(source.model)))
            !isRain && source != null -> entries += entry(Sample.HAPPENED, text(R.string.chart_key_happened))
            isRain && hasPastRainOf { it.measuredPrecipitation } -> entries += entry(Sample.RAIN, text(R.string.chart_key_happened))
        }
        if (isRain && hasPastRainOf { it.modelPrecipitation }) entries += entry(Sample.RAIN_OF_MODEL, text(R.string.chart_key_of_model, shortName(model)))
        if (parts.before.valueOrNull() != null) entries += entry(Sample.BEFORE, text(R.string.chart_key_before))
        if (parts.series.valueOrNull() != null) {
            entries += entry(if (isRain) Sample.RAIN_OF_MODEL else Sample.FORECAST, text(R.string.chart_part_forecast))
        }
        if (measure == Measure.WIND && table.hours.any { (it.happened ?: it.forecast)?.gustKmh != null }) entries += entry(Sample.GUSTS, text(R.string.chart_key_gusts))
        return entries
    }

    /** Which thermometer, or that there is none; what the station does not measure; who the data are from; and the model of the forecast. */
    fun sources(measure: Measure): List<String> {
        val happened = parts.happened.valueOrNull()
        val lines = mutableListOf<String>()
        when (source) {
            is PastSource.Thermometer -> lines += text(R.string.chart_station, source.stationName, words.distance(source.distanceKm))
            is PastSource.ModelAnalysis -> lines += text(R.string.chart_no_station, shortName(source.model))
            null -> Unit
        }
        if (measure == Measure.PRECIPITATION && source is PastSource.Thermometer && hasPastRainOf { it.modelPrecipitation }) {
            lines += text(R.string.chart_rain_not_measured, shortName(model))
        }
        if (parts.before == ChartPart.NotAvailable) lines += text(R.string.chart_no_record, shortName(chosen))
        val hasForecast = parts.series.valueOrNull() != null || parts.before.valueOrNull() != null
        val services = listOfNotNull(
            R.string.source_name_airports.takeIf { source is PastSource.Thermometer },
            R.string.source_name_eccc.takeIf { happened?.climate != null },
            R.string.source_name_open_meteo.takeIf { source is PastSource.ModelAnalysis && !hasForecast }
        )
        if (services.isNotEmpty()) lines += text(R.string.chart_data_of, services.joinToString(", ") { text(it) })
        if (hasForecast) lines += text(R.string.chart_forecast_of, shortName(model), text(R.string.source_name_open_meteo))
        return lines
    }

    /** "Actual" is a thermometer's word: not before it is known that there is one. */
    private fun pastName() = if (source is PastSource.Thermometer) R.string.chart_key_happened else R.string.chart_part_past

    /** What is not there or not new, in one line for each state: on its way, failed, or stored at the same time. */
    fun troubles(): List<String> = troublesOf(
        context, words, listOf(parts.happened to pastName(), parts.before to R.string.chart_key_before, parts.series to R.string.chart_part_forecast)
    )
}
