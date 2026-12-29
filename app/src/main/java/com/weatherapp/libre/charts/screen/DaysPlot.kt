// Everything of the days chart that is worked out once for its size, values and units: lines, bars, scale and texts with their places.
package com.weatherapp.libre.charts.screen

import android.graphics.Path
import android.text.TextPaint
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

/** The bar of a day in pixels from the top of the view; [gust] is NaN where none is known. */
class DayBar(val top: Float, val gust: Float, val isMeasured: Boolean) {
    val highest get() = if (gust.isNaN()) top else gust
}

/** The highs or the lows as lines: measured, the model's own of days that have passed, and forecast. */
class DayLines(val past: ChartLine, val ofModel: ChartLine, val coming: ChartLine)

/** Positions are in pixels from the left edge of the drawing; a day has its middle at [middle]. */
class DaysPlot(
    val table: DaysTable,
    val measure: Measure,
    val words: ChartWords,
    val area: PlotArea,
    small: TextPaint,
    strong: TextPaint
) {
    val dayWidth = area.hourWidth

    fun middle(day: Int): Float = (day + 0.5f) * dayWidth

    private val days = table.days
    private val isTemperature = measure == Measure.TEMPERATURE

    private fun inUnits(value: Double?) = value?.let { words.inUnits(measure, it) }

    val scale: ValueScale = if (isTemperature) ofTemperatures(small, strong) else ValueScale.around(
        days.flatMap { day -> listOfNotNull(inUnits(day.bar(measure)), inUnits(day.gustKmh.takeIf { measure == Measure.WIND })) },
        fromZero = true, least = words.leastRange(measure)
    )

    /** As far as the extremes go, and so much beyond the highs and lows that their numbers have room. */
    private fun ofTemperatures(small: TextPaint, strong: TextPaint): ValueScale {
        val own = days.flatMap { listOfNotNull(inUnits(it.high), inUnits(it.low)) }
        val beside = days.flatMap { listOf(it.normal?.meanMax, it.normal?.meanMin, it.record?.high, it.record?.low) }.mapNotNull(::inUnits)
        val all = own + beside
        val lowest = all.minOrNull() ?: 0.0
        val highest = maxOf(all.maxOrNull() ?: 0.0, lowest + words.leastRange(measure))
        val edge = (highest - lowest) * EDGE
        // A number takes a share of the whole height, which the room at the ends makes larger: a few rounds settle it
        val share = minOf(strong.textSize * NUMBER_LINES / area.height, MOST_FOR_A_NUMBER)
        var low = lowest - edge
        var high = highest + edge
        repeat(ROUNDS) {
            val aNumber = (high - low) * share
            low = minOf(lowest - edge, (own.minOrNull() ?: lowest) - aNumber)
            high = maxOf(highest + edge, (own.maxOrNull() ?: highest) + aNumber)
        }
        return ValueScale.exactly(
            low, high,
            mostLines = (area.height / (small.textSize * 1.05f)).toInt().coerceIn(2, MOST_LINES)
        )
    }

    private fun yOf(value: Double): Float = area.bottom - scale.heightOf(value) * area.height

    private fun heights(value: (ChartDay) -> Double?) = FloatArray(days.size) { i -> inUnits(value(days[i]))?.let(::yOf) ?: Float.NaN }

    val highs = heights { it.high.takeIf { isTemperature } }
    val lows = heights { it.low.takeIf { isTemperature } }
    val warmest = heights { it.record?.high.takeIf { isTemperature } }
    val coldest = heights { it.record?.low.takeIf { isTemperature } }

    val bars: List<DayBar?> = days.map { day ->
        val value = inUnits(day.bar(measure)).takeUnless { isTemperature } ?: return@map null
        val gust = inUnits(day.gustKmh.takeIf { measure == Measure.WIND && it != null && it > (day.windKmh ?: 0.0) })
        DayBar(yOf(value), gust?.let(::yOf) ?: Float.NaN, day.origin(measure) == Origin.MEASURED || day.origin(measure) == Origin.FROM_HOURS)
    }

    private val lastPast = days.indexOfLast { !it.isForecast }

    /** A past day of the model, whose line is not joined to that of the measured ones. */
    fun isOfModel(day: Int): Boolean = days[day].origin == Origin.OF_MODEL

    /** Up to the last day that has passed, measured or of the model, and from it on, so that the line of the forecast meets them. */
    private fun split(heights: FloatArray): DayLines {
        fun through(takes: (Int) -> Boolean) = ChartLine.through(FloatArray(heights.size) { if (takes(it)) heights[it] else Float.NaN }, dayWidth)
        val hasComing = lastPast < heights.lastIndex && !heights[lastPast + 1].isNaN()
        return DayLines(
            past = through { it <= lastPast && !isOfModel(it) }, ofModel = through { it <= lastPast && isOfModel(it) },
            coming = through { it > lastPast || (it == lastPast && hasComing) }
        )
    }

    val highLines = split(highs)
    val lowLines = split(lows)

    /** The band between the normal high and low, null until they are there. */
    private val bandTop = heights { it.normal?.meanMax.takeIf { isTemperature } }
    private val bandFoot = heights { it.normal?.meanMin.takeIf { isTemperature } }
    val normalBand: Path? = if ((bandTop + bandFoot).any { it.isNaN() }) null else Path().apply {
        val top = bandTop
        val foot = bandFoot
        moveTo(0f, top.first())
        for (i in top.indices) lineTo(middle(i), top[i])
        lineTo(area.width, top.last())
        lineTo(area.width, foot.last())
        for (i in foot.indices.reversed()) lineTo(middle(i), foot[i])
        lineTo(0f, foot.first())
        close()
    }

    /** False while nothing is there: a scale without values would say something that is not known. */
    val hasValues = highs.any { !it.isNaN() } || lows.any { !it.isNaN() } || bars.any { it != null }

    /** Whether there is any rain or snow, or null when nothing is known of it. */
    val hasRain: Boolean? = bars.filterNotNull().let { known -> if (known.isEmpty()) null else known.any { it.top < area.bottom - NOTHING } }

    val scaleHeights = FloatArray(scale.lines.size) { yOf(scale.lines[it]) }
    val scaleTexts = scale.lines.map { words.onAxis(measure, it, scale.step) }

    /** Where a month begins, but for the first. */
    val monthStarts: List<Float> = days.indices.filter { it > 0 && days[it].date.dayOfMonth == 1 }.map { it * dayWidth }

    /** The name of each month over the days of it. */
    val monthNames: List<PlacedText> = days.indices.groupBy { days[it].date.withDayOfMonth(1) }.mapNotNull { (month, indices) ->
        val from = indices.first() * dayWidth
        val room = (indices.last() + 1) * dayWidth - from
        listOf(words.month(month), words.monthAlone(month)).map { it to strong.measureText(it) }.firstOrNull { it.second <= room }
            ?.let { (text, width) -> PlacedText(text, from + room / 2, 0f, width) }
    }

    /** The day of the month under each day, and over it the weekday, or "Today". Today has its place first. */
    val dayNumbers: List<PlacedText> = days.indices.map { i ->
        val text = String.format(Locale.getDefault(), "%d", days[i].date.dayOfMonth)
        i to PlacedText(text, middle(i), 0f, small.measureText(text))
    }.regular(small.textSize / 3)
    val dayNames: List<PlacedText> = days.indices.map { i ->
        val isToday = days[i].date == table.today
        val weekday = days[i].date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        // Where the word for today is wider than its column it would put out the names beside it: its ground marks it too
        val text = if (isToday) words.shortDay(days[i].date).takeIf { strong.measureText(it) <= dayWidth } ?: weekday else weekday
        val width = (if (isToday) strong else small).measureText(text)
        i to PlacedText(text, middle(i).coerceIn(width / 2, maxOf(width / 2, area.width - width / 2)), 0f, width)
    }.regular(small.textSize / 4)

    val values: List<DayNumber> = if (isTemperature) temperatures(strong) else amounts(strong)

    /** Every day, or every second or third counted from today, so that no two of them touch; today comes first. */
    private fun List<Pair<Int, PlacedText>>.regular(gap: Float): List<PlacedText> {
        val today = find { it.first == table.todayIndex }?.second
        val others = filter { it.second !== today }
        val step = stepFor(others.maxOfOrNull { it.second.width } ?: 0f, gap)
        return listOfNotNull(today) + others.filter { (i, name) ->
            (i - table.todayIndex) % step == 0 && (today == null || abs(name.x - today.x) >= (name.width + today.width) / 2 + gap)
        }.map { it.second }
    }

    private fun stepFor(width: Float, gap: Float): Int = maxOf(1, ceil((width + gap) / dayWidth).toInt())

    private fun number(day: Int, text: PlacedText, size: Float, coversMark: Boolean = false, isHigh: Boolean = true) = DayNumber(
        day, text, isOnBand = normalBand != null && text.y - size / 2 in bandTop[day]..bandFoot[day], isToday = day == table.todayIndex, coversMark, isHigh
    )

    /** The same days for highs and lows, so that a high is never without its low for want of room. */
    private fun temperatures(paint: TextPaint): List<DayNumber> {
        fun textOf(value: Double?) = value?.let { words.onChart(measure, it, isWhole = true) }
        val texts = days.map { textOf(it.high) to textOf(it.low) }
        val step = stepFor(texts.flatMap { listOfNotNull(it.first, it.second) }.maxOfOrNull(paint::measureText) ?: 0f, paint.textSize / 4)
        val shown = days.indices.filter { (it - table.todayIndex) % step == 0 }
            .flatMap { i -> listOfNotNull(texts[i].first?.let { Triple(i, true, it) }, texts[i].second?.let { Triple(i, false, it) }) }
        val wanted = shown.map { (day, isHigh, text) -> DayNumbers.Wanted(day, isHigh, paint.measureText(text)) }
        val places = DayNumbers(area, highs, lows, warmest, coldest, paint.textSize).place(wanted)
        return shown.indices.map { k ->
            val (day, isHigh, text) = shown[k]
            number(day, PlacedText(text, places[k].x, places[k].y, wanted[k].width), paint.textSize, places[k].coversMark, isHigh)
        }
    }

    /** The marks of the records, but for those that a number covers. */
    private fun marks(all: FloatArray, isHigh: Boolean) = FloatArray(all.size) { i ->
        val covered = values.any { it.coversMark && it.day == i && it.isHigh == isHigh }
        if (covered) Float.NaN else all[i]
    }

    val warmestMarks = marks(warmest, isHigh = true)
    val coldestMarks = marks(coldest, isHigh = false)

    /** Above each bar; where there is no room for all, the highest ones have theirs. */
    private fun amounts(paint: TextPaint): List<DayNumber> {
        val placed = mutableListOf<DayNumber>()
        val shown = days.indices.filter { bars[it] != null && bars[it]!!.top < area.bottom - NOTHING }.sortedBy { bars[it]!!.highest }
        for (i in shown) {
            val value = (if (bars[i]!!.gust.isNaN()) days[i].bar(measure) else days[i].gustKmh) ?: continue
            val text = words.onChart(measure, value, isWhole = false)
            val new = number(i, PlacedText(text, middle(i), bars[i]!!.highest - paint.textSize * 0.4f, paint.measureText(text)), paint.textSize)
            if (placed.none { abs(it.text.x - new.text.x) < (it.text.width + new.text.width) / 2 + paint.textSize / 5 }) placed += new
        }
        return placed
    }

    fun dayAt(x: Float): Int = (x / dayWidth).toInt().coerceIn(0, days.lastIndex)

    private companion object {
        /** In pixels. */
        const val NOTHING = 0.01f
        const val MOST_LINES = 7

        /** The room of a number beyond its point, in heights of its letters; and the most of the chart that it takes. */
        const val NUMBER_LINES = 1.9f
        const val MOST_FOR_A_NUMBER = 0.3f
        const val EDGE = 0.03
        const val ROUNDS = 12
    }
}
