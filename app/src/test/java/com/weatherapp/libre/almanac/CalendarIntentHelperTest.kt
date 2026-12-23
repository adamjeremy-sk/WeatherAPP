// Tests that a tap that cannot open a calendar app says so.
package com.weatherapp.libre.almanac

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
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

    private fun tapOnAPhoneWithoutCalendarApp() {
        val phone: Context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun startActivity(intent: Intent) = throw ActivityNotFoundException()
        }
        val day = MoonAlmanacDay(
            date = LocalDate.of(2026, 5, 31),
            primaryPhase = MoonPhaseCalculator.phaseAt(Instant.parse("2026-05-31T12:00:00Z")),
            distanceKm = 400000.0,
            eclipseInfo = null,
            moonrise = null,
            moonset = null,
            exactPhasePeakTime = null,
        )
        CalendarIntentHelper.launchCalendarEvent(phone, day, ZoneOffset.UTC)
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
}
