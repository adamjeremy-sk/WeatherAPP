// Tests the names of the days above the lunar calendar in several languages.
package com.weatherapp.libre

import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WeekdayHeaderTest {

    private fun names(): String {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_WeatherAPP)
        val header = LayoutInflater.from(context).inflate(R.layout.section_inline_lunar_calendar, null).findViewById<android.view.View>(R.id.layoutLunarDayHeaders)
        nameWeekdays(header)
        return header.allTexts().joinToString(" ")
    }

    /** As the string files had them. */
    @Test
    @Config(qualifiers = "en")
    fun theEnglishNamesAreAsBefore() = assertEquals("Sun Mon Tue Wed Thu Fri Sat", names())

    @Test
    @Config(qualifiers = "fr")
    fun theFrenchNamesAreAsBefore() = assertEquals("Dim Lun Mar Mer Jeu Ven Sam", names())

    @Test
    @Config(qualifiers = "ru")
    fun theRussianNamesComeFromThePlatform() = assertEquals("Вс Пн Вт Ср Чт Пт Сб", names())
}
