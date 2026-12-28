// Gets the parts of the charts, each for itself and only when a view needs it, and tells the screen whenever one has come or failed.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.ChartsRepository
import com.weatherapp.libre.charts.Happened
import com.weatherapp.libre.charts.HourValues
import com.weatherapp.libre.charts.ModelSeries
import com.weatherapp.libre.charts.MonthValues
import com.weatherapp.libre.charts.NormalRange
import com.weatherapp.libre.charts.Records
import com.weatherapp.libre.charts.Scores
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** In the order in which they are asked for. */
enum class Part { SERIES, HAPPENED, BEFORE, RECORDS, RANGE, SCORES }

/** A part is null while it is on its way for the first time, or was not asked for. */
data class ChartsParts(
    val series: ChartPart<ModelSeries>? = null,
    val happened: ChartPart<Happened>? = null,
    val before: ChartPart<List<HourValues>>? = null,
    val records: ChartPart<Records>? = null,
    val range: ChartPart<NormalRange>? = null,
    val scores: ChartPart<Scores>? = null,
    val months: Map<YearMonth, ChartPart<MonthValues>> = emptyMap()
)

/** What a part has to show, also when it is old. */
fun <T> ChartPart<T>?.valueOrNull(): T? = when (this) {
    is ChartPart.Loaded -> value
    is ChartPart.Stored -> value
    ChartPart.NotAvailable, ChartPart.Failed, null -> null
}

/** Whether a service did not answer, so that it is worth another try. */
val ChartPart<*>?.hasFailed: Boolean
    get() = this == ChartPart.Failed || (this is ChartPart.Stored && !isOnItsWay) || (this is ChartPart.Loaded && isIncomplete)

class ChartsLoader(
    private val scope: CoroutineScope,
    private val charts: ChartsRepository,
    private val place: ChartPlace,
    private val model: ForecastModel,
    /** The forecast that the main page shows: it is there before anything is asked. */
    private val inHand: ChartPart.Stored<ModelSeries>,
    private val onChange: () -> Unit
) {
    var parts = ChartsParts(series = inHand.copy(isOnItsWay = true))
        private set(value) {
            field = value
            onChange()
        }

    private val wanted = sortedSetOf<Part>()
    private val jobs = mutableMapOf<Any, Job>()

    /** Asks for those of [needed] that were not asked for yet. */
    fun need(needed: Set<Part>) {
        val new = (needed - wanted).sorted()
        wanted += new
        new.forEach(::ask)
    }

    fun need(month: YearMonth) {
        if (month !in parts.months && jobs[month]?.isActive != true) ask(month)
    }

    /** Asks again for all that was asked for. What is shown stays until there is something newer; what is stored comes without a request. */
    fun reload() {
        for (part in wanted) if (part != Part.RANGE || (jobs[part]?.isActive != true && parts.range !is ChartPart.Loaded)) ask(part)
        parts.months.keys.maxOrNull()?.let(::ask)
    }

    /** Asks again for what failed; until it is there it counts as on its way. */
    fun tryAgain() {
        fun <T> ChartPart<T>?.unlessFailed() = takeUnless { it == ChartPart.Failed }
        val failed = parts.months.filterValues { it.hasFailed }.keys
        parts = parts.run {
            ChartsParts(
                series.unlessFailed(), happened.unlessFailed(), before.unlessFailed(), records.unlessFailed(), range.unlessFailed(), scores.unlessFailed(),
                months.filterValues { it != ChartPart.Failed }
            )
        }
        reload()
        failed.forEach(::ask)
    }

    /** The answer comes first and is put into the [parts] of that moment: others can have come while it was on its way. */
    private fun ask(part: Part): Unit = start(part) {
        when (part) {
            Part.SERIES -> {
                charts.stored { model(place, model) }?.let { if (it.asOf > inHand.asOf && parts.series !is ChartPart.Loaded) parts = parts.copy(series = it) }
                charts.model(place, model).let { parts = parts.copy(series = if (it == ChartPart.Failed) inHand else it) }
            }
            Part.HAPPENED -> {
                charts.stored { happened(place, model) }?.let { if (parts.happened == null) parts = parts.copy(happened = it) }
                charts.happened(place, model).let { parts = parts.copy(happened = it) }
            }
            Part.BEFORE -> {
                charts.stored { forecastBefore(place, model) }?.let { if (parts.before == null) parts = parts.copy(before = it) }
                charts.forecastBefore(place, model).let { parts = parts.copy(before = it) }
            }
            Part.RECORDS -> charts.records(place, ALL_DAYS).let { parts = parts.copy(records = it) }
            Part.SCORES -> charts.scores(place).let { parts = parts.copy(scores = it) }
            Part.RANGE -> {
                // It weighs much for the service: not before the forecast is on the screen
                jobs[Part.SERIES]?.join()
                charts.normalRange(place).let { parts = parts.copy(range = it) }
                // Without official records it is the range that has the extremes
                if (Part.RECORDS in wanted && parts.records.valueOrNull() == null) ask(Part.RECORDS)
            }
        }
    }

    private fun ask(month: YearMonth) = start(month) {
        val values = charts.month(place, month, model)
        parts = parts.copy(months = parts.months + (month to values))
    }

    private fun start(what: Any, get: suspend () -> Unit) {
        jobs[what]?.cancel()
        jobs[what] = scope.launch { get() }
    }

    private companion object {
        /** The days of a leap year: a book of records comes whole, and is kept whole. */
        val ALL_DAYS: List<LocalDate> = List(366) { LocalDate.ofYearDay(2024, it + 1) }
    }
}
