// Makes the four views of the charts screen in the colours of the theme, each by the button that shows it.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.graphics.drawable.GradientDrawable
import com.weatherapp.libre.R
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.databinding.ActivityChartsBinding
import com.weatherapp.theme.ColorPalette

/** [onPick]: another hour or day is picked. [onMonth]: another month is to be shown. */
fun chartsPages(
    context: Context,
    binding: ActivityChartsBinding,
    palette: ColorPalette,
    units: UnitSystem,
    onPick: () -> Unit,
    onMonth: () -> Unit
): Map<Int, ChartsPage> {
    binding.chartHours.setColours(palette.chart)
    binding.chartDays.setColours(palette.chart, palette.background)
    val month = binding.pageMonth
    month.chartMonth.setColours(palette.chart)
    month.viewMonthColours.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(palette.chart.cold, palette.chart.even, palette.chart.warm))
    for (arrow in listOf(month.btnMonthBefore, month.btnMonthAfter)) arrow.setColorFilter(palette.textPrimary)
    binding.pageScores.chartScores.setColours(palette.chart)
    for (text in listOf(month.tvMonthName, month.tvMonthSum, binding.pageScores.tvScoresTitle, binding.pageScores.tvScoresNone)) text.setTextColor(palette.textPrimary)
    for (text in listOf(month.tvMonthDays, month.tvMonthColder, month.tvMonthWarmer)) text.setTextColor(palette.textSecondary)

    return mapOf(
        R.id.btnViewHours to HoursPage(context, binding.chartHours, onPick),
        R.id.btnViewDays to DaysPage(context, binding.chartDays, units, onPick),
        R.id.btnViewMonth to MonthPage(context, month, units, onPick, onMonth),
        R.id.btnViewForecasts to ScoresPage(context, binding.pageScores, units)
    )
}
