// What the four views of the charts screen have in common: what each asks for, what it draws, and what it says under the drawing.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.os.Bundle
import android.view.View
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.Happened
import com.weatherapp.libre.charts.happenedOf
import com.weatherapp.libre.charts.hasFailed
import com.weatherapp.libre.charts.valueOrNull
import java.time.Instant
import java.time.LocalDate

/** All that is known at one moment, from which a view is drawn. */
class ChartsState(val place: ChartPlace, val now: Instant, val model: ForecastModel, val parts: ChartsParts) {
    val today: LocalDate = now.atZone(place.zone).toLocalDate()

    /** The hours and the days of the last week together. Worked out off the main thread, with the view that needs it. */
    val happened: ChartPart<Happened>? by lazy {
        val week = (DaysTable.DAYS_BACK downTo 1).map(today::minusDays)
        happenedOf(place, now, week, parts.hours, parts.days, parts.series.valueOrNull())
    }
}

/**
 * A word or two under a chart, with a [sample] of what it names. An [isExtra] one is only seen where it needs no further
 * line, an [isSpoken] one never; a screen reader has them all. An [isHint] says how the chart is used, until it was used.
 */
class FootWord(
    val text: String,
    val isStrong: Boolean = false,
    val sample: Sample? = null,
    val isExtra: Boolean = false,
    val isSpoken: Boolean = false,
    val isHint: Boolean = false
)

/** Some paragraphs under a small heading, in the panel "About this data". */
class AboutSection(val title: String, val paragraphs: List<String>)

/** [words]: the key or what is picked. [about]: how to read it and where it is from, for the panel. [troubles]: what did not come or is not new. */
class Foot(val words: List<FootWord>, val about: List<AboutSection>, val troubles: Troubles)

/** [canTryAgain]: something did not come. */
class Troubles(val lines: List<String>, val canTryAgain: Boolean) {

    /** The service can refuse the 30-year averages for a day: that is said, but another try today would not help. */
    fun withRefused(context: Context, range: ChartPart<*>?): Troubles {
        if (range != ChartPart.NotAvailable) return this
        return Troubles(lines + context.getString(R.string.chart_failed, context.getString(R.string.chart_part_normal)), canTryAgain)
    }
}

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

/** What is to be said of a part, the same for all that are in the same state. [since]: when it was brought up to date last. */
private data class Trouble(val text: Int, val since: Instant? = null)

private fun troubleOf(part: ChartPart<*>?): Trouble? = when (part) {
    is ChartPart.Stored -> Trouble(R.string.chart_stored, part.asOf).takeIf { !part.isOnItsWay }
    is ChartPart.Loaded -> Trouble(R.string.chart_incomplete).takeIf { part.isIncomplete }
    ChartPart.Failed -> Trouble(R.string.chart_failed)
    ChartPart.NotAvailable, is ChartPart.Coming, null -> null
}

/** In a few words for each state: what has failed, is not whole, or was stored at the same time; what is on its way has the bar. [parts] have the texts of their names. */
fun troublesOf(context: Context, words: ChartWords, parts: List<Pair<ChartPart<*>?, Int>>): Troubles {
    val troubles = parts.mapNotNull { (part, name) -> troubleOf(part)?.let { it to context.getString(name) } }.groupBy({ it.first }, { it.second })
    val lines = troubles.map { (trouble, names) ->
        val named = names.joinToString(", ")
        if (trouble.since == null) context.getString(trouble.text, named) else context.getString(trouble.text, named, words.dayAndTime(trouble.since))
    }
    return Troubles(lines, parts.any { (part, _) -> part.hasFailed })
}

/** Whether [part] is as it is going to be, or had the time to be there. */
val ChartPart<*>?.hasCome: Boolean get() = this != null && !(this is ChartPart.Coming && !isLate)

/** [part] as a view sees it: it is only incomplete where something [isMissing] in what the view shows. */
fun <T> seenAs(part: ChartPart<T>?, isMissing: Boolean): ChartPart<T>? =
    if (part is ChartPart.Loaded && part.isIncomplete && !isMissing) part.copy(isIncomplete = false) else part

/** The paragraphs that there are, under the text [title]; null where there is none. */
fun sectionOf(context: Context, title: Int, vararg paragraphs: String?): AboutSection? =
    paragraphs.filterNotNull().takeIf { it.isNotEmpty() }?.let { AboutSection(context.getString(title), it) }

/** The names of the services, which their licences ask for, and the model of the forecast. */
fun servicesOf(context: Context, services: Collection<Int>, forecastOf: String?): AboutSection? = sectionOf(
    context, R.string.chart_info_services,
    services.joinToString(", ") { context.getString(it) }.ifEmpty { null },
    forecastOf?.let { context.getString(R.string.chart_forecast_of, it, context.getString(R.string.source_name_open_meteo)) }
)
