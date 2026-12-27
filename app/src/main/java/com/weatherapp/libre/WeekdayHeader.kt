// Names the days of the week above the lunar calendar in the app's language, with the platform's short names.
package com.weatherapp.libre

import android.view.View
import android.widget.TextView
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private val WEEKDAY_VIEWS = mapOf(
    DayOfWeek.SUNDAY to R.id.tvLunarDaySun,
    DayOfWeek.MONDAY to R.id.tvLunarDayMon,
    DayOfWeek.TUESDAY to R.id.tvLunarDayTue,
    DayOfWeek.WEDNESDAY to R.id.tvLunarDayWed,
    DayOfWeek.THURSDAY to R.id.tvLunarDayThu,
    DayOfWeek.FRIDAY to R.id.tvLunarDayFri,
    DayOfWeek.SATURDAY to R.id.tvLunarDaySat
)

/** Writes the names into the header under [root]: "Sun", and "Dim" where the platform has "dim.". */
fun nameWeekdays(root: View) {
    for ((day, id) in WEEKDAY_VIEWS) root.findViewById<TextView>(id)?.text = shortName(day)
}

private fun shortName(day: DayOfWeek): String {
    val locale = Locale.getDefault()
    return day.getDisplayName(TextStyle.SHORT, locale).trimEnd('.').replaceFirstChar { it.titlecase(locale) }
}
