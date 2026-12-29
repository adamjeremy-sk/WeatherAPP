// Draws a days chart: the normal band with the extremes behind the highs and lows, or bars for rain, snow and wind, and the names of the days.
package com.weatherapp.libre.charts.screen

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.util.TypedValue
import com.weatherapp.libre.R
import com.weatherapp.theme.ChartColors

/** No object is made while it draws. */
class DaysPainter(resources: Resources) {

    private val metrics = resources.displayMetrics
    private fun dp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, metrics)
    private fun sp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, metrics)

    val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sp(12f) }
    val strong = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(13f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val around = TextPaint(strong).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeWidth = dp(3.5f)
    }
    private val sentence = ChartSentence(resources)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thin = Paint().apply { strokeWidth = dp(0.75f) }
    private val extreme = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = dp(1.6f) }
    private val past = line(2.8f)
    private val ofModel = line(PaleLine.WIDTH_DP)
    private val coming = line(2f, dp(6f), dp(5f))
    private val edge = line(1f)
    private val bar = RectF()
    private val dp4 = dp(4f)

    private var colours: ChartColors? = null
    private var ground = 0

    /** Worked out once for a theme. */
    private var paleHigh = 0
    private var paleLow = 0

    private fun paleAlpha(colour: Int) = if (colour == colours?.high) paleHigh else paleLow

    private fun line(width: Float, vararg dashes: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(width)
        if (dashes.isNotEmpty()) pathEffect = DashPathEffect(dashes, 0f)
    }

    /** [ground]: what the chart stands on. */
    fun setColours(colours: ChartColors, ground: Int) {
        this.colours = colours
        this.ground = ground
        small.color = colours.label
        strong.color = colours.value
        extreme.color = colours.label
        paleHigh = PaleLine.alphaOf(colours.high, colours)
        paleLow = PaleLine.alphaOf(colours.low, colours)
        sentence.setColours(colours)
    }

    private val top = strong.textSize * 1.6f
    private val foot = small.textSize * 2.9f

    /** As high as a chart has to be, so that its lines can be told apart. */
    val leastHeight: Int get() = (dp(LEAST_DRAWING_DP) + top + foot).toInt()

    /** The room beside the drawing for the names. */
    fun area(width: Int, height: Int, words: ChartWords, measure: Measure, days: Int): PlotArea {
        val widest = listOf("-88°", "888", words.unit(measure)).maxOf(small::measureText)
        return PlotArea(widest + dp4 * 3, top, width - dp4, height - foot, days)
    }

    /** [picked] is -1 when no day is picked. */
    fun draw(canvas: Canvas, plot: DaysPlot, picked: Int) {
        val colours = colours ?: return
        val area = plot.area
        val isRain = plot.measure == Measure.PRECIPITATION
        val hasScale = plot.hasValues && (!isRain || plot.hasRain == true)
        if (hasScale) drawScaleTexts(canvas, plot)
        canvas.save()
        canvas.translate(area.left, 0f)
        if (plot.table.todayIndex >= 0) drawColumn(canvas, plot, plot.table.todayIndex, colours.today, isEdge = false)
        drawGrid(canvas, plot, colours, hasScale)
        if (plot.measure == Measure.TEMPERATURE) {
            drawTemperatures(canvas, plot, colours)
        } else if (hasScale) {
            for (i in plot.bars.indices) plot.bars[i]?.let { drawBar(canvas, plot, it, i, if (isRain) colours.rain else colours.happened) }
        }
        drawNames(canvas, plot)
        if (hasScale) for (i in plot.values.indices) drawNumber(canvas, plot.values[i], colours)
        if (picked >= 0) drawColumn(canvas, plot, picked, colours.value, isEdge = true)
        if (isRain && !hasScale && plot.table.isComplete) sentence.draw(canvas, area, 0f, if (plot.hasRain == false) R.string.chart_no_rain_days else R.string.chart_rain_not_known_days)
        canvas.restore()
    }

    private fun drawScaleTexts(canvas: Canvas, plot: DaysPlot) {
        for (i in plot.scaleTexts.indices) {
            val text = plot.scaleTexts[i]
            canvas.drawText(text, plot.area.left - dp4 * 1.5f - small.measureText(text), plot.scaleHeights[i] + small.textSize * 0.35f, small)
        }
        val unit = plot.words.unit(plot.measure)
        if (unit.isNotEmpty()) canvas.drawText(unit, dp4 / 2, strong.textSize, small)
    }

    private fun drawColumn(canvas: Canvas, plot: DaysPlot, day: Int, colour: Int, isEdge: Boolean) {
        val paint = if (isEdge) edge else fill
        paint.color = colour
        val inset = plot.dayWidth * 0.06f
        bar.set(day * plot.dayWidth + inset, plot.area.top - dp4, (day + 1) * plot.dayWidth - inset, plot.area.bottom + foot - dp4 / 2)
        canvas.drawRoundRect(bar, dp4 * 1.5f, dp4 * 1.5f, paint)
    }

    private fun drawGrid(canvas: Canvas, plot: DaysPlot, colours: ChartColors, hasScale: Boolean) {
        if (plot.normalBand != null) {
            fill.color = colours.normal
            canvas.drawPath(plot.normalBand, fill)
        }
        thin.color = colours.label
        thin.alpha = GRID_ALPHA
        if (hasScale) for (y in plot.scaleHeights) canvas.drawLine(0f, y, plot.area.width, y, thin)
        thin.alpha = MONTH_ALPHA
        for (i in plot.monthStarts.indices) canvas.drawLine(plot.monthStarts[i], 0f, plot.monthStarts[i], plot.area.bottom, thin)
    }

    private fun drawTemperatures(canvas: Canvas, plot: DaysPlot, colours: ChartColors) {
        val half = minOf(plot.dayWidth * 0.25f, dp4 * 2.5f)
        for (i in plot.warmest.indices) {
            drawTick(canvas, plot.middle(i), plot.warmestMarks[i], half)
            drawTick(canvas, plot.middle(i), plot.coldestMarks[i], half)
        }
        drawLine(canvas, plot, plot.highLines, colours.high)
        drawLine(canvas, plot, plot.lowLines, colours.low)
        for (i in plot.highs.indices) {
            drawPoint(canvas, plot.middle(i), plot.highs[i], colours.high, plot.isOfModel(i))
            drawPoint(canvas, plot.middle(i), plot.lows[i], colours.low, plot.isOfModel(i))
        }
    }

    private fun drawTick(canvas: Canvas, x: Float, y: Float, half: Float) {
        if (!y.isNaN()) canvas.drawLine(x - half, y, x + half, y, extreme)
    }

    private fun drawLine(canvas: Canvas, plot: DaysPlot, lines: DayLines, colour: Int) {
        canvas.save()
        canvas.translate(plot.dayWidth / 2, 0f)
        past.color = colour
        ofModel.color = colour
        ofModel.alpha = paleAlpha(colour)
        coming.color = colour
        lines.past.draw(canvas, past, 0f, plot.area.width)
        lines.ofModel.draw(canvas, ofModel, 0f, plot.area.width)
        lines.coming.draw(canvas, coming, 0f, plot.area.width)
        canvas.restore()
    }

    /** Of the model a small pale one. */
    private fun drawPoint(canvas: Canvas, x: Float, y: Float, colour: Int, isOfModel: Boolean) {
        if (y.isNaN()) return
        fill.color = ground
        canvas.drawCircle(x, y, dp4 * 1.25f, fill)
        fill.color = colour
        if (isOfModel) fill.alpha = paleAlpha(colour)
        canvas.drawCircle(x, y, dp4 * if (isOfModel) 0.6f else 0.95f, fill)
    }

    /** What was measured is full, what is the model's or forecast is paler inside the same edge; a gust stands on its wind. */
    private fun drawBar(canvas: Canvas, plot: DaysPlot, day: DayBar, index: Int, colour: Int) {
        val x = plot.middle(index)
        val half = minOf(plot.dayWidth * 0.32f, dp4 * 5)
        edge.color = colour
        if (!day.gust.isNaN()) {
            canvas.drawLine(x, day.top, x, day.gust, edge)
            canvas.drawLine(x - half / 2, day.gust, x + half / 2, day.gust, edge)
        }
        if (day.top >= plot.area.bottom) return
        bar.set(x - half, day.top, x + half, plot.area.bottom)
        fill.color = colour
        fill.alpha = if (day.isMeasured) HoursPainter.MEASURED_ALPHA else HoursPainter.MODEL_ALPHA
        canvas.drawRect(bar, fill)
        canvas.drawRect(bar, edge)
    }

    private fun drawNames(canvas: Canvas, plot: DaysPlot) {
        for (i in plot.monthNames.indices) drawMiddle(canvas, plot.monthNames[i], strong.textSize, strong)
        val names = plot.area.bottom + small.textSize * 1.3f
        for (i in plot.dayNames.indices) drawMiddle(canvas, plot.dayNames[i], names, if (i == 0) strong else small)
        for (i in plot.dayNumbers.indices) drawMiddle(canvas, plot.dayNumbers[i], names + small.textSize * 1.2f, if (i == 0) strong else small)
    }

    private fun drawMiddle(canvas: Canvas, name: PlacedText, y: Float, paint: TextPaint) = canvas.drawText(name.text, name.x - name.width / 2, y, paint)

    /** With the ground around it, so that a line does not go through it. */
    private fun drawNumber(canvas: Canvas, number: DayNumber, colours: ChartColors) {
        around.color = if (number.isOnBand) colours.normal else if (number.isToday) colours.today else ground
        drawMiddle(canvas, number.text, number.text.y, around)
        drawMiddle(canvas, number.text, number.text.y, strong)
    }

    private companion object {
        /** With letters at 200 % the chart and its key are then in sight together on a phone of 411 dp. */
        const val LEAST_DRAWING_DP = 130f
        const val GRID_ALPHA = 60
        const val MONTH_ALPHA = 160
    }
}
