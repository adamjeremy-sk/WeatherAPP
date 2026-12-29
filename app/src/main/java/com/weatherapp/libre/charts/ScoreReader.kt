// Works out how far off the forecasts of the day before were here, as soon as the readings and the four forecasts allow it.
package com.weatherapp.libre.charts

import com.weatherapp.libre.ForecastModel
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

private val SCORED = listOf(ForecastModel.GEM, ForecastModel.GFS, ForecastModel.ECMWF, ForecastModel.CMA_GFS)

/** What [model] forecast a day ahead: what is [stored] of it, failed where nothing is; [isRequest]: that is not all, so it takes a request to [ask]. */
internal class ForecastAsked(
    val model: ForecastModel,
    val isRequest: Boolean,
    val stored: ChartPart<List<HourValues>>,
    val ask: suspend () -> ChartPart<List<HourValues>>
)

internal class ScoreReader(
    private val store: ChartStore,
    private val hours: PastHoursReader,
    private val line: OpenMeteoLine,
    private val now: () -> Instant
) {
    /**
     * The score of [days] days, and that of the last [week] of them as soon as it can be told. Only against a thermometer: by its own
     * values a model would grade itself. [forecast] says of a model what is stored and how it is asked.
     */
    fun read(place: ChartPlace, week: List<LocalDate>, days: List<LocalDate>, steps: Steps, forecast: suspend (ForecastModel) -> ForecastAsked): Flow<ChartPart<Scores>> = channelFlow {
        val stepsOfHours = steps.another()
        val score = RunningScore(place, week, days, this)
        coroutineScope {
            launch { hours.read(place, days, stepsOfHours).collect { score.tell(it) } }
            line.expecting {
                val asked = if (hours.isThereAny(place)) SCORED.map { forecast(it) } else emptyList()
                asked.forEach { score.tell(it.model, it.stored) }
                val requests = asked.filter { it.isRequest }
                steps.plan(requests.size)
                coroutineScope {
                    for (request in requests) launch {
                        val answer = request.ask()
                        score.tell(request.model, if (answer == ChartPart.Failed) request.stored else answer)
                        steps.done()
                    }
                }
            }
        }
        score.end()
    }

    private inner class RunningScore(private val place: ChartPlace, private val week: List<LocalDate>, private val days: List<LocalDate>, private val channel: ProducerScope<ChartPart<Scores>>) {
        private var past: ChartPart<PastHours>? = null
        private val forecasts = mutableMapOf<ForecastModel, ChartPart<List<HourValues>>>()
        private val today = now().atZone(place.zone).toLocalDate()

        suspend fun tell(hours: ChartPart<PastHours>) {
            past = hours
            tellSoFar()
        }

        suspend fun tell(model: ForecastModel, forecast: ChartPart<List<HourValues>>) {
            forecasts[model] = forecast
            tellSoFar()
        }

        private suspend fun tellSoFar() {
            val scores = scores()?.takeIf { it.week != null || it.month != null }
            channel.send(ChartPart.Coming(scores))
        }

        private fun List<HourValues>.temperatures(): Map<Instant, Double> = mapNotNull { hour -> hour.temperature?.let { hour.time to it } }.toMap()

        private fun scores(): Scores? {
            val measured = past.valueOrNull() ?: return null
            val station = measured.source ?: return null
            val series = SCORED.associateWith { (forecasts[it].valueOrNull() ?: return null).temperatures() }
            val observed = measured.hours.temperatures()
            fun score(dates: List<LocalDate>) = forecastScore(
                observed, series, dates.first().atStartOfDay(place.zone).toInstant(), today.atStartOfDay(place.zone).toInstant(), dates.size
            )
            return Scores(
                station, score(week), score(days),
                hasAirports = measured.fromAirports.isNotEmpty(), isOnlyAirports = measured.hours.all { it.time in measured.fromAirports }
            )
        }

        suspend fun end() {
            val past = past
            val parts = SCORED.map { forecasts[it] } + past
            val scores = scores()
            val old = parts.filterIsInstance<ChartPart.Stored<*>>()
            val hasFailed = past.hasFailed || old.isNotEmpty()
            val result = when {
                past == ChartPart.NotAvailable -> ChartPart.NotAvailable
                scores == null -> ChartPart.Failed
                // What a failed service has would not change much where both could be worked out all the same
                old.isEmpty() -> ChartPart.Loaded(scores, isIncomplete = hasFailed && (scores.week == null || scores.month == null))
                else -> ChartPart.Stored(scores, old.minOf { it.asOf })
            }
            if (!hasFailed && scores != null) ClosestForecast.keep(store, place, today, scores.week)
            channel.send(result)
        }
    }
}
