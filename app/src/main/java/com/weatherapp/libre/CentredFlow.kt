// Puts its parts beside each other in the middle, and those that have no room there on a line of their own, in the middle too.
package com.weatherapp.libre

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.TextView

/** The margins at the start and the end of a part are the gap to the next one. A text without letters takes no room. */
class CentredFlow @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {

    private var lines: List<List<View>> = emptyList()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val room = width - paddingLeft - paddingRight
        val parts = (0 until childCount).map(::getChildAt).filter { it.visibility != GONE && (it as? TextView)?.text?.isEmpty() != true }
        val lines = mutableListOf<MutableList<View>>()
        var used = 0
        for (part in parts) {
            part.measure(MeasureSpec.makeMeasureSpec(room - part.sideMargins(), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            if (lines.isEmpty() || used + part.wholeWidth() > room) {
                lines += mutableListOf<View>()
                used = 0
            }
            lines.last() += part
            used += part.wholeWidth()
        }
        this.lines = lines
        setMeasuredDimension(width, resolveSize(maxOf(paddingTop + paddingBottom + lines.sumOf { it.height() }, suggestedMinimumHeight), heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        var lineTop = paddingTop + (height - paddingTop - paddingBottom - lines.sumOf { it.height() }) / 2
        for (line in lines) {
            var start = (width - line.sumOf { it.wholeWidth() }) / 2
            for (part in if (layoutDirection == LAYOUT_DIRECTION_RTL) line.asReversed() else line) {
                val partLeft = start + (part.layoutParams as MarginLayoutParams).leftMargin
                val partTop = lineTop + (line.height() - part.measuredHeight) / 2
                part.layout(partLeft, partTop, partLeft + part.measuredWidth, partTop + part.measuredHeight)
                start += part.wholeWidth()
            }
            lineTop += line.height()
        }
    }

    private fun View.wholeWidth(): Int = measuredWidth + sideMargins()

    private fun List<View>.height(): Int = maxOf { it.measuredHeight }

    override fun generateLayoutParams(attrs: AttributeSet?): LayoutParams = MarginLayoutParams(context, attrs)

    override fun generateDefaultLayoutParams(): LayoutParams = MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

    override fun generateLayoutParams(params: LayoutParams): LayoutParams = MarginLayoutParams(params)

    override fun checkLayoutParams(params: LayoutParams?): Boolean = params is MarginLayoutParams
}
