// Tests that a Moon phase is shown with its nearest minute, and on the day of that minute.
package com.weatherapp.libre.almanac

import android.content.Context
import android.view.ContextThemeWrapper
import android.widget.FrameLayout
import android.widget.TextView
import com.weatherapp.libre.AstroDisplayTime
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.R
import com.weatherapp.libre.lunar.MoonPhaseCalculator
import com.weatherapp.libre.lunar.MoonPhaseName
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class MoonPhaseDisplayTimeTest {

    private companion object {
        /** U.S. Naval Observatory: src/test/resources/golden/usno_moon_phases_2024.json. The app computes 18:20:48. */
        val PUBLISHED_NEW_MOON: Instant = Instant.parse("2024-04-08T18:21:00Z")

        /** In this zone that new moon falls at 23:59:48 on 8 April, so its nearest minute is 00:00 on 9 April. */
        val ZONE_WITH_NEW_MOON_BEFORE_MIDNIGHT: ZoneOffset = ZoneOffset.ofHoursMinutes(5, 39)
    }

    private val ottawa = LocationItem(
        id = 1L,
        name = "Ottawa",
        admin1 = "Ontario",
        country = "Canada",
        latitude = 45.4215,
        longitude = -75.6972,
        elevationMeters = 70.0,
    )

    private lateinit var savedZone: TimeZone

    @Before
    fun saveZone() {
        savedZone = TimeZone.getDefault()
        ShadowSettings.set24HourTimeFormat(true)
    }

    @After
    fun restoreZone() {
        TimeZone.setDefault(savedZone)
    }

    private fun computedNewMoon(): Instant =
        MoonPhaseCalculator.phaseEventsBetween(Instant.parse("2024-04-08T00:00:00Z"), Instant.parse("2024-04-09T00:00:00Z"))
            .single { it.type == MoonPhaseName.NEW_MOON }.instantUtc

    /** The text of the calendar's row for [day] of a place in [zone], with the phone in another zone. */
    private fun calendarText(day: MoonAlmanacDay, zone: ZoneId): String {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
        val context: Context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_WeatherAPP)
        val adapter = LunarDayAdapter()
        adapter.submitData(listOf(day), 1, zone)
        val holder = adapter.onCreateViewHolder(FrameLayout(context), 0)
        adapter.onBindViewHolder(holder, 0)
        return holder.itemView.findViewById<TextView>(R.id.tvIlluminationText).text.toString()
    }

    @Test
    fun nearestMinute_roundsLikeAnAlmanac() {
        fun rounded(text: String) = AstroDisplayTime.nearestMinute(Instant.parse(text)).toString()

        assertEquals("2024-04-08T18:21:00Z", rounded("2024-04-08T18:20:48Z"))
        assertEquals("2024-04-08T18:20:00Z", rounded("2024-04-08T18:20:29.999Z"))
        assertEquals("2024-04-08T18:21:00Z", rounded("2024-04-08T18:20:30Z"))
        assertEquals("2024-04-09T00:00:00Z", rounded("2024-04-08T23:59:40Z"))
    }

    @Test
    fun newMoonOf8April2024_isShownAs1821() {
        assertEquals(PUBLISHED_NEW_MOON, AstroDisplayTime.nearestMinute(computedNewMoon()))

        val day = MoonAlmanacManager.getMoonAlmanac(LocalDate.of(2024, 4, 8), 1, ottawa, ZoneOffset.UTC).single()
        val text = calendarText(day, ZoneOffset.UTC)
        assertTrue("Shown: $text", text.endsWith("Peak: 18:21"))
    }

    @Test
    fun phaseJustBeforeMidnight_isShownOnTheNextDay() {
        val zone = ZONE_WITH_NEW_MOON_BEFORE_MIDNIGHT
        val newMoon = computedNewMoon()
        assertEquals(LocalDate.of(2024, 4, 8), newMoon.atZone(zone).toLocalDate())

        // The list in the Moon dialog takes the date from the rounded time.
        assertEquals("2024-04-09T00:00", AstroDisplayTime.nearestMinute(newMoon).atZone(zone).toLocalDateTime().toString())

        val (april8, april9) = MoonAlmanacManager.getMoonAlmanac(LocalDate.of(2024, 4, 8), 2, ottawa, zone)
        assertNull(april8.exactPhasePeakTime)
        assertEquals(newMoon, april9.exactPhasePeakTime)
        val text = calendarText(april9, zone)
        assertTrue("Shown: $text", text.endsWith("Peak: 00:00"))

        assertEquals("New Moon" to 1, april8.nextMajorPhaseName to april8.daysUntilNextPhase)
        assertEquals("New Moon" to 0, april9.nextMajorPhaseName to april9.daysUntilNextPhase)
    }
}
