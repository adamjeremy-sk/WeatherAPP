// Puts a second view beside a text when the text still fits on one line there, and else under it.
package com.weatherapp.libre

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup

/** For exactly two views. Beside the text the second one stands at the end of the line, or follows it (`secondFollows`); under it, at its start. */
class SideOrBelowLayout @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {

    private val text: View get() = getChildAt(0)
    private val second: View get() = getChildAt(1)
    private var isBelow = false
    private val follows: Boolean
    private val gap: Int

    init {
        val values = context.obtainStyledAttributes(attrs, R.styleable.SideOrBelowLayout)
        follows = values.getBoolean(R.styleable.SideOrBelowLayout_secondFollows, false)
        gap = values.getDimensionPixelSize(R.styleable.SideOrBelowLayout_gapBeside, 0)
        values.recycle()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val anyHeight = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        fun measure(view: View, size: Int, mode: Int) = view.measure(MeasureSpec.makeMeasureSpec(size, mode), anyHeight)

        val hasSecond = second.visibility != GONE
        if (hasSecond) measure(second, width, MeasureSpec.AT_MOST)
        val secondWidth = if (hasSecond) second.measuredWidth + gap else 0
        measure(text, 0, MeasureSpec.UNSPECIFIED) // on one line
        isBelow = hasSecond && text.measuredWidth + secondWidth > width
        if (follows && hasSecond) {
            if (isBelow) measure(second, width, MeasureSpec.EXACTLY) else measure(second, width - gap - text.measuredWidth, MeasureSpec.EXACTLY)
        }
        measure(text, if (isBelow) width else if (follows) text.measuredWidth else width - secondWidth, MeasureSpec.EXACTLY)

        val secondHeight = if (hasSecond) second.measuredHeight else 0
        val height = if (isBelow) text.measuredHeight + secondHeight else maxOf(text.measuredHeight, secondHeight)
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val textTop = if (isBelow) 0 else (height - text.measuredHeight) / 2
        place(text, 0, textTop)
        if (second.visibility == GONE) return
        if (isBelow) place(second, 0, text.measuredHeight) else place(second, width - second.measuredWidth, (height - second.measuredHeight) / 2)
    }

    /** [start] is counted from the right where the language is read from there. */
    private fun place(view: View, start: Int, top: Int) {
        val left = if (layoutDirection == LAYOUT_DIRECTION_RTL) width - start - view.measuredWidth else start
        view.layout(left, top, left + view.measuredWidth, top + view.measuredHeight)
    }
}
