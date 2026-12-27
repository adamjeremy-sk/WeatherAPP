// Says how narrow a view can be before a word in it is broken.
package com.weatherapp.libre

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/** Its padding is part of it, its margins are not. A text can wrap between two words, but a word stays whole. */
fun View.narrowestWidth(): Int = when {
    visibility == View.GONE -> 0
    this is WholeWordsTextView -> compoundPaddingLeft + compoundPaddingRight + widestWord()
    this is TextView -> compoundPaddingLeft + compoundPaddingRight + widestWord()
    this is ViewGroup -> {
        val children = (0 until childCount).map(::getChildAt).filter { it.visibility != View.GONE }.map { it.narrowestWidth() + it.sideMargins() }
        val areInOneLine = this is LinearLayout && orientation == LinearLayout.HORIZONTAL
        paddingLeft + paddingRight + if (areInOneLine) children.sum() else children.maxOrNull() ?: 0
    }
    else -> maxOf(layoutParams?.width ?: 0, 0)
}

fun View.sideMargins(): Int = (layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.leftMargin + it.rightMargin } ?: 0
