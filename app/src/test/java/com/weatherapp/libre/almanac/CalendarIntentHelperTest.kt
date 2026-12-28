// Tests that the calendar entry of a moon day has its title and lead time in the phone's language, and that a missing calendar app is told.
package com.weatherapp.libre.almanac

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.CalendarContract
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.lunar.MoonPhaseCalculator
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CalendarIntentHelperTest {

    private fun moonDay(date: LocalDate = LocalDate.of(2026, 5, 31)) = MoonAlmanacDay(
        date = date,
        primaryPhase = MoonPhaseCalculator.phaseAt(Instant.parse("${date}T12:00:00Z")),
        distanceKm = 400000.0,
        eclipseInfo = null,
        moonrise = null,
        moonset = null,
        exactPhasePeakTime = null,
    )

    private fun tapOnAPhoneWithoutCalendarApp() {
        val phone: Context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun startActivity(intent: Intent) = throw ActivityNotFoundException()
        }
        CalendarIntentHelper.launchCalendarEvent(phone, moonDay(), ZoneOffset.UTC)
    }

    @Test
    fun aShortMessageSaysThatNoCalendarAppWasFound() {
        tapOnAPhoneWithoutCalendarApp()

        assertEquals("No calendar app found", ShadowToast.getTextOfLatestToast())
    }

    @Test
    @Config(qualifiers = "fr")
    fun theMessageIsInFrench() {
        tapOnAPhoneWithoutCalendarApp()

        assertEquals("Aucune application de calendrier trouvée", ShadowToast.getTextOfLatestToast())
    }

    /** What the calendar app gets for [day] with a lead time of [leadMinutes]. */
    private fun entry(day: MoonAlmanacDay, leadMinutes: Int = 1440): Intent {
        var sent: Intent? = null
        val phone: Context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun startActivity(intent: Intent) {
                sent = intent
            }
        }
        LocationPreferences(phone).saveLunarReminderLeadTimeMinutes(leadMinutes)
        CalendarIntentHelper.launchCalendarEvent(phone, day, ZoneOffset.UTC)
        return sent!!
    }

    /** Between the first quarter of 17 December 2026 and the full moon of the 24th (USNO), the Moon is a waxing gibbous one. */
    private val waxingGibbous = moonDay(LocalDate.of(2026, 12, 21))

    @Test
    fun theTitleNamesThePhase() {
        assertEquals("Waxing Gibbous 🌔", entry(waxingGibbous).getStringExtra(CalendarContract.Events.TITLE))
    }

    @Test
    @Config(qualifiers = "fr")
    fun theTitleNamesThePhaseInFrench() {
        assertEquals("Lune gibbeuse croissante 🌔", entry(waxingGibbous).getStringExtra(CalendarContract.Events.TITLE))
    }

    private fun leadTimes(vararg minutes: Int, before: String, after: String): List<String> = minutes.map {
        entry(waxingGibbous, it).getStringExtra(CalendarContract.Events.DESCRIPTION)!!.substringAfter(before).substringBefore(after)
    }

    @Test
    fun theDescriptionNamesTheLeadTimeThatWasSet() {
        assertEquals(
            listOf("0 Minutes", "1 Minute", "45 Minutes", "1 Hour", "90 Minutes", "2 Hours", "12 Hours", "24 Hours", "48 Hours", "72 Hours"),
            leadTimes(0, 1, 45, 60, 90, 120, 720, 1440, 2880, 4320, before = "Suggested Reminder: ", after = " before event.")
        )
    }

    @Test
    @Config(qualifiers = "fr")
    fun theDescriptionNamesTheLeadTimeThatWasSetInFrench() {
        assertEquals(
            listOf("0 minute", "1 minute", "45 minutes", "1 heure", "90 minutes", "2 heures", "12 heures", "24 heures", "48 heures", "72 heures"),
            leadTimes(0, 1, 45, 60, 90, 120, 720, 1440, 2880, 4320, before = "Rappel suggéré\u00a0: ", after = " avant l'événement.")
        )
    }
}
