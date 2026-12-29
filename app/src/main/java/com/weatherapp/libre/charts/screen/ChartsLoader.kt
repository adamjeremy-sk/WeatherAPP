// Gets the parts of the charts, each for itself and only when a view needs it, and tells the screen whenever something has come or failed.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.ChartsRepository
import com.weatherapp.libre.charts.DayValues
import com.weatherapp.libre.charts.Expected
import com.weatherapp.libre.charts.HourValues
import com.weatherapp.libre.charts.ModelSeries
import com.weatherapp.libre.charts.MonthValues
import com.weatherapp.libre.charts.NormalRange
import com.weatherapp.libre.charts.PastDays
import com.weatherapp.libre.charts.PastHours
import com.weatherapp.libre.charts.Records
import com.weatherapp.libre.charts.Scores
import com.weatherapp.libre.charts.Steps
import com.weatherapp.libre.charts.hasFailed
import com.weatherapp.libre.charts.needsBackup
import com.weatherapp.libre.charts.valueOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** [HOURS] and [DAYS] are what has happened, the latter as the book of a station has it. */
enum class Part { SERIES, HOURS, DAYS, BEFORE, RECORDS, RANGE, SCORES }

/** A part is null while nothing is known of it. */
data class ChartsParts(
    val series: ChartPart<ModelSeries>? = null,
    val hours: ChartPart<PastHours>? = null,
    val days: ChartPart<PastDays>? = null,
    val before: ChartPart<List<HourValues>>? = null,
    val records: ChartPart<Records>? = null,
    val range: ChartPart<NormalRange>? = null,
    val scores: ChartPart<Scores>? = null,
    val months: Map<YearMonth, ChartPart<MonthValues>> = emptyMap(),
    /** The model's own days that the phone holds, which stand in while the book of a month is missing. */
    val monthsOfModel: Map<YearMonth, List<DayValues>> = emptyMap()
)

