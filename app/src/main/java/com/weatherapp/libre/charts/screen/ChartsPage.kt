// What the four views of the charts screen have in common: what each asks for, what it draws, and what it says under the drawing.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.os.Bundle
import android.view.View
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.ChartPlace
import java.time.Instant
import java.time.LocalDate

/** All that is known at one moment, from which a view is drawn. */
class ChartsState(val place: ChartPlace, val now: Instant, val model: ForecastModel, val parts: ChartsParts) {
    val today: LocalDate = now.atZone(place.zone).toLocalDate()
}

/** A word or two under a chart, with a [sample] of what it names. */
class FootWord(val text: String, val isStrong: Boolean = false, val sample: Sample? = null)

/** [words]: the key or what is picked. [notes]: where it is from. [troubles]: what is not there yet or not new. */
class Foot(val words: List<FootWord>, val notes: List<String>, val troubles: List<String>, val canTryAgain: Boolean)

/** The values of a chart as rows of text; each is written when it is seen. [first] is the one to begin with. */
class ChartRows(val count: Int, val first: Int, val title: (Int) -> String, val text: (Int) -> String)

interface ChartsPage {
    /** What is drawn; a screen reader reads its description. */
    val view: View
    val needs: Set<Part>
    val hasMeasures: Boolean

    /** Works out what is to be drawn, off the main thread. */
    suspend fun prepare(state: ChartsState)

    /** Shows what was prepared. */
    fun show(measure: Measure, words: ChartWords)

    fun foot(measure: Measure, words: ChartWords): Foot
    fun rows(measure: Measure, words: ChartWords): ChartRows
    fun save(state: Bundle) = Unit
    fun restore(state: Bundle) = Unit
}

/** In one line for each state: what is on its way, failed, or stored at the same time. [parts] have the texts of their names. */
fun troublesOf(context: Context, words: ChartWords, parts: List<Pair<ChartPart<*>?, Int>>): List<String> = parts
    .filterNot { (part, _) -> part is ChartPart.Loaded || part == ChartPart.NotAvailable }
    .groupBy({ (part, _) -> if (part is ChartPart.Stored) part.asOf else part }, { (_, name) -> context.getString(name) })
    .map { (state, names) ->
        val named = names.joinToString(", ")
        when (state) {
            null -> context.getString(R.string.chart_loading, named)
            is Instant -> context.getString(R.string.chart_stored, named, words.dayAndTime(state))
            else -> context.getString(R.string.chart_failed, named)
        }
    }
