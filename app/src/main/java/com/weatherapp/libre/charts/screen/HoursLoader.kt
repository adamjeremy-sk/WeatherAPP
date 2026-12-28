// Gets the parts of the hours chart, each for itself, and tells the screen whenever one of them has come or failed.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.ChartsRepository
import com.weatherapp.libre.charts.Happened
import com.weatherapp.libre.charts.HourValues
import com.weatherapp.libre.charts.ModelSeries
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A part is null while it is on its way for the first time. */
data class HoursParts(
    val happened: ChartPart<Happened>? = null,
    val before: ChartPart<List<HourValues>>? = null,
    val series: ChartPart<ModelSeries>? = null
) {
    val all: List<ChartPart<*>?> get() = listOf(happened, before, series)
}

/** What a part has to show, also when it is old. */
fun <T> ChartPart<T>?.valueOrNull(): T? = when (this) {
    is ChartPart.Loaded -> value
    is ChartPart.Stored -> value
    ChartPart.NotAvailable, ChartPart.Failed, null -> null
}

/** Whether the service did not answer, so that it is worth another try. */
val ChartPart<*>?.hasFailed: Boolean get() = this == ChartPart.Failed || this is ChartPart.Stored

class HoursLoader(
    private val scope: CoroutineScope,
    private val charts: ChartsRepository,
    private val place: ChartPlace,
    private val model: ForecastModel,
    private val onChange: (HoursParts) -> Unit
) {
    var parts = HoursParts()
        private set(value) {
            field = value
            onChange(value)
        }
    private var loading: Job? = null

    /** Asks for all parts. What is shown stays until there is something newer; what is stored comes without a request. */
    fun load() {
        loading?.cancel()
        loading = scope.launch {
            launch { charts.model(place, model).let { parts = parts.copy(series = it) } }
            launch { charts.happened(place, model).let { parts = parts.copy(happened = it) } }
            launch { charts.forecastBefore(place, model).let { parts = parts.copy(before = it) } }
        }
    }

    /** Asks again for what failed; until it is there it counts as on its way. */
    fun tryAgain() {
        fun <T> ChartPart<T>?.unlessFailed() = takeUnless { it == ChartPart.Failed }
        parts = parts.run { HoursParts(happened.unlessFailed(), before.unlessFailed(), series.unlessFailed()) }
        load()
    }
}
