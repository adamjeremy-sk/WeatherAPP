// The view of the hours: 72 of them in sight, from two days ago to the end of the forecast.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.os.Bundle
import com.weatherapp.libre.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.temporal.ChronoUnit

class HoursPage(private val context: Context, override val view: HoursChartView, onPick: () -> Unit) : ChartsPage {

    override val needs = setOf(Part.SERIES, Part.HAPPENED, Part.BEFORE)
    override val hasMeasures = true

    private var state: ChartsState? = null
    private var table: HoursTable? = null
    private var bands: List<LightBand> = emptyList()

    init {
        view.onPick = { onPick() }
    }

    override suspend fun prepare(state: ChartsState) {
        val known = bands
        val (newTable, newBands) = withContext(Dispatchers.Default) {
            val parts = state.parts
            val table = HoursTable.of(
                state.place, state.now, parts.happened.valueOrNull(), parts.before.valueOrNull(), parts.series.valueOrNull(),
                isComplete = parts.happened != null && parts.before != null && parts.series != null
            )
            val end = table.hours.last().time.plus(1, ChronoUnit.HOURS)
            val isCovered = known.isNotEmpty() && known.first().start == table.start && known.last().end == end
            table to if (isCovered) known else LightBands.between(state.place, table.start, end)
        }
        this.state = state
        table = newTable
        bands = newBands
    }

    override fun show(measure: Measure, words: ChartWords) {
        val table = table ?: return
        view.show(table, bands, measure, words)
        view.contentDescription = listOf(context.getString(measure.title), words.summary(table, measure)).joinToString(". ")
    }

    override fun foot(measure: Measure, words: ChartWords): Foot {
        val state = checkNotNull(state)
        val notes = HoursNotes(context, state.parts, checkNotNull(table), words, state.model)
        val picked = view.pickedHour()
        val shown = if (picked == null) {
            val key = notes.key(measure)
            if (key.isEmpty()) key else key + FootWord(context.getString(R.string.chart_tap_hint))
        } else {
            listOf(FootWord(words.dayAndTime(picked.time), isStrong = true)) + words.about(picked, measure).map { FootWord(it.text, it.isStrong) }
        }
        val parts = state.parts
        return Foot(shown, notes.sources(measure), notes.troubles(), listOf(parts.happened, parts.before, parts.series).any { it.hasFailed })
    }

    override fun rows(measure: Measure, words: ChartWords): ChartRows {
        val table = checkNotNull(table)
        return ChartRows(
            table.hours.size, table.positionOf(table.now).toInt(), { words.dayAndTime(table.hours[it].time) }, { row -> words.about(table.hours[row], measure).joinToString(" • ") { it.text } }
        )
    }

    override fun save(state: Bundle) {
        view.firstInSight?.let { state.putLong(FIRST, it.toEpochMilli()) }
        view.picked?.let { state.putLong(PICKED, it.toEpochMilli()) }
    }

    override fun restore(state: Bundle) {
        fun moment(key: String) = if (state.containsKey(key)) Instant.ofEpochMilli(state.getLong(key)) else null
        view.firstInSight = moment(FIRST)
        view.pick(moment(PICKED))
    }

    private companion object {
        const val FIRST = "first_in_sight"
        const val PICKED = "picked"
    }
}
