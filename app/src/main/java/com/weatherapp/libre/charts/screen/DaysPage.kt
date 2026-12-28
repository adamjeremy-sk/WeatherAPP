// The view of the days: the week that has passed, today, and as far as the model sees.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.os.Bundle
import com.weatherapp.libre.R
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.PastSource
import com.weatherapp.libre.charts.RangeBasis
import com.weatherapp.libre.charts.RecordSource
import com.weatherapp.libre.charts.screen.ChartWords.Companion.shortName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

class DaysPage(private val context: Context, override val view: DaysChartView, private val units: UnitSystem, onPick: () -> Unit) : ChartsPage {

    override val needs = setOf(Part.SERIES, Part.HAPPENED, Part.RECORDS, Part.RANGE)
    override val hasMeasures = true

    private var state: ChartsState? = null
    private var table: DaysTable? = null

    init {
        view.onPick = onPick
    }

    override suspend fun prepare(state: ChartsState) {
        table = withContext(Dispatchers.Default) { DaysTable.of(state) }
        this.state = state
    }

    private fun text(id: Int, vararg values: Any) = context.getString(id, *values)

    private fun dayWords(words: ChartWords) = DayWords(context, units, words, state?.parts?.range.valueOrNull(), state?.parts?.records.valueOrNull())

    override fun show(measure: Measure, words: ChartWords) {
        val table = table ?: return
        view.show(table, measure, words)
        val texts = dayWords(words)
        // Yesterday, today and tomorrow; the rest is in the list
        val near = table.days.filter { it.date in table.today.minusDays(1)..table.today.plusDays(1) }
            .map { day -> "${words.shortDay(day.date)}: ${texts.about(day, measure).first().text}" }
        view.contentDescription = (listOf(text(R.string.chart_view_days), text(measure.title)) + near).joinToString(". ")
    }

    override fun foot(measure: Measure, words: ChartWords): Foot {
        val table = checkNotNull(table)
        val parts = checkNotNull(state).parts
        val texts = dayWords(words)
        val picked = table.days.find { it.date == view.picked }
        val shown = if (picked == null) {
            key(measure, table).let { if (it.isEmpty()) it else it + FootWord(text(R.string.chart_tap_hint_days)) }
        } else {
            listOf(FootWord(words.day(picked.date), isStrong = true)) + texts.about(picked, measure).map { FootWord(it.text, it.isStrong) }
        }
        val isTemperature = measure == Measure.TEMPERATURE
        val named = mutableListOf<Pair<ChartPart<*>?, Int>>(parts.happened to R.string.chart_part_past_days, parts.series to R.string.chart_part_forecast)
        if (isTemperature) {
            named += parts.records to R.string.chart_part_records
            if (parts.range != null) named += parts.range to R.string.chart_part_normal
        }
        val troubles = troublesOf(context, words, named) + if (isTemperature) rangeTroubles(context, parts) else emptyList()
        return Foot(shown, notes(measure, table, texts), troubles, named.any { (part, _) -> part.hasFailed })
    }

    /** Only what is there. */
    private fun key(measure: Measure, table: DaysTable): List<FootWord> {
        val origins = table.days.filter { it.bar(measure) != null || (measure == Measure.TEMPERATURE && it.high != null) }.map { it.origin(measure) }.toSet()
        if (origins.isEmpty()) return emptyList()
        val parts = checkNotNull(state).parts
        val isTemperature = measure == Measure.TEMPERATURE
        val (full, pale) = when (measure) {
            Measure.TEMPERATURE -> Sample.PAST_DAYS to Sample.COMING_DAYS
            Measure.PRECIPITATION -> Sample.RAIN to Sample.RAIN_OF_MODEL
            Measure.WIND -> Sample.WIND to Sample.WIND_OF_MODEL
        }
        return listOfNotNull(
            FootWord(text(R.string.chart_key_high), sample = Sample.HIGH).takeIf { isTemperature },
            FootWord(text(R.string.chart_key_low), sample = Sample.LOW).takeIf { isTemperature },
            FootWord(text(R.string.chart_key_happened), sample = full).takeIf { Origin.MEASURED in origins || Origin.FROM_HOURS in origins },
            FootWord(text(R.string.chart_key_of_model_days, modelName()), sample = if (isTemperature) full else pale).takeIf { Origin.OF_MODEL in origins },
            FootWord(text(R.string.chart_part_forecast), sample = pale).takeIf { Origin.FORECAST in origins },
            FootWord(text(R.string.chart_key_gusts), sample = Sample.GUSTS).takeIf { measure == Measure.WIND && table.days.any { it.gustKmh != null } },
            FootWord(text(R.string.chart_part_normal), sample = Sample.NORMAL).takeIf { isTemperature && parts.range.valueOrNull() != null },
            parts.records.valueOrNull()?.takeIf { isTemperature }?.let {
                FootWord(text(if (it.source is RecordSource.ThirtyYears) R.string.chart_key_extremes else R.string.chart_part_records), sample = Sample.EXTREME)
            }
        )
    }

