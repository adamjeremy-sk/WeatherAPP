// Puts the columns of a row of a list under each other when the letters are so large that they do not fit side by side.
package com.weatherapp.libre

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
import androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
import androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET
import com.weatherapp.libre.databinding.ItemDayForecastBinding
import com.weatherapp.libre.databinding.ItemHourlyRowBinding
import com.weatherapp.libre.databinding.ItemSolarPhaseBinding

/** Above this scale of the letters a time or a range of times no longer has room beside the rest of its row. */
private const val LARGEST_SIDE_BY_SIDE = 1.3f
private const val LARGEST_BESIDE_LONG_NAMES = 1.15f

val Context.hasLargeLetters: Boolean get() = resources.configuration.fontScale > LARGEST_SIDE_BY_SIDE

/** For the names of a day and of a stage of the Moon, which have 11 letters or more in some languages. */
val Context.hasLargerLetters: Boolean get() = resources.configuration.fontScale > LARGEST_BESIDE_LONG_NAMES

/** For a row that is full with the usual letters already. */
val Context.hasMoreThanUsualLetters: Boolean get() = resources.configuration.fontScale > 1f

/** The column at the end of a row goes under the one before it. */
fun stackUnder(endColumn: LinearLayout, column: LinearLayout) {
    (endColumn.parent as ViewGroup).removeView(endColumn)
    endColumn.gravity = Gravity.START
    column.addView(endColumn)
}

/** The day and its date get a line of their own above the icon and the temperatures. */
fun stackDay(row: ItemDayForecastBinding) {
    row.layoutDayInfo.constrain {
        width = 0
        endToEnd = PARENT_ID
        bottomToBottom = UNSET
        bottomToTop = row.layoutTemps.id
    }
    row.ivWeatherIcon.constrain {
        startToEnd = UNSET
        startToStart = PARENT_ID
        topToTop = UNSET
        topToBottom = row.layoutDayInfo.id
    }
    row.layoutTemps.constrain {
        topToTop = UNSET
        topToBottom = row.layoutDayInfo.id
    }
}

/** The amount of rain of an hour goes under the time, and the weather in words under both and the temperature. */
fun stackHour(row: ItemHourlyRowBinding) {
    row.tvHourlyTime.constrain {
        width = ViewGroup.LayoutParams.WRAP_CONTENT
        bottomToBottom = row.tvHourlyTemp.id
    }
    row.layoutConditionCenter.constrain {
        startToEnd = UNSET
        startToStart = PARENT_ID
        endToStart = UNSET
        endToEnd = PARENT_ID
        topToTop = UNSET
        topToBottom = row.barrierHourHeadBottom.id
        marginStart = 0
        marginEnd = 0
    }
    row.tvHourlyPrecipPill.constrain {
        startToStart = PARENT_ID
        endToStart = UNSET
        topToTop = UNSET
        topToBottom = row.tvHourlyTime.id
        bottomToBottom = UNSET
    }
}

/** The range of a sun phase gets the whole width, under the name and the duration. */
fun stackRange(row: ItemSolarPhaseBinding) {
    row.tvPhaseName.constrain {
        endToStart = row.tvPhaseDuration.id
        marginEnd = row.root.resources.getDimensionPixelSize(R.dimen.section_gap)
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

/** The Moon's diameter and badges go under its stage, and the date takes the width that it needs, up to a third of the row. */
fun stackMoonDay(dayInfo: View, stageInfo: View, endInfo: LinearLayout) {
    dayInfo.constrain { width = ViewGroup.LayoutParams.WRAP_CONTENT }
    val widestDate = (WIDEST_DATE_DP * dayInfo.resources.displayMetrics.density).toInt()
    (0 until (dayInfo as ViewGroup).childCount).forEach { (dayInfo.getChildAt(it) as TextView).maxWidth = widestDate }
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

private const val WIDEST_DATE_DP = 112

private fun View.constrain(change: LayoutParams.() -> Unit) {
    layoutParams = (layoutParams as LayoutParams).apply(change)
}
