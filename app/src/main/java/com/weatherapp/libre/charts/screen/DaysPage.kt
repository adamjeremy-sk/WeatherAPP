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
import com.weatherapp.libre.charts.valueOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

class DaysPage(private val context: Context, override val view: DaysChartView, private val units: UnitSystem, onPick: () -> Unit) : ChartsPage {

    override val needs = setOf(Part.SERIES, Part.HOURS, Part.DAYS, Part.RECORDS, Part.RANGE)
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
        val hint = FootWord(text(R.string.chart_tap_hint_days), isExtra = true, isHint = true)
        val shown = if (picked == null) key(measure, table) + hint else texts.footOf(picked, measure)
        val named = mutableListOf<Pair<ChartPart<*>?, Int>>(seenAs(checkNotNull(state).happened, table.lacksMeasuredDays(measure)) to R.string.chart_part_past_days, parts.series to R.string.chart_part_forecast)
        if (measure == Measure.TEMPERATURE) named += listOf(parts.records to R.string.chart_part_records, parts.range to R.string.chart_part_normal)
        val troubles = troublesOf(context, words, named).withRefused(context, parts.range.takeIf { measure == Measure.TEMPERATURE })
        return Foot(shown, listOfNotNull(picked?.let { texts.allOf(it, measure) }) + about(measure, table, texts), troubles)
    }

    /** Only what is there. */
    private fun key(measure: Measure, table: DaysTable): List<FootWord> {
        val origins = table.days.filter { (if (measure == Measure.TEMPERATURE) it.high else it.bar(measure)) != null }.map { it.origin(measure) }.toSet()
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
            FootWord(text(R.string.chart_key_of_model_days, modelName()), sample = if (isTemperature) Sample.PAST_DAYS_OF_MODEL else pale).takeIf { Origin.OF_MODEL in origins },
            FootWord(text(R.string.chart_part_forecast), sample = pale).takeIf { Origin.FORECAST in origins },
            FootWord(text(R.string.chart_key_gusts), sample = Sample.GUSTS).takeIf { measure == Measure.WIND && table.days.any { it.gustKmh != null } },
            FootWord(text(R.string.chart_part_normal), sample = Sample.NORMAL).takeIf { isTemperature && parts.range.valueOrNull() != null },
            parts.records.valueOrNull()?.takeIf { isTemperature }?.let {
                FootWord(text(if (it.source is RecordSource.ThirtyYears) R.string.chart_key_extremes_short else R.string.chart_part_records), sample = Sample.EXTREME)
            }
        )
    }

    private fun modelName() = checkNotNull(state).run { shortName(parts.series.valueOrNull()?.model ?: model) }

    private fun about(measure: Measure, table: DaysTable, texts: DayWords): List<AboutSection> {
        val state = checkNotNull(state)
        val parts = state.parts
        val source = state.happened.valueOrNull()?.daysSource
        val isTemperature = measure == Measure.TEMPERATURE
        val isOfModel = source is PastSource.Thermometer && table.days.any { it.origin(measure) == Origin.OF_MODEL && it.bar(measure) != null }
        val extremes = text(R.string.chart_key_extremes).takeIf { parts.records.valueOrNull()?.source is RecordSource.ThirtyYears }
        return listOfNotNull(
            sectionOf(
                context, R.string.chart_info_values, texts.station(source),
                text(R.string.chart_from_hours_note).takeIf { isTemperature && state.happened.valueOrNull()?.daysFromHours == true },
                text(R.string.chart_days_not_measured, modelName()).takeIf { !isTemperature && isOfModel }
            ),
            if (isTemperature) texts.normals(parts.range, extremes) else null,
            servicesOf(context, services(measure, table, state), modelName().takeIf { parts.series.valueOrNull() != null })
        )
    }

    private fun services(measure: Measure, table: DaysTable, state: ChartsState): Set<Int> {
        val parts = state.parts
        val happened = state.happened.valueOrNull()
        val isTemperature = measure == Measure.TEMPERATURE
        val services = mutableSetOf<Int>()
        if (happened?.daysSource is PastSource.Thermometer) {
            // The days whose hourly readings are on the screen, as highs and lows or as the strongest wind
            val fromHours = table.days.filter { it.origin == Origin.FROM_HOURS || (measure == Measure.WIND && it.origin(measure) == Origin.MEASURED) }.map { it.date }.toSet()
            val used = happened.hours.filter { it.time.atZone(state.place.zone).toLocalDate() in fromHours }
            if (used.any { it.time in happened.fromAirports }) services += R.string.source_name_airports
            if (used.any { it.time !in happened.fromAirports }) services += R.string.source_name_eccc
            if (!happened.daysFromHours && state.place.isCanadian) services += R.string.source_name_eccc
            if (!happened.daysFromHours && state.place.isAmerican) services += R.string.source_name_acis
        }
        if (isTemperature && parts.records.valueOrNull()?.source is RecordSource.Area) services += R.string.source_name_eccc
        val hasArchive = isTemperature && parts.range.valueOrNull()?.let { it.basis !is RangeBasis.Official } == true
        if (hasArchive || (happened?.daysSource is PastSource.ModelAnalysis && parts.series.valueOrNull() == null)) services += R.string.source_name_open_meteo
        return services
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
