// Draws a month as a calendar: a tile for each day with its high and low, coloured by how far it was from normal.
package com.weatherapp.libre.charts.screen

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.util.TypedValue
import androidx.core.graphics.ColorUtils
import com.weatherapp.theme.ChartColors
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/** The texts of a day with their widths, and the colour of its tile. [isOfModel]: they are the model's own for a day that has passed. */
class MonthTile(val number: String, val high: String?, val highWidth: Float, val low: String?, val lowWidth: Float, val colour: Int, val isOfModel: Boolean = false)

/** Everything of the calendar that is worked out once for its size, values and units. */
class MonthPlot(val table: MonthTable, width: Float, height: Float, private val words: ChartWords, painter: MonthPainter, colours: ChartColors) {
    val top = painter.small.textSize * 1.5f
    val columnWidth = width / MonthTable.DAYS_A_WEEK
    val rowHeight = (height - top) / table.weeks

    val weekdays = table.weekdays.map { day ->
        listOf(TextStyle.SHORT_STANDALONE, TextStyle.NARROW_STANDALONE).map { day.getDisplayName(it, Locale.getDefault()) }
            .let { names -> names.firstOrNull { painter.small.measureText(it) < columnWidth } ?: names.last() }
    }
    val weekdayWidths = weekdays.map(painter.small::measureText)

    private fun whole(celsius: Double?) = celsius?.let { words.onChart(Measure.TEMPERATURE, it, isWhole = true) }

    /** Less than 1 where the day and its high have no room beside each other: then the letters of all tiles are smaller. */
    val letters: Float = minOf(1f, table.days.maxOfOrNull { painter.small.measureText("30") + painter.strong.measureText(whole(it.high).orEmpty()) }?.let { (columnWidth - painter.edges) / it } ?: 1f)

    val tiles = table.days.map { day ->
        val high = whole(day.high)
        val low = whole(day.low)
        MonthTile(
            String.format(Locale.getDefault(), "%d", day.date.dayOfMonth),
            high, (high?.let(painter.strong::measureText) ?: 0f) * letters, low, (low?.let(painter.small::measureText) ?: 0f) * letters, tileColour(colours, day.fromNormal),
            isOfModel = day.origin == Origin.OF_MODEL
        )
    }

    companion object {
        /** So many degrees Celsius from normal have the full colour. */
        const val FULL_COLOUR_AT = 9.0

        fun tileColour(colours: ChartColors, fromNormal: Double?): Int {
            if (fromNormal == null) return colours.even
            val share = minOf(1.0, abs(fromNormal) / FULL_COLOUR_AT).toFloat()
            // Rounding can leave the mixture a little translucent
            return ColorUtils.setAlphaComponent(ColorUtils.blendARGB(colours.even, if (fromNormal > 0) colours.warm else colours.cold, share), 0xFF)
        }
    }
}

/** No object is made while it draws. */
class MonthPainter(resources: Resources) {

    private val metrics = resources.displayMetrics
    private fun dp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, metrics)
    private fun sp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, metrics)

    val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sp(12f) }
    val strong = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(14f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dashes = DashPathEffect(floatArrayOf(dp(3f), dp(3f)), 0f)
    private val tile = RectF()
    private val gap = dp(1.5f)
    private val corner = dp(6f)
    private val inset = dp(5f)

    /** The space at both sides of a tile and between its texts. */
    val edges = inset * 3

    private val smallSize = small.textSize
    private val strongSize = strong.textSize
    private var colours: ChartColors? = null

    fun setColours(colours: ChartColors) {
        this.colours = colours
        small.color = colours.value
        strong.color = colours.value
    }

    /** Six weeks are the most that a month can touch. */
    val leastHeight: Int get() = (small.textSize * 1.5f + 6 * ((strong.textSize + small.textSize) * 1.25f + gap * 2)).toInt()

    fun draw(canvas: Canvas, plot: MonthPlot, picked: LocalDate?) {
        val colours = colours ?: return
        for (i in plot.weekdays.indices) canvas.drawText(plot.weekdays[i], (i + 0.5f) * plot.columnWidth - plot.weekdayWidths[i] / 2, small.textSize * 1.05f, small)
        small.textSize = smallSize * plot.letters
        strong.textSize = strongSize * plot.letters
        for (i in plot.tiles.indices) drawTile(canvas, plot, i, colours, isPicked = plot.table.days[i].date == picked)
        small.textSize = smallSize
        strong.textSize = strongSize
    }

    /** The number of the day at the start; high over low at the end. Today has a frame, a forecast a dashed one. */
    private fun drawTile(canvas: Canvas, plot: MonthPlot, index: Int, colours: ChartColors, isPicked: Boolean) {
        val day = plot.table.days[index]
        val texts = plot.tiles[index]
        val x = plot.table.columnOf(index) * plot.columnWidth
        val y = plot.top + plot.table.weekOf(index) * plot.rowHeight
        tile.set(x + gap, y + gap, x + plot.columnWidth - gap, y + plot.rowHeight - gap)
        if (texts.high != null || !day.isForecast) {
            fill.color = texts.colour
            canvas.drawRoundRect(tile, corner, corner, fill)
        }
        val isToday = day.date == plot.table.table.today
        if (isToday || isPicked || day.isForecast) {
            edge.color = if (isToday || isPicked) colours.value else colours.label
            edge.strokeWidth = if (isPicked) gap * 1.8f else if (isToday) gap * 1.2f else gap * 0.6f
            edge.pathEffect = if (isToday || isPicked) null else dashes
            tile.inset(edge.strokeWidth / 2, edge.strokeWidth / 2)
            canvas.drawRoundRect(tile, corner, corner, edge)
        }
        val lines = strong.textSize + small.textSize * 1.15f
        val first = y + (plot.rowHeight - lines) / 2 + strong.textSize * 0.9f
        canvas.drawText(texts.number, x + inset, first, small)
        val end = x + plot.columnWidth - inset
        // What the model has for a day that nobody measured is paler
        strong.color = if (texts.isOfModel) colours.label else colours.value
        small.color = strong.color
        if (texts.high != null) canvas.drawText(texts.high, end - texts.highWidth, first, strong)
        if (texts.low != null) canvas.drawText(texts.low, end - texts.lowWidth, first + small.textSize * 1.2f, small)
        small.color = colours.value
    }
}
