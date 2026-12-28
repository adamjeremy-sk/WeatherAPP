// The days chart as a view: all days are in sight, and a tap or a drag picks one of them.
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
import kotlin.math.abs

class DaysChartView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private val painter = DaysPainter(resources)
    private var newPlot: (() -> DaysPlot)? = null
    private var plot: DaysPlot? = null

    /** The day that is picked, by its date. */
    var picked: LocalDate? = null
        private set

    var onPick: () -> Unit = {}

    init {
        isFocusable = true
    }

    fun setColours(colours: ChartColors, ground: Int) {
        painter.setColours(colours, ground)
        invalidate()
    }

    fun show(table: DaysTable, measure: Measure, words: ChartWords) {
        newPlot = { DaysPlot(table, measure, words, painter.area(width, height, words, measure, table.days.size), painter.small, painter.strong) }
        build()
    }

    fun pick(date: LocalDate?) {
        if (date == picked) return
        picked = date
        onPick()
        invalidate()
    }

    private fun build() {
        plot = if (width > 0 && height > 0) newPlot?.invoke() else null
        invalidate()
    }

    override fun getSuggestedMinimumHeight() = painter.leastHeight

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = build()

    override fun onDraw(canvas: Canvas) {
        val plot = plot ?: return
        painter.draw(canvas, plot, plot.table.days.indexOfFirst { it.date == picked })
    }

    private fun dateAt(x: Float): LocalDate? = plot?.run { table.days[dayAt(x - area.left)].date }

    private val gestures = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = plot != null

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                val date = dateAt(e.x)
                pick(date.takeIf { it != picked })
                return true
            }

            /** Sideways it goes from day to day; up and down is for the page. */
            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
                if (e1 != null && abs(e2.x - e1.x) < abs(e2.y - e1.y)) return false
                parent?.requestDisallowInterceptTouchEvent(true)
                pick(dateAt(e2.x))
                return true
            }
        }
    )

    override fun onTouchEvent(event: MotionEvent): Boolean = gestures.onTouchEvent(event) || super.onTouchEvent(event)

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val days = plot?.table ?: return super.onKeyDown(keyCode, event)
        val step = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> -1L
            KeyEvent.KEYCODE_DPAD_RIGHT -> 1L
            else -> return super.onKeyDown(keyCode, event)
        }
        pick((picked ?: days.today).plusDays(step).coerceIn(days.days.first().date, days.days.last().date))
        return true
    }
}
