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
import com.weatherapp.libre.charts.screen.ChartWords.Companion.shortName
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
    override val needs = setOf(Part.SERIES, Part.RECORDS, Part.RANGE)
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
        table = withContext(Dispatchers.Default) { MonthTable(month, DaysTable.of(state, dates, state.parts.months[month].valueOrNull())) }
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
        binding.tvMonthDays.text = basis(table, dayWords(words), state)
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

    /** Of how many days, their averages, and why they are not held against normal. */
    private fun basis(table: MonthTable, texts: DayWords, state: ChartsState): String {
        val part = state.parts.months[table.month]
        if (part == ChartPart.NotAvailable) return text(R.string.chart_month_not_kept)
        if (part == null) return ""
        val high = table.meanHigh ?: return text(R.string.chart_month_no_days)
        val low = table.meanLow ?: return text(R.string.chart_month_no_days)
        val days = text(R.string.chart_month_days, table.knownDays, table.passed)
        if (table.fromNormal != null) return listOf(texts.averages(high, low), days).joinToString("\n")
        val basis = state.parts.range.valueOrNull()?.basis
        val why = when {
            basis == RangeBasis.Estimate || basis == RangeBasis.NotAdjusted -> text(R.string.chart_month_not_compared)
            basis != null && table.knownDays < table.passed * MonthTable.LEAST_SHARE -> text(R.string.chart_month_too_few)
            else -> null
        }
        return listOfNotNull(days, why).joinToString("\n")
    }

    override fun foot(measure: Measure, words: ChartWords): Foot {
        val table = checkNotNull(table)
        val state = checkNotNull(state)
        val texts = dayWords(words)
        val picked = table.days.find { it.date == binding.chartMonth.picked }
        val shown = if (picked != null) {
            listOf(FootWord(words.day(picked.date), isStrong = true)) + texts.about(picked, Measure.TEMPERATURE).map { FootWord(it.text, it.isStrong) }
        } else {
            listOfNotNull(
                FootWord(text(R.string.chart_month_key_colours)).takeIf { table.days.any { it.fromNormal != null } },
                FootWord(text(R.string.chart_month_key_frames)).takeIf { table.days.any { it.isForecast } },
                FootWord(text(R.string.chart_tap_hint_days))
            )
        }
        val named = mutableListOf<Pair<ChartPart<*>?, Int>>(state.parts.months[table.month] to R.string.chart_part_past_days)
        if (table.days.any { it.isForecast }) named += state.parts.series to R.string.chart_part_forecast
        if (state.parts.range != null) named += state.parts.range to R.string.chart_part_normal
        return Foot(shown, notes(table, state, texts), troublesOf(context, words, named) + rangeTroubles(context, state.parts), named.any { (part, _) -> part.hasFailed })
    }

    private fun notes(table: MonthTable, state: ChartsState, texts: DayWords): List<String> {
        val source = state.parts.months[table.month].valueOrNull()?.source
        val series = state.parts.series.valueOrNull()
        val station = if (source is PastSource.ModelAnalysis) text(R.string.chart_month_of_model, shortName(source.model)) else texts.station(source)
        val lines = listOfNotNull(station) + texts.normals()
        val services = mutableSetOf<Int>()
        if (source is PastSource.Thermometer) services += if (state.place.isCanadian) R.string.source_name_eccc else R.string.source_name_acis
        if (state.parts.records.valueOrNull()?.source is RecordSource.Area) services += R.string.source_name_eccc
        val basis = state.parts.range.valueOrNull()?.basis
        if (source is PastSource.ModelAnalysis || (basis != null && basis !is RangeBasis.Official)) services += R.string.source_name_open_meteo
        val data = if (services.isEmpty()) emptyList() else listOf(text(R.string.chart_data_of, services.joinToString(", ") { text(it) }))
        val hasForecast = series != null && table.days.any { it.isForecast && it.high != null }
        return lines + data + if (hasForecast) listOf(text(R.string.chart_forecast_of, shortName(series!!.model), text(R.string.source_name_open_meteo))) else emptyList()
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
