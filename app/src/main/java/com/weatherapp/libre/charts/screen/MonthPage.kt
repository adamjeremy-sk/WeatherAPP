// The view of a month: its calendar, how warm it was against normal, and the arrows to the twelve months before.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.os.Bundle
import android.view.View
import com.weatherapp.libre.R
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.PastSource
import com.weatherapp.libre.charts.RangeBasis
import com.weatherapp.libre.charts.RecordSource
import com.weatherapp.libre.charts.needsBackup
import com.weatherapp.libre.charts.screen.ChartWords.Companion.shortName
import com.weatherapp.libre.charts.valueOrNull
import com.weatherapp.libre.charts.withDays
import com.weatherapp.libre.databinding.ChartMonthBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.YearMonth

/** [onMonth] is told when another month is to be shown, and asks for it. */
class MonthPage(
    private val context: Context,
    private val binding: ChartMonthBinding,
    private val units: UnitSystem,
    onPick: () -> Unit,
    private val onMonth: () -> Unit
) : ChartsPage {

    override val view: View = binding.root
    override val needs = setOf(Part.SERIES, Part.HOURS, Part.RECORDS, Part.RANGE)
    override val hasMeasures = false

    /** Null is the month that it is now, also when that becomes another one. */
    private var chosen: YearMonth? = null
    private var state: ChartsState? = null
    private var table: MonthTable? = null

    init {
        binding.chartMonth.onPick = onPick
        binding.btnMonthBefore.setOnClickListener { goTo(-1) }
        binding.btnMonthAfter.setOnClickListener { goTo(1) }
    }

    fun month(state: ChartsState): YearMonth = chosen ?: YearMonth.from(state.today)

    private fun goTo(step: Long) {
        val state = state ?: return
        val current = YearMonth.from(state.today)
        val new = month(state).plusMonths(step).coerceIn(current.minusMonths(MONTHS_BACK), current)
        chosen = new.takeIf { it != current }
        binding.chartMonth.pick(null)
        onMonth()
    }

    override suspend fun prepare(state: ChartsState) {
        val month = month(state)
        val dates = (1..month.lengthOfMonth()).map(month::atDay)
        table = withContext(Dispatchers.Default) { MonthTable(month, DaysTable.of(state, dates, state.parts.months[month]), FirstDayOfWeek.ofThePhone()) }
        this.state = state
    }

    private fun text(id: Int, vararg values: Any) = context.getString(id, *values)

    private fun dayWords(words: ChartWords) = DayWords(context, units, words, state?.parts?.range.valueOrNull(), state?.parts?.records.valueOrNull())

    override fun show(measure: Measure, words: ChartWords) {
        val table = table ?: return
        val state = checkNotNull(state)
        binding.chartMonth.show(table, words)
        binding.tvMonthName.text = words.month(table.month.atDay(1))
        val current = YearMonth.from(state.today)
        binding.btnMonthBefore.isEnabled = table.month > current.minusMonths(MONTHS_BACK)
        binding.btnMonthAfter.isEnabled = table.month < current
        for (button in listOf(binding.btnMonthBefore, binding.btnMonthAfter)) button.alpha = if (button.isEnabled) 1f else FAINT
        binding.tvMonthSum.text = sum(table, dayWords(words))
        binding.tvMonthDays.text = averages(table, dayWords(words), state)
        binding.tvMonthDays.visibility = if (binding.tvMonthDays.text.isEmpty()) View.GONE else View.VISIBLE
        val hasColours = table.days.any { it.fromNormal != null }
        binding.layoutMonthColours.visibility = if (hasColours) View.VISIBLE else View.GONE
        binding.chartMonth.contentDescription = listOf(binding.tvMonthName.text, binding.tvMonthSum.text).filter { it.isNotEmpty() }.joinToString(". ")
    }

    /** The most important sentence of the view, or none while its values are on their way. */
    private fun sum(table: MonthTable, texts: DayWords): String {
        val isRunning = table.month == YearMonth.from(table.table.today)
        val high = table.meanHigh
        val low = table.meanLow
        return when {
            table.fromNormal != null -> text(if (isRunning) R.string.chart_month_so_far else R.string.chart_month_was, texts.fromNormal(table.fromNormal))
            high != null && low != null -> texts.averages(high, low)
            else -> ""
        }
    }

    /** Under the sentence: the averages, or why there are none; and of how many days they are, when days that are over are missing. */
    private fun averages(table: MonthTable, texts: DayWords, state: ChartsState): String {
        val part = state.parts.months[table.month]
        if (!part.hasCome) return ""
        val high = table.meanHigh
        val low = table.meanLow
        return when {
            part == ChartPart.NotAvailable -> text(R.string.chart_month_not_kept)
            high == null || low == null -> if (part.needsBackup) "" else text(R.string.chart_month_no_days)
            else -> listOfNotNull(
                texts.averages(high, low).takeIf { table.fromNormal != null },
                text(R.string.chart_month_days, table.knownDays, table.passed).takeIf { table.knownDays < table.passed }
            ).joinToString("\n")
        }
    }

    /** Why the month is not held against normal. */
    private fun whyNotCompared(table: MonthTable, state: ChartsState): String? {
        val basis = state.parts.range.valueOrNull()?.basis
        return when {
            table.knownDays == 0 || table.fromNormal != null || basis == null -> null
            basis == RangeBasis.Estimate || basis == RangeBasis.NotAdjusted -> text(R.string.chart_month_not_compared)
            else -> text(R.string.chart_month_too_few)
        }
    }

    /** Without the book, but with days of the hourly readings, the month is not whole; it has not failed. */
    private fun book(table: MonthTable, state: ChartsState): ChartPart<*>? {
        val book = state.parts.months[table.month]
        return if (book == ChartPart.Failed && table.knownDays > 0) ChartPart.Loaded(Unit, isIncomplete = true) else book
    }

    /** Whose the days are that no station has. */
    private fun modelOf(table: MonthTable, state: ChartsState) = (state.parts.months[table.month].valueOrNull()?.source as? PastSource.ModelAnalysis)?.model ?: state.model.withDays

    /** Whose the days are. */
    private fun sourceOf(table: MonthTable, state: ChartsState): PastSource? = state.parts.months[table.month].valueOrNull()?.source
        ?: state.parts.hours.valueOrNull()?.source?.takeIf { table.days.any { day -> day.origin == Origin.FROM_HOURS } }

    override fun foot(measure: Measure, words: ChartWords): Foot {
        val table = checkNotNull(table)
        val state = checkNotNull(state)
        val texts = dayWords(words)
        val picked = table.days.find { it.date == binding.chartMonth.picked }
        val ofModel = FootWord(text(R.string.chart_key_of_model_days, shortName(modelOf(table, state)))).takeIf { table.days.any { it.origin == Origin.OF_MODEL && it.high != null } }
        val shown = picked?.let { texts.footOf(it, Measure.TEMPERATURE) } ?: listOfNotNull(ofModel, FootWord(text(R.string.chart_tap_hint_days), isExtra = true, isHint = true))
        val named = mutableListOf(book(table, state) to R.string.chart_part_past_days, state.parts.range to R.string.chart_part_normal)
        if (table.days.any { it.isForecast }) named += state.parts.series to R.string.chart_part_forecast
        return Foot(shown, listOfNotNull(picked?.let { texts.allOf(it, Measure.TEMPERATURE) }) + about(table, state, texts), troublesOf(context, words, named).withRefused(context, state.parts.range))
    }

    private fun about(table: MonthTable, state: ChartsState, texts: DayWords): List<AboutSection> {
        val source = sourceOf(table, state)
        val hasColours = table.days.any { it.fromNormal != null }
        val hasForecast = table.days.any { it.isForecast && it.high != null }
        return listOfNotNull(
            // How to pick a day is only said where there is more to say
            if (!hasColours && table.days.none { it.isForecast }) null else sectionOf(
                context, R.string.chart_info_reading,
                text(R.string.chart_month_key_colours).takeIf { hasColours },
                "${text(R.string.chart_colder_side)}. ${text(R.string.chart_warmer_side)}.".takeIf { hasColours },
                text(R.string.chart_month_key_frames).takeIf { table.days.any { it.isForecast } },
                text(R.string.chart_tap_hint_days)
            ),
            sectionOf(
                context, R.string.chart_info_values,
                if (source is PastSource.ModelAnalysis) text(R.string.chart_month_of_model, shortName(source.model)) else texts.station(source),
                text(R.string.chart_month_days, table.knownDays, table.passed).takeIf { table.knownDays in 1 until table.passed }
            ),
            texts.normals(state.parts.range, whyNotCompared(table, state)),
            servicesOf(context, services(table, state), state.parts.series.valueOrNull()?.takeIf { hasForecast }?.let { shortName(it.model) })
        )
    }

    private fun services(table: MonthTable, state: ChartsState): Set<Int> {
        val source = state.parts.months[table.month].valueOrNull()?.source
        val basis = state.parts.range.valueOrNull()?.basis
        val services = mutableSetOf<Int>()
        if (source is PastSource.Thermometer) services += if (state.place.isCanadian) R.string.source_name_eccc else R.string.source_name_acis
        val fromHours = table.days.filter { it.origin == Origin.FROM_HOURS }.map { it.date }.toSet()
        val readings = state.parts.hours.valueOrNull()
        val used = readings?.hours.orEmpty().filter { it.time.atZone(state.place.zone).toLocalDate() in fromHours }
        if (used.any { it.time in readings!!.fromAirports }) services += R.string.source_name_airports
        if (used.any { it.time !in readings!!.fromAirports }) services += R.string.source_name_eccc
        if (state.parts.records.valueOrNull()?.source is RecordSource.Area) services += R.string.source_name_eccc
        if (table.days.any { it.origin == Origin.OF_MODEL } || (basis != null && basis !is RangeBasis.Official)) services += R.string.source_name_open_meteo
        return services
    }

    override fun rows(measure: Measure, words: ChartWords): ChartRows {
        val days = checkNotNull(table).days
        val texts = dayWords(words)
        return ChartRows(days.size, 0, { words.day(days[it].date) }, { row -> texts.about(days[row], Measure.TEMPERATURE).joinToString(" • ") { it.text } })
    }

    override fun save(state: Bundle) {
        chosen?.let { state.putString(MONTH, it.toString()) }
    }

    override fun restore(state: Bundle) {
        chosen = state.getString(MONTH)?.let(YearMonth::parse)
    }

    private companion object {
        const val MONTHS_BACK = 12L
        const val FAINT = 0.35f
        const val MONTH = "month"
    }
}
