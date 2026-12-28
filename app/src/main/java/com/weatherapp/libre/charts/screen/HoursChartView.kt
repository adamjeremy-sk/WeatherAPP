// The hours chart as a view: it scrolls sideways through all hours, and a tap or a held finger picks one of them.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.OverScroller
import com.weatherapp.libre.ExpandCollapseHelper
import com.weatherapp.theme.ChartColors
import java.time.Instant
import java.time.temporal.ChronoUnit

/** A drag moves the hours; after a long press, or from the picked hour, it goes from hour to hour. */
class HoursChartView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private class Content(val table: HoursTable, val bands: List<LightBand>, val measure: Measure, val words: ChartWords)

    private val painter = HoursPainter(resources)
    private var content: Content? = null
    private var plot: HoursPlot? = null
    private var now: Instant = Instant.EPOCH

    /** Pixels of the hours that are left of the drawing. */
    private var scrolled = 0f

    /**
     * The first moment in sight. Only the user's moving changes it: a table that is still too short for it, because the
     * forecast has not come yet, does not. Null until the user has moved the hours: then it is yesterday's beginning.
     */
    var firstInSight: Instant? = null

    /** The hour that is picked, by its time. */
    var picked: Instant? = null
        private set

    /** Told when the user picks another hour or none. */
    var onPick: (ChartHour?) -> Unit = {}

    init {
        isFocusable = true
    }

    fun setColours(colours: ChartColors) {
        painter.setColours(colours)
        invalidate()
    }

    fun show(table: HoursTable, bands: List<LightBand>, measure: Measure, words: ChartWords) {
        content = Content(table, bands, measure, words)
        now = table.now
        plot = null
        prepare()
    }

    /** From a saved state. */
    fun pick(moment: Instant?) {
        picked = moment
        invalidate()
    }

    fun pickedHour(): ChartHour? = content?.table?.hours?.find { it.time == picked }

    private fun prepare() {
        val content = content ?: return
        if (width == 0 || height == 0) return
        val area = painter.area(width, height, content.words, content.measure)
        if (area.width <= 0 || area.height <= 0) return
        val new = HoursPlot(content.table, content.measure, content.words, content.bands, area, painter.small, painter.strong)
        val yesterday = new.table.dayStarts[1].second
        plot = new
        scrollToPixel((firstInSight?.let(new.table::positionOf) ?: yesterday) * area.hourWidth)
        invalidate()
    }

    override fun getSuggestedMinimumHeight() = painter.leastHeight

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        plot = null
        prepare()
    }

    override fun onDraw(canvas: Canvas) {
        val plot = plot ?: return
        val touched = picked?.let { ChronoUnit.HOURS.between(plot.table.start, it).toInt() }?.takeIf { it in plot.table.hours.indices } ?: -1
        painter.draw(canvas, plot, scrolled, touched, plot.table.positionOf(now))
    }

    // Moving

    private val scroller = OverScroller(context)

    private fun mostScrolled(plot: HoursPlot) = maxOf(0f, plot.contentWidth - plot.area.width)

    private fun scrollToPixel(x: Float) {
        val plot = plot ?: return
        scrolled = x.coerceIn(0f, mostScrolled(plot))
        invalidate()
    }

    private fun moveTo(x: Float) {
        scrollToPixel(x)
        firstInSight = plot?.run { table.start.plusMillis((scrolled / area.hourWidth * MILLIS_AN_HOUR).toLong()) }
    }

    override fun computeScroll() {
        if (!scroller.computeScrollOffset()) return
        moveTo(scroller.currX.toFloat())
        postInvalidateOnAnimation()
    }

    override fun canScrollHorizontally(direction: Int): Boolean {
        val plot = plot ?: return false
        return if (direction < 0) scrolled > 0 else scrolled < mostScrolled(plot)
    }

    // Picking

    private var isPicking = false

    private fun pickAt(x: Float) {
        val plot = plot ?: return
        pickHour(plot.hourAt(x - plot.area.left + scrolled))
    }

    private fun pickHour(hour: Int) {
        val plot = plot ?: return
        val new = plot.table.hours[hour.coerceIn(plot.table.hours.indices)]
        if (new.time != picked) {
            picked = new.time
            onPick(new)
        }
        // An hour at the edge draws the next ones in
        val x = plot.table.positionOf(new.time) * plot.area.hourWidth
        val edge = plot.area.hourWidth * 2
        if (x < scrolled + edge) moveTo(x - edge) else if (x > scrolled + plot.area.width - edge) moveTo(x + edge - plot.area.width)
        invalidate()
    }

    private fun unpick() {
        picked = null
        onPick(null)
        invalidate()
    }

    private fun isAtPicked(x: Float): Boolean {
        val plot = plot ?: return false
        val hour = picked ?: return false
        return kotlin.math.abs(plot.table.positionOf(hour) * plot.area.hourWidth - scrolled + plot.area.left - x) < HOLD_DP * resources.displayMetrics.density
    }

    private val gestures = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                scroller.forceFinished(true)
                isPicking = false
                return plot != null
            }

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                val before = picked
                pickAt(e.x)
                if (picked == before) unpick()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                isPicking = true
                parent?.requestDisallowInterceptTouchEvent(true)
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                pickAt(e.x)
            }

            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
                parent?.requestDisallowInterceptTouchEvent(true)
                if (e1 != null && isAtPicked(e1.x)) isPicking = true
                if (isPicking) pickAt(e2.x) else moveTo(scrolled + distanceX)
                return true
            }

            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                val plot = plot ?: return false
                if (isPicking || ExpandCollapseHelper.isReducedMotionEnabled(context)) return true
                scroller.fling(scrolled.toInt(), 0, -velocityX.toInt(), 0, 0, mostScrolled(plot).toInt(), 0, 0)
                postInvalidateOnAnimation()
                return true
            }
        }
    )

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val isHandled = gestures.onTouchEvent(event)
        // After a long press the detector says no more
        if (isPicking && event.actionMasked == MotionEvent.ACTION_MOVE) pickAt(event.x)
        return isHandled || super.onTouchEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val plot = plot ?: return super.onKeyDown(keyCode, event)
        val step = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> -1
            KeyEvent.KEYCODE_DPAD_RIGHT -> 1
            else -> return super.onKeyDown(keyCode, event)
        }
        val from = picked?.let(plot.table::positionOf)?.toInt() ?: plot.table.positionOf(now).toInt()
        pickHour(from + step)
        return true
    }

    private companion object {
        const val MILLIS_AN_HOUR = 3_600_000f

        /** So near to the line of the picked hour a finger takes hold of it. */
        const val HOLD_DP = 24f
    }
}
