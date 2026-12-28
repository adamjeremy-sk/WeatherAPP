// With which day a week begins for the user: as the phone is set, not as the language of the app would have it.
package com.weatherapp.libre.charts.screen

import android.content.res.Resources
import android.icu.util.Calendar
import android.icu.util.ULocale
import java.time.DayOfWeek
import java.util.Locale

object FirstDayOfWeek {

    private val NAMES = mapOf(
        "mon" to DayOfWeek.MONDAY, "tue" to DayOfWeek.TUESDAY, "wed" to DayOfWeek.WEDNESDAY, "thu" to DayOfWeek.THURSDAY,
        "fri" to DayOfWeek.FRIDAY, "sat" to DayOfWeek.SATURDAY, "sun" to DayOfWeek.SUNDAY
    )

    fun ofThePhone(): DayOfWeek = of(Resources.getSystem().configuration.locales[0], Locale.getDefault())

    /**
     * What the user has chosen in the settings of the [phone], else what its region has. Where it has no region, that of the
     * likely region of the [app]'s language: a language alone, as "de" in the app's own list, would begin on Sunday.
     */
    fun of(phone: Locale, app: Locale): DayOfWeek {
        NAMES[phone.getUnicodeLocaleType("fw").orEmpty()]?.let { return it }
        val place = if (phone.country.isNotEmpty()) phone else app
        val first = Calendar.getInstance(ULocale.addLikelySubtags(ULocale.forLocale(place))).firstDayOfWeek
        // There 1 is Sunday, here 7
        return DayOfWeek.of(if (first == Calendar.SUNDAY) DayOfWeek.SUNDAY.value else first - 1)
    }
}
