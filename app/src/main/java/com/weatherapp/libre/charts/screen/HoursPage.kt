// The view of the hours: 72 of them in sight, from two days ago to the end of the forecast.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.os.Bundle
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.valueOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.temporal.ChronoUnit

class HoursPage(private val context: Context, override val view: HoursChartView, onPick: () -> Unit) : ChartsPage {

    override val needs = setOf(Part.SERIES, Part.HOURS, Part.BEFORE)
    override val hasMeasures = true

    private var state: ChartsState? = null
    private var table: HoursTable? = null
    private var nights: List<Night> = emptyList()

    init {
        view.onPick = { onPick() }
    }

    override suspend fun prepare(state: ChartsState) {
        val known = nights
        val before = table
        val (newTable, newNights) = withContext(Dispatchers.Default) {
            val parts = state.parts
            val table = HoursTable.of(
                state.place, state.now, parts.hours, parts.before.valueOrNull(), parts.series.valueOrNull(),
                isComplete = parts.hours.hasCome && parts.before.hasCome && parts.series.hasCome
            )
            val isCovered = before != null && before.start == table.start && before.hours.size == table.hours.size
            table to if (isCovered) known else Nights.between(state.place, table.start, table.hours.last().time.plus(1, ChronoUnit.HOURS))
        }
        this.state = state
        table = newTable
        nights = newNights
    }

    override fun show(measure: Measure, words: ChartWords) {
        val table = table ?: return
        view.show(table, nights, measure, words)
        view.contentDescription = listOf(context.getString(measure.title), words.summary(table, measure)).joinToString(". ")
    }

    override fun foot(measure: Measure, words: ChartWords): Foot {
        val state = checkNotNull(state)
        val notes = HoursNotes(context, state.parts, checkNotNull(table), words, state.model)
        val picked = view.pickedHour()
        val hint = FootWord(context.getString(R.string.chart_tap_hint), isExtra = true, isHint = true)
        if (picked == null) return Foot(notes.key(measure) + hint, notes.about(measure), notes.troubles())
        val light = Nights.nameOfTheLight(state.place, picked.time)
        // Day and night are seen on the ground of the chart
        val isSeen = light == R.string.phase_daytime || light == R.string.phase_night
        val said = words.about(picked, measure).map { FootWord(it.text, it.isStrong) } + FootWord(context.getString(light), isExtra = true, isSpoken = isSeen)
        return Foot(listOf(FootWord(words.dayAndTime(picked.time), isStrong = true)) + said, notes.about(measure), notes.troubles())
    }

    /** "Golden Hour", at the time of the hour. */
    private fun lightOf(hour: ChartHour): String = context.getString(Nights.nameOfTheLight(checkNotNull(state).place, hour.time))

    override fun rows(measure: Measure, words: ChartWords): ChartRows {
        val table = checkNotNull(table)
        return ChartRows(
            table.hours.size, table.positionOf(table.now).toInt(), { words.dayAndTime(table.hours[it].time) }, { row -> (words.about(table.hours[row], measure).map { it.text } + lightOf(table.hours[row])).joinToString(" • ") }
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