/** [onChange]: something to draw is another one. [onProgress]: so is what is on its way. */
class ChartsLoader(
    private val scope: CoroutineScope,
    private val charts: ChartsRepository,
    private val place: ChartPlace,
    private val model: ForecastModel,
    /** The forecast that the main page shows: it is there before anything is asked. */
    private val inHand: ChartPart.Stored<ModelSeries>,
    private val onChange: () -> Unit,
    onProgress: () -> Unit
) {
    var parts = ChartsParts(series = inHand.copy(isOnItsWay = true))
        private set(value) {
            field = value
            onChange()
        }

    private val steps = LoadingSteps { scope.launch { onProgress() } }
    private val wanted = mutableSetOf<Part>()
    private val jobs = mutableMapOf<Any, Job>()

    /** How many of the requests are done that a view with these parts waits for, null when nothing of them is on its way. */
    fun progress(needed: Set<Any>): StepCount? = steps.of(needed)

    /** When the 30-year averages of the archive will be there; null when they are not on their way. */
    val averages: Expected? get() = (parts.range as? ChartPart.Coming)?.end

    /**
     * Asks for those of [needed] that were not asked for yet: the parts of a view and the month that it shows. The [others] are wanted
     * too, but the view does not wait for them. Returns when it is known what is stored and how many requests that takes.
     */
    suspend fun need(needed: Set<Any>, others: Set<Part>) {
        val new = (needed + others).filter { it !in wanted && jobs[it]?.isActive != true && (it !is YearMonth || it !in parts.months) }
        if (new.isEmpty()) return
        steps.beginFor(needed)
        ask(new).awaitPlanned()
    }

    /** Asks again for all that was asked for and is not on its way. What is shown stays until there is something newer; what is stored comes without a request. */
    fun reload() {
        val due = wanted + listOfNotNull(parts.months.keys.maxOrNull())
        again(due.filter { it != Part.RANGE || parts.range !is ChartPart.Loaded })
    }

    /** Asks again for what failed, and at once for what is late; what is shown stays. */
    fun tryAgain() {
        val failed = parts.months.filterValues { it.hasFailed }.keys
        val late = jobs.filter { (part, job) -> part != Part.RANGE && job.isActive }.values.toList()
        late.forEach { it.cancel() }
        scope.launch {
            // Their requests are really out of the way before the new ones go out
            late.joinAll()
            parts = parts.run {
                copy(
                    series = series.again(), hours = hours.again(), days = days.again(), before = before.again(), records = records.again(),
                    range = range.again(), scores = scores.again(), months = months.mapValues { it.value.again()!! }
                )
            }
            again((wanted + listOfNotNull(parts.months.keys.maxOrNull()) + failed).filter { it != Part.RANGE || parts.range !is ChartPart.Loaded })
        }
    }

    /** What failed is on its way again, and until it is there the backup goes on to stand in for it. */
    private fun <T> ChartPart<T>?.again(): ChartPart<T>? = if (hasFailed) ChartPart.Coming(valueOrNull(), isLate = true) else this

    private fun again(due: List<Any>) {
        val idle = due.filter { jobs[it]?.isActive != true }
        steps.beginFor(idle.toSet())
        if (idle.isNotEmpty()) ask(idle)
    }

    private fun ask(what: List<Any>): LoadingSteps.Round {
        val round = steps.Round(what)
        wanted += what.filterIsInstance<Part>()
        for (one in what) jobs[one] = scope.launch {
            val own = round.of(one)
            try {
                if (one is YearMonth) load(one, own) else load(one as Part, own)
            } finally {
                own.end()
            }
        }
        return round
    }

    /** While a part is on its way again, what is shown of it stays, and so does what stands in for it, until something real comes. */
    private fun <T> ChartPart<T>.after(before: ChartPart<T>?): ChartPart<T> = when {
        this is ChartPart.Coming -> copy(value = value ?: before.valueOrNull(), isLate = isLate || before.needsBackup)
        this is ChartPart.Stored && isOnItsWay && before.needsBackup -> ChartPart.Coming(value, isLate = true)
        else -> this
    }

    /** An answer is put into the [parts] of that moment: others can have come while it was on its way. */
    private suspend fun load(part: Part, steps: Steps) {
        when (part) {
            Part.SERIES -> charts.model(place, model, steps).collect { parts = parts.copy(series = newerOf(it)) }
            Part.HOURS -> charts.pastHours(place, steps).collect { parts = parts.copy(hours = it) }
            Part.DAYS -> charts.pastDays(place, steps).collect { parts = parts.copy(days = it.after(parts.days)) }
            Part.BEFORE -> charts.forecastBefore(place, model, steps).collect { parts = parts.copy(before = it) }
            Part.RECORDS -> charts.records(place, ALL_DAYS, steps).collect { parts = parts.copy(records = it) }
            Part.SCORES -> charts.scores(place, steps).collect { parts = parts.copy(scores = it.after(parts.scores)) }
            Part.RANGE -> {
                charts.normalRange(place, steps).collect { parts = parts.copy(range = it) }
                // Without official records it is the range that has the extremes
                if (Part.RECORDS in wanted && parts.records.valueOrNull() == null && jobs[Part.RECORDS]?.isActive != true) ask(listOf(Part.RECORDS))
            }
        }
    }

    /** What is stored can be older than the forecast in hand. */
    private fun newerOf(new: ChartPart<ModelSeries>): ChartPart<ModelSeries> = when {
        new == ChartPart.Failed -> inHand
        new is ChartPart.Stored && new.isOnItsWay && (new.asOf <= inHand.asOf || parts.series is ChartPart.Loaded) -> checkNotNull(parts.series)
        new is ChartPart.Coming -> checkNotNull(parts.series)
        else -> new
    }

    private suspend fun load(month: YearMonth, steps: Steps) {
        val ofModel = charts.modelDaysOnThePhone(place, month, model)
        parts = parts.copy(monthsOfModel = parts.monthsOfModel + (month to ofModel))
        charts.month(place, month, model, steps).collect { parts = parts.copy(months = parts.months + (month to it.after(parts.months[month]))) }
    }

    private companion object {
        /** The days of a leap year: a book of records comes whole, and is kept whole. */
        val ALL_DAYS: List<LocalDate> = List(366) { LocalDate.ofYearDay(2024, it + 1) }
    }
}
