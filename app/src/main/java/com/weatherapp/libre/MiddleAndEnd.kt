// Puts a first view in the middle, and a second one beside it, or under it where it has no room beside.
package com.weatherapp.libre

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup

/** For exactly two views. The first one does not move when the second comes or goes, and an invisible second one keeps its room. */
class MiddleAndEnd @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {

    private val middle: View get() = getChildAt(0)
    private val end: View get() = getChildAt(1)
    private var isUnder = false
    private var widthBefore = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val anyHeight = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        for (view in listOf(middle, end)) view.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), anyHeight)
        // Once under it, it stays there until the phone is turned, else the page would jump with the length of the first one's words
        isUnder = (isUnder && width == widthBefore) || middle.measuredWidth / 2 + end.measuredWidth > width / 2
        widthBefore = width
        val height = if (isUnder) middle.measuredHeight + end.measuredHeight else maxOf(middle.measuredHeight, end.measuredHeight)
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val line = maxOf(middle.measuredHeight, end.measuredHeight)
        val middleLeft = (width - middle.measuredWidth) / 2
        place(middle, middleLeft, if (isUnder) 0 else (line - middle.measuredHeight) / 2)
        if (isUnder) {
            place(end, (width - end.measuredWidth) / 2, middle.measuredHeight)
        } else {
            val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
            place(end, if (isRtl) middleLeft - end.measuredWidth else middleLeft + middle.measuredWidth, (line - end.measuredHeight) / 2)
        }
    }

    private fun place(view: View, left: Int, top: Int) = view.layout(left, top, left + view.measuredWidth, top + view.measuredHeight)
}
