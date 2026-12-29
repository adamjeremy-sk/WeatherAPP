// The thin bar of the charts screen that fills while requests are on their way, with a few words beside it.
package com.weatherapp.libre.charts.screen

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ProgressBar
import com.weatherapp.libre.ExpandCollapseHelper
import com.weatherapp.libre.R
import com.weatherapp.theme.ColorPalette

/** Its place is kept when it is not there, so that nothing moves. A screen reader hears of its beginning and its end; in between it can be asked. */
class LoadingBar @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private fun dp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics) }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thick = dp(4f)
    private val gap = dp(8f)

    /** What is shown now, null when nothing is on its way. */
    var state: BarState? = null
        private set

    /** The share that is drawn: it slides to that of [state]. */
    var drawnShare = 0f
        private set
    private var slide: ValueAnimator? = null

    init {
        visibility = INVISIBLE
        contentDescription = context.getString(R.string.chart_progress)
        isFocusable = true
    }

    fun setColours(palette: ColorPalette) {
        text.color = palette.chart.label
        fill.color = palette.chart.happened
        track.color = palette.chart.label
        track.alpha = TRACK_ALPHA
    }

    fun show(new: BarState?) {
        val before = state
        state = new
        visibility = if (new == null) INVISIBLE else VISIBLE
        if (new == null) {
            slide?.cancel()
            if (before != null) announceForAccessibility(context.getString(R.string.chart_progress_done))
            return
        }
        if (before == null) announceForAccessibility("$contentDescription, ${new.words}")
        // Another loading, or the countdown after the requests, begins where it is
        val isNew = before == null || before.isCountdown != new.isCountdown || new.share < before.share
        slideTo(new.share, jumps = isNew || ExpandCollapseHelper.isReducedMotionEnabled(context))
        invalidate()
    }

    private fun slideTo(share: Float, jumps: Boolean) {
        slide?.cancel()
        if (jumps || share == drawnShare) {
            drawnShare = share
            return
        }
        slide = ValueAnimator.ofFloat(drawnShare, share).apply {
            duration = SLIDE_MILLIS
            addUpdateListener {
                drawnShare = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        slide?.cancel()
        super.onDetachedFromWindow()
    }

    /** The longest words with a bar that can still be read. */
    val leastWidth: Int get() = (text.measureText(context.getString(R.string.chart_averages_minutes, 2, 48)) + gap + dp(LEAST_BAR_DP)).toInt()

    override fun getSuggestedMinimumHeight() = text.fontMetrics.run { (descent - ascent).toInt() + 1 }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), resolveSize(suggestedMinimumHeight, heightMeasureSpec))

    override fun onDraw(canvas: Canvas) {
        val state = state ?: return
        val end = width - text.measureText(state.words) - gap
        val middle = height / 2f
        canvas.drawRoundRect(0f, middle - thick / 2, end, middle + thick / 2, thick / 2, thick / 2, track)
        if (drawnShare > 0) canvas.drawRoundRect(0f, middle - thick / 2, end * drawnShare, middle + thick / 2, thick / 2, thick / 2, fill)
        canvas.drawText(state.words, end + gap, middle - (text.fontMetrics.ascent + text.fontMetrics.descent) / 2, text)
    }

    /** Changes in between are not told as they happen. */
    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = ProgressBar::class.java.name
        info.stateDescription = state?.words
    }

    private companion object {
        const val LEAST_BAR_DP = 60f
        const val TRACK_ALPHA = 70
        const val SLIDE_MILLIS = 200L
    }
}
