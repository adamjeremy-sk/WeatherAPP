// The calendar of a month as a view: a tap picks a day.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.weatherapp.theme.ChartColors
import java.time.LocalDate

class MonthChartView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private val painter = MonthPainter(resources)
    private var colours: ChartColors? = null
    private var newPlot: ((ChartColors) -> MonthPlot)? = null
    private var plot: MonthPlot? = null

    var picked: LocalDate? = null
        private set

    var onPick: () -> Unit = {}

    init {
        isFocusable = true
    }

    fun setColours(colours: ChartColors) {
        this.colours = colours
        painter.setColours(colours)
        build()
    }

    fun show(table: MonthTable, words: ChartWords) {
        newPlot = { MonthPlot(table, width.toFloat(), height.toFloat(), words, painter, it) }
        build()
    }

    fun pick(date: LocalDate?) {
        if (date == picked) return
        picked = date
        onPick()
        invalidate()
    }

    private fun build() {
        val colours = colours
        plot = if (width > 0 && height > 0 && colours != null) newPlot?.invoke(colours) else null
        invalidate()
    }

    override fun getSuggestedMinimumHeight() = painter.leastHeight

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = build()

    override fun onDraw(canvas: Canvas) {
        painter.draw(canvas, plot ?: return, picked)
    }

    private fun dateAt(x: Float, y: Float): LocalDate? = plot?.run {
        if (y < top) null else table.indexAt(((y - top) / rowHeight).toInt(), (x / columnWidth).toInt().coerceIn(0, MonthTable.DAYS_A_WEEK - 1))?.let { table.days[it].date }
    }

    private val gestures = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = plot != null

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                val date = dateAt(e.x, e.y)
                pick(date.takeIf { it != picked })
                return true
            }
        }
    )

    override fun onTouchEvent(event: MotionEvent): Boolean = gestures.onTouchEvent(event) || super.onTouchEvent(event)

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val days = plot?.table?.days ?: return super.onKeyDown(keyCode, event)
        val step = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> -1L
            KeyEvent.KEYCODE_DPAD_RIGHT -> 1L
            else -> return super.onKeyDown(keyCode, event)
        }
        pick(picked?.plusDays(step)?.coerceIn(days.first().date, days.last().date) ?: days.first().date)
        return true
    }
}