    private fun modelName() = checkNotNull(state).run { shortName(parts.series.valueOrNull()?.model ?: model) }

    private fun notes(measure: Measure, table: DaysTable, texts: DayWords): List<String> {
        val parts = checkNotNull(state).parts
        val happened = parts.happened.valueOrNull()
        val source = happened?.daysSource
        val isMeasuredPlace = source is PastSource.Thermometer
        val lines = listOfNotNull(texts.station(source)).toMutableList()
        if (measure == Measure.TEMPERATURE) {
            if (table.days.any { it.origin == Origin.FROM_HOURS }) lines += text(R.string.chart_from_hours_note)
            lines += texts.normals()
        } else if (isMeasuredPlace && table.days.any { it.origin(measure) == Origin.OF_MODEL && it.bar(measure) != null }) {
            lines += text(R.string.chart_days_not_measured, modelName())
        }
        val services = mutableSetOf<Int>()
        if (isMeasuredPlace && happened != null) {
            if (happened.daysFromHours || table.days.any { it.origin == Origin.FROM_HOURS } || measure == Measure.WIND) services += R.string.source_name_airports
            if (!happened.daysFromHours && checkNotNull(state).place.isCanadian) services += R.string.source_name_eccc
            if (!happened.daysFromHours && checkNotNull(state).place.isAmerican) services += R.string.source_name_acis
        }
        if (measure == Measure.TEMPERATURE && parts.records.valueOrNull()?.source is RecordSource.Area) services += R.string.source_name_eccc
        val hasArchive = measure == Measure.TEMPERATURE && parts.range.valueOrNull()?.let { it.basis !is RangeBasis.Official } == true
        if (hasArchive || (source is PastSource.ModelAnalysis && parts.series.valueOrNull() == null)) services += R.string.source_name_open_meteo
        if (services.isNotEmpty()) lines += text(R.string.chart_data_of, services.joinToString(", ") { text(it) })
        if (parts.series.valueOrNull() != null) lines += text(R.string.chart_forecast_of, modelName(), text(R.string.source_name_open_meteo))
        return lines
    }

    override fun rows(measure: Measure, words: ChartWords): ChartRows {
        val table = checkNotNull(table)
        val texts = dayWords(words)
        return ChartRows(table.days.size, maxOf(0, table.todayIndex), { words.day(table.days[it].date) }, { row -> texts.about(table.days[row], measure).joinToString(" • ") { it.text } })
    }

    override fun save(state: Bundle) {
        view.picked?.let { state.putString(PICKED, it.toString()) }
    }

    override fun restore(state: Bundle) = view.pick(state.getString(PICKED)?.let(LocalDate::parse))

    private companion object {
        const val PICKED = "picked_day"
    }
}

/** The normal values can take minutes the first time, and the service can refuse them for a day: both have a sentence of their own. */
fun rangeTroubles(context: Context, parts: ChartsParts): List<String> = when (parts.range) {
    null -> listOf(context.getString(R.string.chart_range_loading))
    ChartPart.NotAvailable -> listOf(context.getString(R.string.chart_range_tomorrow))
    else -> emptyList()
}
