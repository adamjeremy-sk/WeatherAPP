// Draws an hours chart: its quiet ground, scale, lines or bars, the line of now, the names of days and hours, and the hour that is touched.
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
class HoursPainter(private val resources: Resources) {

    private fun dp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
    private fun sp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sp(12f) }
    val strong = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(13f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val sentence = ChartSentence(resources)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thin = Paint().apply { strokeWidth = dp(0.75f) }
    private val happened = line(2.8f)
    private val ofModel = line(PaleLine.WIDTH_DP)
    private val forecast = line(2f, dp(7f), dp(5f))
    private val before = line(1.6f, dp(3f), dp(4.5f))
    private val touched = line(1f, dp(2f), dp(3f))
    private val now = Paint().apply { strokeWidth = dp(1.5f) }
    private val bar = RectF()
    private val edge = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }

    private var colours: ChartColors? = null
    private val nowText = resources.getString(R.string.chart_now)
    private val nowWidth = strong.measureText(nowText)

    /** The ground around a number, so that a line behind it does not go through it. */
    private val around = TextPaint(strong).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeWidth = dp(3.5f)
    }

    private fun line(width: Float, vararg dashes: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(width)
        if (dashes.isNotEmpty()) pathEffect = DashPathEffect(dashes, 0f)
    }

    fun setColours(colours: ChartColors) {
        this.colours = colours
        small.color = colours.label
        strong.color = colours.value
        sentence.setColours(colours)
        happened.color = colours.happened
        ofModel.color = colours.happened
        ofModel.alpha = PaleLine.alphaOf(colours.happened, colours)
        forecast.color = colours.happened
        before.color = colours.before
        touched.color = colours.value
        now.color = colours.value
    }

    /** As high as a chart has to be, so that its lines can be told apart: with larger letters the page scrolls. */
    val leastHeight: Int get() = (dp(LEAST_DRAWING_DP) + strong.textSize * TOP_LINES + small.textSize * FOOT_LINES).toInt()

    /** The room for the names around the drawing in a view of this size. */
    fun area(width: Int, height: Int, words: ChartWords, measure: Measure): PlotArea {
        val widest = listOf("-88°", "888", words.unit(measure)).maxOf(small::measureText)
        return PlotArea(widest + dp(12f), strong.textSize * TOP_LINES, width - dp(4f), height - small.textSize * FOOT_LINES, HOURS_IN_SIGHT)
    }

    /** [scrolled]: how many pixels of the hours are left of the drawing. [touchedHour] is -1 when there is none. */
    fun draw(canvas: Canvas, plot: HoursPlot, scrolled: Float, touchedHour: Int, nowPosition: Float) {
        val colours = colours ?: return
        val area = plot.area
        val first = maxOf(0, (scrolled / area.hourWidth).toInt())
        val last = minOf(plot.table.hours.lastIndex, ((scrolled + area.width) / area.hourWidth).toInt())
        val isRain = plot.measure == Measure.PRECIPITATION
        val hasRain = if (isRain) plot.hasRain(first + 1, last) else true
        // An empty scale would say as little as no values at all
        val hasScale = plot.hasValues && hasRain == true
        if (hasScale) drawScaleTexts(canvas, plot)
        canvas.save()
        canvas.clipRect(area.left, 0f, area.right, canvas.height.toFloat())
        canvas.translate(area.left - scrolled, 0f)
        val right = scrolled + area.width
        drawGround(canvas, plot, colours, scrolled, right, hasScale)
        drawDays(canvas, plot, scrolled, right)
        if (isRain) {
            if (hasRain == true) for (i in first..minOf(last + 1, plot.table.hours.lastIndex)) drawBars(canvas, plot, colours, i)
        } else {
            if (plot.measure == Measure.WIND) drawGusts(canvas, plot, scrolled, right)
            plot.beforeLine.draw(canvas, before, scrolled, right)
            plot.forecastLine.draw(canvas, forecast, scrolled, right)
            plot.ofModelLine.draw(canvas, ofModel, scrolled, right)
            plot.happenedLine.draw(canvas, happened, scrolled, right)
        }
        around.color = groundOf(colours, plot.isNowAtNight)
        drawNow(canvas, plot, nowPosition * area.hourWidth)
        if (touchedHour >= 0) drawTouched(canvas, plot, colours, touchedHour)
        if (hasRain != true && plot.table.isComplete) sentence.draw(canvas, area, scrolled, if (hasRain == false) R.string.chart_no_rain else R.string.chart_rain_not_known)
        drawValues(canvas, plot, colours, scrolled, right, nowPosition * area.hourWidth, if (touchedHour >= 0) middleOf(plot, touchedHour) else Float.NaN)
        canvas.restore()
    }

    /** Inside the drawing, beside the line of now, and not on the line of the touched hour, whose value stands below in words. */
    private fun drawValues(canvas: Canvas, plot: HoursPlot, colours: ChartColors, left: Float, right: Float, now: Float, touched: Float) {
        for (i in plot.values.indices) {
            val value = plot.values[i]
            if (value.x < left || value.x > right || kotlin.math.abs(value.x - touched) < value.width) continue
            var start = value.x - value.width / 2
            if (start < now + dp6 && start + value.width > now - dp6) start = if (value.x >= now) now + dp6 else now - dp6 - value.width
            start = start.coerceIn(left + dp6 / 2, right - dp6 / 2 - value.width)
            val isOnNow = value.y < plot.area.top + strong.textSize * 2 && start < now + dp6 + nowWidth && start + value.width > now
            if (isOnNow) continue
            around.color = groundOf(colours, value.isAtNight)
            canvas.drawText(value.text, start, value.y, around)
            canvas.drawText(value.text, start, value.y, strong)
        }
    }

    private fun middleOf(plot: HoursPlot, hour: Int) = (if (plot.measure == Measure.PRECIPITATION) hour - 0.5f else hour.toFloat()) * plot.area.hourWidth

    private fun drawScaleTexts(canvas: Canvas, plot: HoursPlot) {
        for (i in plot.scaleTexts.indices) {
            val text = plot.scaleTexts[i]
            canvas.drawText(text, plot.area.left - dp6 - small.measureText(text), plot.scaleHeights[i] + small.textSize * 0.35f, small)
        }
        val unit = plot.words.unit(plot.measure)
        if (unit.isNotEmpty()) canvas.drawText(unit, dp6 / 2, strong.textSize, small)
    }

    private val dp6 = dp(6f)

    private fun groundOf(colours: ChartColors, isAtNight: Boolean) = if (isAtNight) colours.night else colours.day

    private fun drawGround(canvas: Canvas, plot: HoursPlot, colours: ChartColors, left: Float, right: Float, hasScale: Boolean) {
        val area = plot.area
        fill.color = colours.day
        canvas.drawRect(left, area.top, right, area.bottom, fill)
        fill.color = colours.night
        for (i in 0 until plot.nightEdges.size / 2) {
            val start = plot.nightEdges[i * 2]
            val end = plot.nightEdges[i * 2 + 1]
            if (end > left && start < right) canvas.drawRect(maxOf(start, left), area.top, minOf(end, right), area.bottom, fill)
        }
        thin.color = colours.label
        thin.alpha = GRID_ALPHA
        if (hasScale) for (y in plot.scaleHeights) canvas.drawLine(left, y, right, y, thin)
        for (i in plot.days.indices) canvas.drawLine(plot.days[i].start, area.top, plot.days[i].start, area.bottom, thin)
    }

    /** The name of a day stands in the middle of what is seen of it. */
    private fun drawDays(canvas: Canvas, plot: HoursPlot, left: Float, right: Float) {
        for (i in plot.days.indices) {
            val day = plot.days[i]
            val from = maxOf(day.start, left)
            val to = minOf(day.end, right)
            val room = to - from - dp6
            val isLong = day.longWidth <= room
            if (!isLong && day.shortWidth > room) continue
            canvas.drawText(if (isLong) day.long else day.short, (from + to - if (isLong) day.longWidth else day.shortWidth) / 2, strong.textSize, strong)
        }
        val y = plot.area.bottom + small.textSize * 1.35f
        var free = left
        for (i in plot.hourNames.indices) {
            val name = plot.hourNames[i]
            // The first one is moved in; one that is cut at the end, or has no room beside it, is left out
            val x = if (name.x >= left) maxOf(name.x - name.width / 2, left) else continue
            if (x < free || x + name.width > right) continue
            canvas.drawText(name.text, x, y, small)
            free = x + name.width + dp6
        }
    }

    private fun drawGusts(canvas: Canvas, plot: HoursPlot, left: Float, right: Float) {
        val width = plot.area.hourWidth
        thin.color = happened.color
        thin.alpha = GUST_ALPHA
        for (i in maxOf(0, (left / width).toInt())..minOf(plot.gusts.lastIndex, (right / width).toInt() + 1)) {
            val foot = plot.main(i)
            val top = plot.gusts[i]
            if (foot.isNaN() || top.isNaN() || top >= foot) continue
            canvas.drawLine(i * width, foot, i * width, top, thin)
            canvas.drawLine((i - 0.3f) * width, top, (i + 0.3f) * width, top, thin)
        }
    }

    private fun drawBars(canvas: Canvas, plot: HoursPlot, colours: ChartColors, hour: Int) {
        drawBar(canvas, plot, plot.happened[hour], hour, colours.rain, MEASURED_ALPHA)
        drawBar(canvas, plot, plot.modelRain[hour], hour, colours.rain, MODEL_ALPHA)
        drawBar(canvas, plot, plot.forecast[hour], hour, colours.rain, MODEL_ALPHA)
        val width = plot.area.hourWidth
        val height = plot.before[hour]
        if (height < plot.area.bottom) canvas.drawLine((hour - 0.95f) * width, height, (hour - 0.05f) * width, height, before)
    }

    private fun drawBar(canvas: Canvas, plot: HoursPlot, top: Float, hour: Int, colour: Int, alpha: Int) {
        if (top.isNaN() || top >= plot.area.bottom) return
        fill.color = colour
        fill.alpha = alpha
        bar.set((hour - 0.9f) * plot.area.hourWidth, top, (hour - 0.1f) * plot.area.hourWidth, plot.area.bottom)
        canvas.drawRect(bar, fill)
        edge.color = colour
        canvas.drawRect(bar, edge)
    }

    private fun drawNow(canvas: Canvas, plot: HoursPlot, x: Float) {
        canvas.drawLine(x, plot.area.top, x, plot.area.bottom, now)
        canvas.drawText(nowText, x + dp6, plot.area.top + strong.textSize, around)
        canvas.drawText(nowText, x + dp6, plot.area.top + strong.textSize, strong)
    }

    private fun drawTouched(canvas: Canvas, plot: HoursPlot, colours: ChartColors, hour: Int) {
        val x = middleOf(plot, hour)
        canvas.drawLine(x, plot.area.top, x, plot.area.bottom, touched)
        if (plot.measure == Measure.PRECIPITATION) return
        drawPoint(canvas, colours, x, plot.before[hour], before.color)
        drawPoint(canvas, colours, x, plot.main(hour), happened.color)
    }

    private fun drawPoint(canvas: Canvas, colours: ChartColors, x: Float, y: Float, colour: Int) {
        if (y.isNaN()) return
        fill.color = colours.night
        canvas.drawCircle(x, y, dp6 * 1.1f, fill)
        fill.color = colour
        canvas.drawCircle(x, y, dp6 * 0.8f, fill)
    }

    companion object {
        private const val HOURS_IN_SIGHT = 72
        private const val LEAST_DRAWING_DP = 150f

        /** Lines of text above and below the drawing, with the space around them. */
        const val TOP_LINES = 1.6f
        const val FOOT_LINES = 1.7f
        private const val GRID_ALPHA = 70
        private const val GUST_ALPHA = 220

        /** What was measured is drawn full; what is a model's, of the past or to come, paler inside the same edge. */
        const val MEASURED_ALPHA = 255
        const val MODEL_ALPHA = 110
    }
}
