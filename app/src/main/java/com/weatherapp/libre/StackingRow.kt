// A row whose parts go under each other when a word of one of them has no room beside the others, or large letters have too little.
package com.weatherapp.libre

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Side by side it is a horizontal [LinearLayout]. Under each other a part that has a weight gets the whole width, and one
 * whose content stands at its end begins at the start like the others.
 */
class StackingRow @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {

    /** What a part is like side by side. */
    private class Beside(val params: LayoutParams, val gravity: Int?)

    private val beside = mutableMapOf<View, Beside>()
    private var isStacked = false

    init {
        orientation = HORIZONTAL
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        val hasLimit = MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED
        val stacks = hasLimit && !fitSideBySide(room)
        if (stacks != isStacked) change(stacks)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun parts(): List<View> = (0 until childCount).map(::getChildAt).filter { it.visibility != GONE }

    private fun paramsBeside(part: View): LayoutParams = beside[part]?.params ?: part.layoutParams as LayoutParams

    private fun fitSideBySide(room: Int): Boolean {
        val (sharing, fixed) = parts().partition { paramsBeside(it).weight > 0f }
        val rest = room - fixed.sumOf { part ->
            val width = paramsBeside(part).width
            if (width < 0) part.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            paramsBeside(part).run { leftMargin + rightMargin } + if (width < 0) part.measuredWidth else width
        } - sharing.sumOf { paramsBeside(it).run { leftMargin + rightMargin } }
        // The words of two parts do not touch
        val gap = if (sharing.size > 1) resources.getDimensionPixelSize(R.dimen.section_gap) else 0
        val shares = sharing.sumOf { paramsBeside(it).weight.toDouble() }
        return rest >= 0 && sharing.all { part ->
            val share = (rest * paramsBeside(part).weight / shares).toInt()
            part.narrowestWidth() + gap <= share && !(context.hasLargerLetters && part.isSqueezedInto(share))
        }
    }

    /** Large letters in a narrow column: a text of three lines or more reads better in the whole width. */
    private fun View.isSqueezedInto(width: Int): Boolean {
        measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        return hasMoreThanTwoLines()
    }

    private fun View.hasMoreThanTwoLines(): Boolean = when {
        visibility == GONE -> false
        this is TextView -> lineCount > 2
        this is ViewGroup -> (0 until childCount).any { getChildAt(it).hasMoreThanTwoLines() }
        else -> false
    }

    private fun change(stacks: Boolean) {
        isStacked = stacks
        for ((place, part) in (0 until childCount).map(::getChildAt).withIndex()) {
            val was = beside.getOrPut(part) { Beside(LayoutParams(part.layoutParams as LayoutParams), (part as? LinearLayout)?.gravity) }
            part.layoutParams = LayoutParams(was.params).apply {
                if (!stacks) return@apply
                if (weight > 0f) width = LayoutParams.MATCH_PARENT
                weight = 0f
                marginStart = 0
                marginEnd = 0
                if (place > 0) topMargin += resources.getDimensionPixelSize(R.dimen.section_gap)
            }
            was.gravity?.let { (part as LinearLayout).gravity = if (stacks) Gravity.START else it }
        }
        orientation = if (stacks) VERTICAL else HORIZONTAL
    }
}
