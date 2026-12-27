// Puts the tiles of the current weather in two columns, or in one when a word of a tile has no room in half the width.
package com.weatherapp.libre

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup

/** The gap between two tiles is that between two rows of the main page. Two tiles beside each other are as high as the higher one. */
class TileGrid @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {

    private val gap = 2 * resources.getDimensionPixelSize(R.dimen.section_gap)
    private var columns = 2

    private fun lines(): List<List<View>> = (0 until childCount).map(::getChildAt).chunked(columns)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val inner = width - paddingLeft - paddingRight
        val half = (inner - gap) / 2
        columns = if ((0 until childCount).all { getChildAt(it).narrowestWidth() <= half }) 2 else 1

        val tileWidth = MeasureSpec.makeMeasureSpec(if (columns == 2) half else inner, MeasureSpec.EXACTLY)
        var height = paddingTop + paddingBottom - gap
        for (line in lines()) {
            line.forEach { it.measure(tileWidth, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)) }
            val highest = line.maxOf { it.measuredHeight }
            line.forEach { it.measure(tileWidth, MeasureSpec.makeMeasureSpec(highest, MeasureSpec.EXACTLY)) }
            height += highest + gap
        }
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        var lineTop = paddingTop
        for (line in lines()) {
            for ((column, tile) in line.withIndex()) {
                // The first column is at the right where the language is read from there.
                val isLeft = column == 0 == (layoutDirection == LAYOUT_DIRECTION_LTR)
                val tileLeft = if (isLeft || columns == 1) paddingLeft else width - paddingRight - tile.measuredWidth
                tile.layout(tileLeft, lineTop, tileLeft + tile.measuredWidth, lineTop + tile.measuredHeight)
            }
            lineTop += line.first().measuredHeight + gap
        }
    }
}
