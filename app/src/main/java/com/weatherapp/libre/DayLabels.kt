// Turns a forecast day into the label shown to the user.
package com.weatherapp.libre

import android.content.Context

fun dayLabel(context: Context, day: DayForecast): String = when (day.dayOffset) {
    0 -> context.getString(R.string.label_today)
    1 -> context.getString(R.string.option_tomorrow)
    null -> context.getString(R.string.label_day_n, day.index + 1)
    else -> day.dayOfWeek
}
