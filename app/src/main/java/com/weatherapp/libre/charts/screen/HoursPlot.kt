// Everything of the hours chart that is worked out once for its size, values and units, so that drawing it only draws: lines, scale and texts with their places.
package com.weatherapp.libre.charts.screen

import android.text.TextPaint

/** A text that is written at [x], in pixels from the first hour, and at the height [y] of its base line. */
class PlacedText(val text: String, val x: Float, val y: Float, val width: Float, val isAtNight: Boolean = false)

/** A day above the chart: its long name where there is room, else the short one. */
class DayName(val start: Float, val end: Float, val long: String, val longWidth: Float, val short: String, val shortWidth: Float)

/** The edges of the drawing in the view. An hour is so wide that [hoursInSight] have room. */
class PlotArea(val left: Float, val top: Float, val right: Float, val bottom: Float, hoursInSight: Int) {
    val width = right - left
    val height = bottom - top
    val hourWidth = width / hoursInSight
}

class HoursPlot(
    val table: HoursTable,
    val measure: Measure,
    val words: ChartWords,
    private val nights: List<Night>,
    val area: PlotArea,
    small: TextPaint,
    strong: TextPaint
) {
    val contentWidth = table.hours.size * area.hourWidth

    private fun inUnits(value: Double?) = value?.let { words.inUnits(measure, it) }

    val scale: ValueScale = ValueScale.around(
        table.hours.flatMap { hour ->
            listOfNotNull(
                inUnits(hour.value(measure)), inUnits(hour.before?.of(measure)),
                inUnits(hour.modelPrecipitation.takeIf { measure == Measure.PRECIPITATION }), inUnits(gust(hour))
            )
        },
        fromZero = measure != Measure.TEMPERATURE, least = words.leastRange(measure)
    )

    private fun gust(hour: ChartHour): Double? = if (measure == Measure.WIND) (hour.happened ?: hour.forecast)?.gustKmh else null

    /** Pixels from the top of the view; NaN where the value is not known. */
    private fun heights(value: (ChartHour) -> Double?) = FloatArray(table.hours.size) { i ->
        inUnits(value(table.hours[i]))?.let(::yOf) ?: Float.NaN
    }

    private fun yOf(value: Double): Float = area.bottom - scale.heightOf(value) * area.height

    val happened = heights { if (measure == Measure.PRECIPITATION) it.measuredPrecipitation else it.happened?.of(measure).takeIf { _ -> it.isMeasured } }

    /** What the model has for hours that nobody measured; its rain are bars of their own. */
    val ofModel = heights { it.happened?.of(measure).takeIf { _ -> !it.isMeasured && measure != Measure.PRECIPITATION } }
    val before = heights { it.before?.of(measure) }
    val gusts = heights(::gust)
    val modelRain = heights { hour -> hour.modelPrecipitation.takeIf { measure == Measure.PRECIPITATION } }

    /** From the last hour that has happened on, so that the two lines meet. */
    val forecast: FloatArray = heights { it.forecast?.of(measure) }.also { line ->
        val last = happened.indices.lastOrNull { !past(it).isNaN() } ?: -1
        if (measure != Measure.PRECIPITATION && last >= 0 && last + 1 < line.size && !line[last + 1].isNaN()) line[last] = past(last)
    }

    private fun past(hour: Int): Float = if (happened[hour].isNaN()) ofModel[hour] else happened[hour]

    /** The value of an hour that has happened, else its forecast. */
    fun main(hour: Int): Float = past(hour).let { if (it.isNaN()) forecast[hour] else it }

    val happenedLine = ChartLine.through(happened, area.hourWidth)
    val ofModelLine = ChartLine.through(ofModel, area.hourWidth)
    val beforeLine = ChartLine.through(before, area.hourWidth)
    val forecastLine = ChartLine.through(forecast, area.hourWidth)

    /** The left and the right edge of each night, one after the other. */
    val nightEdges = FloatArray(nights.size * 2) { i -> table.positionOf(nights[i / 2].run { if (i % 2 == 0) start else end }) * area.hourWidth }

    /** False while nothing is there: a scale without values would say something that is not known. */
    val hasValues = listOf(happened, ofModel, before, forecast, modelRain).any { line -> line.any { !it.isNaN() } }

    val isNowAtNight: Boolean = nights.any { table.now in it }

    val scaleHeights = FloatArray(scale.lines.size) { yOf(scale.lines[it]) }
    val scaleTexts = scale.lines.map { words.onAxis(measure, it, scale.step) }

    val days: List<DayName> = table.dayStarts.zipWithNext().map { (day, next) ->
        val (long, short) = words.day(day.first) to words.shortDay(day.first)
        DayName(day.second * area.hourWidth, next.second * area.hourWidth, long, strong.measureText(long), short, strong.measureText(short))
    }

    val hourNames: List<PlacedText> = hourNames(small)

    val values: List<PlacedText> = valuesToName(strong)

    /** Every six hours by the clock, or every twelve or twenty-four where the names have no room. */
    private fun hourNames(paint: TextPaint): List<PlacedText> {
        val zone = table.place.zone
        fun every(step: Int) = table.hours.withIndex()
            .filter { (_, hour) -> hour.time.atZone(zone).run { this.hour % step == 0 && minute == 0 } }
            .map { (i, hour) -> words.hourOnAxis(hour).let { PlacedText(it, i * area.hourWidth, 0f, paint.measureText(it)) } }
        return listOf(6, 12, 24).map(::every).firstOrNull { names ->
            (names.maxOfOrNull { it.width } ?: 0f) + paint.textSize < (names.getOrNull(1)?.let { it.x - names[0].x } ?: Float.MAX_VALUE)
        }.orEmpty()
    }

    /** The values at which the line turns for some hours, where there is room: high and low temperatures, else the high ones alone. */
    private fun valuesToName(paint: TextPaint): List<PlacedText> {
        val shown = FloatArray(table.hours.size) { i -> listOf(main(i), modelRain[i]).firstOrNull { !it.isNaN() } ?: Float.NaN }
        val places = LabelPlaces(shown, before, area, paint.textSize, isBars = measure == Measure.PRECIPITATION)
        val placed = mutableListOf<PlacedText>()
        for (i in shown.indices) {
            val isTop = turnsAt(shown, i, 1)
            val isFoot = measure == Measure.TEMPERATURE && turnsAt(shown, i, -1)
            if (isTop == isFoot || (measure != Measure.TEMPERATURE && shown[i] >= area.bottom)) continue
            place(i, shown[i], isTop, paint, places)?.takeIf { new -> placed.none { it.touches(new, paint.textSize) } }?.let { placed += it }
        }
        return placed
    }

    /** Whether nothing near is higher ([sign] 1) or lower (-1) than the hour [i]; of equal ones the first counts. Not at the ends of the line. */
    private fun turnsAt(shown: FloatArray, i: Int, sign: Int): Boolean {
        if (shown[i].isNaN() || i < 1 || i >= shown.lastIndex || shown[i - 1].isNaN() || shown[i + 1].isNaN()) return false
        return (maxOf(0, i - NEAR_HOURS)..minOf(shown.lastIndex, i + NEAR_HOURS)).all { other ->
            val lower = (shown[other] - shown[i]) * sign
            shown[other].isNaN() || lower > 0 || (lower == 0f && other >= i)
        }
    }

    private fun place(i: Int, height: Float, isAbove: Boolean, paint: TextPaint, places: LabelPlaces): PlacedText? {
        val hour = table.hours[i]
        val value = hour.value(measure) ?: hour.modelPrecipitation ?: return null
        val text = words.onChart(measure, value, (hour.happened ?: hour.forecast)?.isWholeDegrees == true)
        val x = (if (measure == Measure.PRECIPITATION) i - 0.5f else i.toFloat()) * area.hourWidth
        val width = paint.measureText(text)
        return PlacedText(text, x, places.baseLine(x, width, height, isAbove), width, isAtNight = nights.any { hour.time in it })
    }

    private fun PlacedText.touches(other: PlacedText, size: Float) =
        kotlin.math.abs(x - other.x) < (width + other.width) / 2 + size / 3 && kotlin.math.abs(y - other.y) < size * 1.1f

    /** The hour under [x], a place in pixels from the first hour. Rain fell in the hour before its time. */
    fun hourAt(x: Float): Int {
        val position = x / area.hourWidth
        val hour = if (measure == Measure.PRECIPITATION) kotlin.math.ceil(position) else Math.round(position).toFloat()
        return hour.toInt().coerceIn(0, table.hours.lastIndex)
    }

    /** Whether any rain or snow is known of in the hours from [first] to [last], or null when nothing at all is known of them. */
    fun hasRain(first: Int, last: Int): Boolean? {
        var isKnown = false
        for (i in maxOf(0, first)..minOf(table.hours.lastIndex, last)) {
            for (line in rainLines) {
                if (line[i].isNaN()) continue
                if (line[i] < area.bottom - NOTHING) return true
                isKnown = true
            }
        }
        return if (isKnown) false else null
    }

    private val rainLines = arrayOf(happened, modelRain, forecast, before)

    private companion object {
        /** In pixels. */
        const val NOTHING = 0.01f

        const val NEAR_HOURS = 5
    }
}
