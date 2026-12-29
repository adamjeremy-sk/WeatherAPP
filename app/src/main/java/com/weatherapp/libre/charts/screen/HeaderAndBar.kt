// Puts the loading bar where the header of the charts leaves room for it: beside the buttons of its last line, else under them.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import com.google.android.material.chip.ChipGroup

/** Its two children are the header, which goes to further lines where it has to, and the bar. The bar keeps its room whether it is seen or not. */
class HeaderAndBar @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {

    private val header get() = getChildAt(0) as ChipGroup
    private val bar get() = getChildAt(1) as LoadingBar
    private val side = (SIDE_DP * resources.displayMetrics.density).toInt()

    /** Where the bar begins in the last line of the header; -1 when it stands under it. */
    private var beside = -1

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        fun exactly(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        header.measure(exactly(width), free)
        val end = endOfTheLastLine(width) + side
        beside = if (width - side - end >= bar.leastWidth) end else -1
        bar.measure(exactly(if (beside >= 0) width - side - beside else width - 2 * side), free)
        setMeasuredDimension(width, header.measuredHeight + if (beside >= 0) 0 else bar.measuredHeight)
    }

    /** As the header itself does it: what has no room in a line begins the next. */
    private fun endOfTheLastLine(width: Int): Int {
        var end = header.paddingLeft
        for (child in (0 until header.childCount).map(header::getChildAt).filter { it.visibility != View.GONE }) {
            val isFirst = end == header.paddingLeft
            val start = if (isFirst) end else end + header.chipSpacingHorizontal
            end = if (!isFirst && start + child.measuredWidth > width - header.paddingRight) header.paddingLeft + child.measuredWidth else start + child.measuredWidth
        }
        return end
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        header.layout(0, 0, r - l, header.measuredHeight)
        val lastLine = (0 until header.childCount).map(header::getChildAt).filter { it.visibility != View.GONE }.maxOf { it.top } to header.measuredHeight
        val top = if (beside < 0) header.measuredHeight else (lastLine.first + lastLine.second - bar.measuredHeight) / 2
        val left = if (beside < 0) side else beside
        bar.layout(left, top, left + bar.measuredWidth, top + bar.measuredHeight)
    }

    private companion object {
        const val SIDE_DP = 12
    }
}
