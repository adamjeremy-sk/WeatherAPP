// The name of each section of the main page, for its row and for Organize Menu, and the picture of its row.
package com.weatherapp.libre

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

@StringRes
fun InlineSubTab.nameRes(): Int = when (this) {
    InlineSubTab.CURRENT -> R.string.subtab_current_weather
    InlineSubTab.HOURLY -> R.string.subtab_hourly_dropdown
    InlineSubTab.SEVEN_DAY -> R.string.title_seven_day_forecast
    InlineSubTab.NATURAL_LIGHT -> R.string.subtab_natural_light_dropdown
    InlineSubTab.DARK_SKY -> R.string.subtab_dark_sky_dropdown
    InlineSubTab.NIGHT_VISIBILITY -> R.string.subtab_night_vis_dropdown
    InlineSubTab.SOLUNAR -> R.string.subtab_solunar_dropdown
    InlineSubTab.LUNAR_CALENDAR -> R.string.title_lunar_calendar
}

@DrawableRes
fun InlineSubTab.iconRes(): Int = when (this) {
    InlineSubTab.CURRENT -> error("It has no row")
    InlineSubTab.HOURLY -> R.drawable.ic_clock
    InlineSubTab.SEVEN_DAY -> R.drawable.ic_calendar
    InlineSubTab.NATURAL_LIGHT -> R.drawable.ic_golden_hour
    InlineSubTab.DARK_SKY -> R.drawable.ic_moon_new
    InlineSubTab.NIGHT_VISIBILITY -> R.drawable.ic_visibility
    InlineSubTab.SOLUNAR -> R.drawable.ic_moon_full
    InlineSubTab.LUNAR_CALENDAR -> R.drawable.ic_moon
}
