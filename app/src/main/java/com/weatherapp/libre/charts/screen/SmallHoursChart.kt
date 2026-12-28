// The small chart on the main page: the temperature of the next two days, from the forecast that is there.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View
import com.weatherapp.theme.ChartColors

/** It has no scale, only the highest and the lowest of each day, and does not scroll. */
class SmallHoursChart @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private val painter = HoursPainter(resources)
    private var newPlot: (() -> HoursPlot)? = null
    private var plot: HoursPlot? = null

    fun setColours(colours: ChartColors) {
        painter.setColours(colours)
        invalidate()
    }

    fun show(table: HoursTable, bands: List<LightBand>, words: ChartWords) {
        newPlot = {
            val area = PlotArea(
                0f, painter.strong.textSize * HoursPainter.TOP_LINES, width.toFloat(), height - painter.small.textSize * HoursPainter.FOOT_LINES, table.hours.size - 1
            )
            HoursPlot(table, Measure.TEMPERATURE, words, bands, area, painter.small, painter.strong)
        }
        plot = null
        invalidate()
    }

    /** The letters have their own room, so that the drawing stays as high with larger ones. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val letters = painter.strong.textSize * HoursPainter.TOP_LINES + painter.small.textSize * HoursPainter.FOOT_LINES
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize((HEIGHT_DP * resources.displayMetrics.density + letters).toInt(), heightMeasureSpec)
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        plot = null
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0) return
        val plot = plot ?: newPlot?.invoke()?.also { plot = it } ?: return
        painter.draw(canvas, plot, 0f, -1, plot.table.positionOf(plot.table.now))
    }

    private companion object {
        const val HEIGHT_DP = 84f
    }
}
