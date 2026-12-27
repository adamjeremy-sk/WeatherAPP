// Puts the columns of a row of a list under each other when the letters are so large that they do not fit side by side.
package com.weatherapp.libre

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
import androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
import androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET
import com.weatherapp.libre.databinding.ItemSolarPhaseBinding

/** Above this scale of the letters a time or a range of times no longer has room beside the rest of its row. */
private const val LARGEST_SIDE_BY_SIDE = 1.3f

val Context.hasLargeLetters: Boolean get() = resources.configuration.fontScale > LARGEST_SIDE_BY_SIDE

/** The column at the end of a row goes under the one before it. */
fun stackUnder(endColumn: LinearLayout, column: LinearLayout) {
    (endColumn.parent as ViewGroup).removeView(endColumn)
    endColumn.gravity = Gravity.START
    column.addView(endColumn)
}

/** The range of a sun phase gets the whole width, under the name and the duration. */
fun stackRange(row: ItemSolarPhaseBinding) {
    row.tvPhaseName.constrain {
        endToStart = row.tvPhaseDuration.id
        bottomToBottom = UNSET
        bottomToTop = row.tvPhaseTimeRange.id
    }
    row.tvPhaseTimeRange.gravity = Gravity.START
    row.tvPhaseTimeRange.constrain {
        width = 0
        startToStart = PARENT_ID
        endToStart = UNSET
        endToEnd = PARENT_ID
        topToTop = UNSET
        topToBottom = row.tvPhaseName.id
    }
    row.tvPhaseDuration.constrain {
        width = ViewGroup.LayoutParams.WRAP_CONTENT
        bottomToBottom = row.tvPhaseName.id
    }
}

/** The Moon's diameter and badges go under its stage, and the date takes the width that it needs. */
fun stackMoonDay(dayInfo: View, stageInfo: View, endInfo: LinearLayout) {
    dayInfo.constrain { width = ViewGroup.LayoutParams.WRAP_CONTENT }
    stageInfo.constrain {
        endToStart = UNSET
        endToEnd = PARENT_ID
        bottomToBottom = UNSET
        bottomToTop = endInfo.id
    }
    endInfo.gravity = Gravity.START
    endInfo.constrain {
        width = 0
        startToStart = stageInfo.id
        topToTop = UNSET
        topToBottom = stageInfo.id
    }
}

private fun View.constrain(change: LayoutParams.() -> Unit) {
    layoutParams = (layoutParams as LayoutParams).apply(change)
}
