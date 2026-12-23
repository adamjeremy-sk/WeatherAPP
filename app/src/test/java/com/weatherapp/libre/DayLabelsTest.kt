// Tests that forecast days are labelled in the app's language and that "today" does not depend on a word.
package com.weatherapp.libre

import android.view.ContextThemeWrapper
import android.widget.FrameLayout
import android.widget.TextView
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DayLabelsTest {

    private val repository = WeatherRepository()

    private fun day(dayOfWeek: String, dayOffset: Int?, index: Int = 0) = DayForecast(
        dateString = "2026-12-21",
        dayOfWeek = dayOfWeek,
        formattedDate = "Mon, Dec 21",
        weatherCode = 0,
        weatherDescription = "",
        iconEmoji = "",
        tempMax = 1.0,
        tempMin = -5.0,
        windSpeedMaxKmH = null,
        uvIndexMax = null,
        humidityPct = null,
        visibilityMeters = null,
        cloudCoverPct = null,
        airQualityIndex = null,
        dayOffset = dayOffset,
        index = index
    )

    private fun label(day: DayForecast): String = dayLabel(RuntimeEnvironment.getApplication(), day)

    /** 2026-12-21 12:00 UTC is 07:00 on 2026-12-21 in Toronto. */
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-21T12:00:00Z"), ZoneOffset.UTC)

    private fun response(vararg dates: String): WeatherResponse {
        val times = dates.joinToString(",") { "\"$it\"" }
        val numbers = dates.joinToString(",") { "1" }
        return Gson().fromJson(
            """{"timezone":"America/Toronto","daily":{"time":[$times],""" +
                """"weather_code":[$numbers],"temperature_2m_max":[$numbers],"temperature_2m_min":[$numbers]}}""",
            WeatherResponse::class.java
        )
    }

    private fun days(vararg dates: String): List<DayForecast> =
        repository.processDailyForecast(response(*dates), 43.6532, -79.3832, "EEE, MMM d", clock)

    // The inputs for today, tomorrow and "Day N" carry the English words the mapping used to write,
    // so a label that copies them fails in French.

    @Test
    @Config(qualifiers = "en")
    fun testToday_english() = assertEquals("Today", label(day("Today", 0)))

    @Test
    @Config(qualifiers = "fr")
    fun testToday_french() = assertEquals("Aujourd'hui", label(day("Today", 0)))

    @Test
    @Config(qualifiers = "en")
    fun testTomorrow_english() = assertEquals("Tomorrow", label(day("Tomorrow", 1)))

    @Test
    @Config(qualifiers = "fr")
    fun testTomorrow_french() = assertEquals("Demain", label(day("Tomorrow", 1)))

    @Test
    @Config(qualifiers = "en")
    fun testLaterDay_englishKeepsWeekday() = assertEquals("jeudi", label(day("jeudi", 3)))

    @Test
    @Config(qualifiers = "fr")
    fun testLaterDay_frenchKeepsWeekday() = assertEquals("jeudi", label(day("jeudi", 3)))

    @Test
    @Config(qualifiers = "en")
    fun testUnparsedDate_english() = assertEquals("Day 5", label(day("Day 5", null, index = 4)))

    @Test
    @Config(qualifiers = "fr")
    fun testUnparsedDate_french() = assertEquals("Jour 5", label(day("Day 5", null, index = 4)))

    @Test
    fun testMapping_noEnglishWordAndOffsetsFromTheDate() {
        val days = days("2026-12-21", "2026-12-22", "2026-12-23")

        assertEquals(3, days.size)
        assertTrue(days.none { it.dayOfWeek == "Today" || it.dayOfWeek == "Tomorrow" })
        assertTrue(days[0].isToday)
        assertEquals(1, days[1].dayOffset)
        assertFalse(days[1].isToday)
        assertEquals(2, days[2].dayOffset)

        val today = repository.processTodayForecast(
            response("2026-12-21", "2026-12-22"), 43.6532, -79.3832, "EEE, MMM d", clock
        )!!
        assertTrue(today.isToday)
        assertFalse(today.dayOfWeek == "Today")
    }

    @Test
    fun testMapping_unparsedDateHasNoOffsetAndNoWeekday() {
        val days = days("2026-12-21", "not-a-date")

        assertNull(days[1].dayOffset)
        assertEquals(1, days[1].index)
        assertEquals("", days[1].dayOfWeek)
    }

    @Test
    fun testMapping_todayCardWithoutTodayInTheListIsNotToday() {
        val day = repository.processTodayForecast(response("2026-12-19"), 43.6532, -79.3832, "EEE, MMM d", clock)!!

        assertEquals(-2, day.dayOffset)
        assertFalse(day.isToday)
    }

    @Test
    @Config(qualifiers = "fr")
    fun testAdapter_showsAndAnnouncesTheFrenchLabel() {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_WeatherAPP)
        val adapter = DayForecastAdapter()
        adapter.submitList(days("2026-12-21"))

        val holder = adapter.onCreateViewHolder(FrameLayout(context), 0)
        adapter.onBindViewHolder(holder, 0)

        assertEquals("Aujourd'hui", holder.itemView.findViewById<TextView>(R.id.tvDayName).text.toString())
        val spoken = holder.itemView.findViewById<android.view.View>(R.id.cardDay).contentDescription.toString()
        assertTrue(spoken, spoken.startsWith("Aujourd'hui, "))
    }

    @Test
    @Config(qualifiers = "fr")
    fun testMapping_shortDatesPutTheDayFirstInFrench() {
        val pattern = RuntimeEnvironment.getApplication().getString(R.string.date_pattern_short)
        val today = repository.processTodayForecast(response("2026-12-21"), 43.6532, -79.3832, pattern, clock)!!
        val days = repository.processDailyForecast(response("2026-12-21", "2026-12-22"), 43.6532, -79.3832, pattern, clock)

        assertEquals("lun. 21 déc.", today.formattedDate)
        assertEquals(listOf("lun. 21 déc.", "mar. 22 déc."), days.map { it.formattedDate })
    }
}
