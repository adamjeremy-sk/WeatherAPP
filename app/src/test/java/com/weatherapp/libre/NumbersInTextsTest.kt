// Tests the texts with numbers in English and French: durations, units, plurals, the numbers of the Moon dialog, and the coordinates of a place without a region.
package com.weatherapp.libre

import android.content.Context
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.weatherapp.libre.lunar.Observer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class NumbersInTextsTest {

    @get:Rule
    val activities = OpenActivities()

    private val context: Context = RuntimeEnvironment.getApplication()

    private val durations: List<String> get() =
        listOf(0L, 5L, 485L, 1440L).map { daylightDuration(context, it) } + listOf(5, 60, 387).map { shortDuration(context, it) } +
            listOf("4h 51m", "58m", "24h 00m", "——", "").map { engineDuration(context, it) }

    private val durationsAsBefore =
        listOf("0h 00m", "0h 05m", "8h 05m", "24h 00m", "5m", "1h 0m", "6h 27m", "4h 51m", "58m", "24h 00m", "——", "——")

    @Test
    fun durationsAreAsBefore() = assertEquals(durationsAsBefore, durations)

    @Test
    @Config(qualifiers = "fr")
    fun durationsInFrench() = assertEquals(
        listOf(
            "0\u202fh 00\u202fmin", "0\u202fh 05\u202fmin", "8\u202fh 05\u202fmin", "24\u202fh 00\u202fmin", "5\u202fmin", "1\u202fh 0\u202fmin",
            "6\u202fh 27\u202fmin", "4\u202fh 51\u202fmin", "58\u202fmin", "24\u202fh 00\u202fmin", "——", "——"
        ), durations
    )

    private val units: List<String> get() = listOf(UnitSystem.METRIC, UnitSystem.US_CUSTOMARY).flatMap { system ->
        listOf(
            UnitUtils.formatTemp(context, -3.4, system), UnitUtils.formatTempPrecise(context, 21.54, system),
            UnitUtils.formatWindSpeed(context, 14.0, system, 270.0), UnitUtils.formatWindSpeed(context, 14.0, system).orEmpty(),
            UnitUtils.formatWindGusts(context, 14.0, 40.0, system).orEmpty(), UnitUtils.formatVisibility(context, 9870.0, system),
            UnitUtils.formatPrecipitation(context, 3.25 as Double?, system), UnitUtils.formatPrecipitation(context, 0.05 as Double?, system)
        )
    } + UnitUtils.formatProbability(context, 40)

    @Test
    fun unitsAreAsBefore() = assertEquals(
        listOf(
            "-3°C", "21.5°C", "14 km/h W", "14 km/h", "40 km/h", "9.9 km", "3.3 mm", "Trace",
            "26°F", "70.8°F", "9 mph W", "9 mph", "25 mph", "6.1 mi", "0.13 in", "Trace", "40%"
        ), units
    )

    @Test
    @Config(qualifiers = "fr")
    fun unitsAreAsBeforeInFrench() = assertEquals(
        listOf(
            "-3\u202f°C", "21,5\u202f°C", "14\u202fkm/h O", "14\u202fkm/h", "40\u202fkm/h", "9,9\u202fkm", "3,3\u202fmm", "Trace",
            "26\u202f°F", "70,8\u202f°F", "9\u202fmph O", "9\u202fmph", "25\u202fmph", "6,1\u202fmi", "0,13\u202fin", "Trace", "40\u00a0%"
        ), units
    )

    private fun alarmQuestion(minutes: Int): String =
        context.resources.getQuantityString(R.plurals.msg_set_solar_alarm, minutes, minutes, "x", "18:31", "18:21").substringBefore("x")

    @Test
    fun oneAndMore() {
        assertEquals(listOf("Set a system alarm for 1 minute before ", "Set a system alarm for 10 minutes before "), listOf(1, 10).map(::alarmQuestion))
        val days = listOf(0, 1, 2).map { context.resources.getQuantityString(R.plurals.next_phase_countdown_format, it, "Full Moon", it) }
        assertEquals(listOf("Next Phase: Full Moon (in 0 days)", "Next Phase: Full Moon (in 1 day)", "Next Phase: Full Moon (in 2 days)"), days)
    }

    @Test
    @Config(qualifiers = "fr")
    fun oneAndMoreInFrench() {
        val days = listOf(0, 1, 2).map { context.resources.getQuantityString(R.plurals.next_phase_countdown_format, it, "Pleine lune", it) }
        assertEquals(listOf(0, 1, 2).map { "Prochaine phase\u00a0: Pleine lune (dans $it ${if (it < 2) "jour" else "jours"})" }, days)
    }

    // The dialog of the Moon

    private fun moonDialog(): List<String> {
        val activity = activities.open(ThemedTestActivity::class.java)
        val ottawa = LocationItem(name = "Ottawa", latitude = 45.4215, longitude = -75.6972)
        MoonPhaseDialog(activity, LocationPreferences(activity))
            .show(Instant.parse("2026-12-24T17:00:00Z"), ottawa, Observer(ottawa.latitude, ottawa.longitude), ZoneId.of("America/Toronto"), null)
        shadowOf(activity.mainLooper).idle()
        return (ShadowDialog.getLatestDialog() as AlertDialog).findViewById<TextView>(android.R.id.message)!!.text.toString().lines()
    }

    @Test
    fun theMoonDialogHasEnglishNumbersInEnglish() {
        val lines = moonDialog()
        assertTrue(lines[2], Regex("Moon Age: \\d+\\.\\d days").matches(lines[2]))
        assertTrue(lines[3], Regex("Distance: 3\\d\\d,\\d{3} km").matches(lines[3]))
        assertTrue(lines.last(), Regex("• \\S+ .+: .+").matches(lines.last()))
    }

    @Test
    @Config(qualifiers = "fr")
    fun theMoonDialogHasFrenchNumbersInFrench() {
        val lines = moonDialog()
        assertTrue(lines[2], Regex("Âge de la lune\u00a0: \\d+,\\d jours").matches(lines[2]))
        assertTrue(lines[3], Regex("Distance\u00a0: 3\\d\\d[\\u00a0\\u202f]\\d{3}\u202fkm").matches(lines[3]))
    }

    // A place without a region

    private val nowhere = LocationItem(name = "Москва", latitude = 38.5, longitude = 57.25)

    @Test
    fun aPlaceWithoutARegionShowsItsCoordinates() {
        assertEquals("Lat: 38.5, Lon: 57.25", nowhere.regionAndCountryText(context))
        assertEquals("Ontario, Canada", nowhere.copy(admin1 = "Ontario", country = "Canada").regionAndCountryText(context))
        assertEquals("Canada", nowhere.copy(admin1 = " ", country = "Canada").regionAndCountryText(context))
    }

    @Test
    @Config(qualifiers = "fr")
    fun andInFrenchWithFrenchWords() = assertEquals("Lat.\u00a0: 38.5, long.\u00a0: 57.25", nowhere.regionAndCountryText(context))
}
