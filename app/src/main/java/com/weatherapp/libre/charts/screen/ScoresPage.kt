// The view of the forecasts: how far off the next day's temperature was here, by each model.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.icu.text.ListFormatter
import android.view.View
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.R
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.Score
import com.weatherapp.libre.charts.Scores
import com.weatherapp.libre.charts.screen.ChartWords.Companion.shortName
import com.weatherapp.libre.charts.valueOrNull
import com.weatherapp.libre.databinding.ChartScoresBinding

class ScoresPage(private val context: Context, private val binding: ChartScoresBinding, private val units: UnitSystem) : ChartsPage {

    override val view: View = binding.root
    override val needs = setOf(Part.SCORES)
    override val hasMeasures = false

    private var state: ChartsState? = null

    override suspend fun prepare(state: ChartsState) {
        this.state = state
    }

    private fun text(id: Int, vararg values: Any) = context.getString(id, *values)

    private val scores: Scores? get() = state?.parts?.scores.valueOrNull()

    /** The longer time says more, so the models are in its order, the closest first. */
    private fun models(scores: Scores): List<ForecastModel> = (scores.month ?: scores.week)?.models.orEmpty().sortedBy { it.meanAbsolute }.map { it.model }

    private fun Score?.errorOf(model: ForecastModel): Double? = this?.models?.find { it.model == model }?.meanAbsolute

    override fun show(measure: Measure, words: ChartWords) {
        val scores = scores
        val models = scores?.let(::models).orEmpty()
        binding.chartScores.visibility = if (models.isEmpty()) View.GONE else View.VISIBLE
        val part = state?.parts?.scores
        binding.tvScoresNone.visibility = if (models.isEmpty() && (part == ChartPart.NotAvailable || part is ChartPart.Loaded || part is ChartPart.Stored)) View.VISIBLE else View.GONE
        binding.tvScoresNone.text = text(if (scores == null) R.string.chart_scores_no_station else R.string.chart_scores_too_few)
        if (scores == null || models.isEmpty()) return
        val days = DayWords(context, units, words, range = null, records = null)
        // While the longer time is on its way its place is kept, so that what is there does not move
        val groups = listOf(WEEK to scores.week, MONTH to scores.month).filter { it.second != null || part is ChartPart.Coming }
        val greatest = groups.flatMap { it.second?.models.orEmpty() }.maxOf { it.meanAbsolute }.coerceAtLeast(LEAST_SCALE)
        val rows = models.map { model ->
            val errors = groups.map { it.second.errorOf(model) }
            ScoreRow(
                shortName(model), model == state?.model, FloatArray(errors.size) { i -> errors[i]?.let { (it / greatest).toFloat() } ?: Float.NaN },
                errors.map { it?.let(days::error).orEmpty() }
            )
        }
        binding.chartScores.show(groups.map { text(R.string.chart_last_days, it.first) }, rows)
        binding.chartScores.contentDescription = listOf(binding.tvScoresTitle.text, closest(scores)).joinToString(" ")
    }

    /** Models too near to each other are not told apart: then no one is the best. */
    private fun closest(scores: Scores): String {
        val score = scores.month ?: scores.week ?: return ""
        val names = score.models.sortedBy { it.meanAbsolute }.map { it.model }.filter { it in score.closest }.map(::shortName)
        return if (names.size == 1) text(R.string.chart_scores_closest, names.single(), score.days)
        else text(R.string.chart_scores_equal, ListFormatter.getInstance().format(names), score.days)
    }

    override fun foot(measure: Measure, words: ChartWords): Foot {
        val state = checkNotNull(state)
        val scores = scores
        val isThere = scores != null && models(scores).isNotEmpty()
        val troubles = troublesOf(context, words, listOf(state.parts.scores to R.string.chart_part_scores))
        if (scores == null || !isThere) return Foot(emptyList(), emptyList(), troubles)
        val isCompared = state.model in models(scores)
        val services = listOfNotNull(
            R.string.source_name_airports.takeIf { scores.hasAirports }, R.string.source_name_eccc.takeIf { !scores.isOnlyAirports },
            R.string.source_name_open_meteo)
        val about = listOfNotNull(
            sectionOf(
                context, R.string.chart_info_reading, text(R.string.chart_scores_shorter),
                text(R.string.chart_scores_not_yours, shortName(state.model)).takeIf { !isCompared }
            ),
            sectionOf(
                context, R.string.chart_info_values,
                text(R.string.chart_scores_against, scores.station.stationName, words.distance(scores.station.distanceKm)),
                text(R.string.chart_scores_month_later).takeIf { scores.month == null && state.parts.scores !is ChartPart.Coming }
            ),
            servicesOf(context, services, forecastOf = null)
        )
        val yours = FootWord(text(R.string.chart_scores_yours), sample = Sample.YOURS).takeIf { isCompared }
        return Foot(listOfNotNull(FootWord(closest(scores), isStrong = true), yours), about, troubles)
    }

    override fun rows(measure: Measure, words: ChartWords): ChartRows {
        val scores = scores
        val models = scores?.let(::models).orEmpty()
        val days = DayWords(context, units, words, range = null, records = null)
        return ChartRows(models.size, 0, { shortName(models[it]) }, { row ->
            listOfNotNull(scores?.week, scores?.month).mapNotNull { score ->
                score.errorOf(models[row])?.let { text(R.string.chart_name_and_value, text(R.string.chart_last_days, score.days), days.error(it)) }
            }.joinToString(" • ")
        })
    }

    private companion object {
        /** In degrees: errors that are all tiny do not fill the chart. */
        const val LEAST_SCALE = 1.0

        /** The two times, in days. */
        const val WEEK = 7
        const val MONTH = 30
    }
}
