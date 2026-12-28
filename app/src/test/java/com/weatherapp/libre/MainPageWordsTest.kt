// Tests that the wind letters and UV levels of the main page and the hourly rows follow the phone's language (audit M12), and which moment its Moon is of (L5).
package com.weatherapp.libre

import android.widget.TextView
import com.weatherapp.libre.lunar.LunarCalculator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr")
class MainPageWordsTest {

    private lateinit var screen: MainScreenHarness

    @Before
    fun setUp() {
        screen = MainScreenHarness()
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5, windDirection = 270, uv = 4.0)
    }

    @After
    fun tearDown() = screen.close()

    private fun hourlyRow(): List<String> = screen.rowsOf(R.id.rvInlineHourly).first { it.size > 1 }

    @Test
    fun windFromTheWestAndTheUvLevelAreInFrench() {
        screen.open()
        assertEquals("10\u202fkm/h O", screen.text(R.id.tvWindSpeed))
        assertEquals("4,0 • Modéré", screen.text(R.id.tvUvIndex))
        assertTrue("${hourlyRow()}", "10\u202fkm/h O" in hourlyRow() && "4,0 • Modéré" in hourlyRow())
        // The sun sets between south-west and north-west there; the letters of west are never English.
        val sunset = screen.text(R.id.tvSunsetAzimuth)
        assertTrue(sunset, Regex("""Coucher à \d+° \((SO|O|NO)\)""").matches(sunset))
    }

    @Test
    @Config(qualifiers = "en")
    fun theyStayAsTheyWereInEnglish() {
        screen.open()
        assertEquals("10 km/h W", screen.text(R.id.tvWindSpeed))
        assertEquals("4.0 • Moderate", screen.text(R.id.tvUvIndex))
        assertTrue("${hourlyRow()}", "10 km/h W" in hourlyRow() && "4.0 • Moderate" in hourlyRow())
    }

    @Test
    fun theDialogOfTheMoonHasFrenchLetters() {
        screen.open()
        screen.main.findViewById<android.view.View>(R.id.layoutMetricMoon).performClick()
        screen.idle()
        val lines = ShadowDialog.getLatestDialog().findViewById<TextView>(android.R.id.message).text.toString().lines()
        val letters = lines.mapNotNull { Regex("""\(\d+° (\p{Lu}+)\)""").find(it)?.groupValues?.get(1) }
        // Most days the Moon rises and sets; it sets on the western side, so an English W would show.
        assertTrue("$lines", letters.isNotEmpty() && letters.none { 'W' in it })
    }

    // The Moon of the card

    private fun percentAt(moment: Instant): String =
        LunarCalculator.formatPhaseDisplay(LunarCalculator.phaseAt(moment), screen.main).illuminationText

    /** At a first quarter (golden/usno-rstt, 2026-06-21) the lit part changes fast, so noon and midnight show other numbers. */
    @Test
    fun aDayThatIsNotTodayHasTheMoonOfItsNoon() {
        screen.open()
        val date = LocalDate.of(2026, 6, 21)
        val noon = percentAt(date.atTime(12, 0).atZone(edmontonZone).toInstant())
        assertNotEquals("Sanity", percentAt(date.atStartOfDay(edmontonZone).toInstant()), noon)

        for (offset in listOf(5, 0)) { // A day to come, and the "today" of an old forecast
            screen.main.weatherDisplayManager.updateDetailCard(
                DayForecast(
                    dateString = date.toString(), dayOfWeek = "", formattedDate = "", weatherCode = 0, weatherDescription = "", iconEmoji = "",
                    tempMax = 1.0, tempMin = 0.0, windSpeedMaxKmH = 0.0, uvIndexMax = 0.0, humidityPct = 0, visibilityMeters = 0.0,
                    cloudCoverPct = 0, airQualityIndex = 0, dayOffset = offset
                )
            )
            assertEquals("offset $offset", noon, screen.text(R.id.tvMoonCyclePercentage))
        }
    }

    @Test
    fun todayHasTheMoonOfThisMoment() {
        val before = Instant.now()
        screen.open()
        assertTrue(screen.text(R.id.tvMoonCyclePercentage) in setOf(percentAt(before), percentAt(Instant.now())))
    }
}
