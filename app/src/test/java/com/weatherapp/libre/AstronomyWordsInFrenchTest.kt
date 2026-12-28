// Tests that UV levels, wind letters, phase names and dates of the astronomy pages follow the phone's language.
package com.weatherapp.libre

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.almanac.LunarDayAdapter
import com.weatherapp.libre.almanac.MoonAlmanacManager
import com.weatherapp.libre.databinding.ActivityMainBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr")
class AstronomyWordsInFrenchTest {

    @get:Rule
    val activities = OpenActivities()

    private val context: Context = RuntimeEnvironment.getApplication()
    private val regina: ZoneId = ZoneId.of("America/Regina")
    private val reginaPlace = LocationItem(id = 1L, name = "Regina", latitude = 50.4452, longitude = -104.6189)

    private fun View.textOf(id: Int): String = findViewById<TextView>(id).text.toString()

    private fun <H : RecyclerView.ViewHolder> RecyclerView.Adapter<H>.row(clickId: Int? = null): View {
        val holder = createViewHolder(FrameLayout(ContextThemeWrapper(context, R.style.Theme_WeatherAPP)), 0)
        bindViewHolder(holder, 0)
        if (clickId != null) {
            holder.itemView.findViewById<View>(clickId).performClick()
            bindViewHolder(holder, 0)
        }
        return holder.itemView
    }

    // UV index

    private val uvIndices = listOf(2.0, 4.0, 7.0, 9.0, 12.0)

    @Test
    fun uvLevelsAreInFrench() {
        assertEquals(
            listOf("2,0 • Faible", "4,0 • Modéré", "7,0 • Élevé", "9,0 • Très élevé", "12,0 • Extrême"),
            uvIndices.map { UnitUtils.formatUvIndex(context, it) }
        )
        assertEquals("——", UnitUtils.formatUvIndex(context, null))
    }

    @Test
    @Config(qualifiers = "en")
    fun uvLevelsStayAsTheyWereInEnglish() {
        assertEquals(
            listOf("2.0 • Low", "4.0 • Moderate", "7.0 • High", "9.0 • Very High", "12.0 • Extreme"),
            uvIndices.map { UnitUtils.formatUvIndex(context, it) }
        )
    }

    // Compass letters in the 7-day list

    private fun windAndSun(direction: Double): Pair<String, String> {
        val adapter = DayForecastAdapter()
        adapter.setLocation(reginaPlace, regina.id)
        adapter.submitList(
            listOf(
                DayForecast(
                    dateString = "2026-12-21", dayOfWeek = "", formattedDate = "", weatherCode = 0, weatherDescription = "",
                    iconEmoji = "", tempMax = 1.0, tempMin = 0.0, windSpeedMaxKmH = 10.0, windDirectionDominant = direction,
                    uvIndexMax = 0.0, humidityPct = 0, visibilityMeters = 0.0, cloudCoverPct = 0, airQualityIndex = 0,
                    isExpanded = true, solarSummary = SolarDaySummary(null, null, sunriseAzimuthDegrees = 90, sunsetAzimuthDegrees = 270)
                )
            )
        )
        val row = adapter.row()
        return row.textOf(R.id.tvExpandedWindUv).substringAfterLast(" ") to row.textOf(R.id.tvExpandedSunAzimuth)
    }

    private val eightDirections = (0..7).map { it * 45.0 }

    @Test
    fun westIsOInFrench() {
        assertEquals(listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO"), eightDirections.map { windAndSun(it).first })
        val sun = windAndSun(0.0).second
        assertTrue(sun, "90° (E)" in sun && "270° (O)" in sun)
    }

    @Test
    @Config(qualifiers = "en")
    fun westStaysWInEnglish() {
        assertEquals(listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW"), eightDirections.map { windAndSun(it).first })
    }

    // Solunar page

    private fun solunarRatings(): List<String> = listOf("Poor", "Fair", "Good", "Excellent").map { word ->
        val adapter = SolunarDayAdapter()
        val day = SolunarDaySummary(
            date = LocalDate.of(2026, 6, 21), phaseName = "", illumination = 0.5, moonrise = null, moonset = null,
            transit = null, nadir = null, majorPeriods = emptyList(), minorPeriods = emptyList(), rating = 50, ratingLabel = word
        )
        adapter.submitList(listOf(day), regina)
        adapter.row().textOf(R.id.tvSolunarRatingLabel)
    }

    @Test
    fun solunarRatingsAreInFrench() {
        assertEquals(listOf("50 • Mauvaise", "50 • Passable", "50 • Bonne", "50 • Excellente"), solunarRatings())
    }

    @Test
    @Config(qualifiers = "en")
    fun solunarRatingsInEnglish() {
        assertEquals(listOf("50 • Poor", "50 • Fair", "50 • Good", "50 • Excellent"), solunarRatings())
    }

    // Lunar calendar

    /** The expanded row of 20 December 2026 at Regina; the full moon is on the 23rd there (USNO: 2026-12-24 01:28 UT). */
    private fun nextPhase(): String {
        val adapter = LunarDayAdapter()
        adapter.submitData(MoonAlmanacManager.getMoonAlmanac(LocalDate.of(2026, 12, 20), 1, reginaPlace, regina), 1, regina)
        return adapter.row(R.id.cardLunarDay).textOf(R.id.tvMoonAgeNextPhase).substringAfter(" • ")
    }

    @Test
    fun theNextPhaseIsNamedInFrench() {
        assertEquals("Prochaine phase\u00a0: Pleine lune (dans 3 jours)", nextPhase())
    }

    @Test
    @Config(qualifiers = "en")
    fun theNextPhaseStaysAsItWasInEnglish() {
        assertEquals("Next Phase: Full Moon (in 3 days)", nextPhase())
    }

    /** The dates of a row in a week of this year (without the year) and in the long list of special events (with it). */
    private fun rowDates(): List<String> {
        val thisYear = LocalDate.now(regina).year
        val days = MoonAlmanacManager.getMoonAlmanac(LocalDate.of(2026, 12, 20), 1, reginaPlace, regina)
        return listOf(days.map { it.copy(date = LocalDate.of(thisYear, 12, 20)) }, List(8) { days.single() }).map { list ->
            val adapter = LunarDayAdapter()
            adapter.submitData(list, 1, regina)
            adapter.row().textOf(R.id.tvDayDate)
        }
    }

    private fun weekTitle(): String {
        val activity = activities.open(AppCompatActivity::class.java)
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        val manager = AstronomyDisplayManager(activity, binding, LocationPreferences(activity))
        manager.setLocation(reginaPlace, regina.id)
        manager.inlineLunarWeekDate = LocalDate.of(2026, 12, 23)
        manager.updateInlineLunarCalendarDisplay(reginaPlace)
        return activity.findViewById<TextView>(R.id.tvInlineLunarWeekTitle).text.toString()
    }

    @Test
    fun theCalendarPutsTheDayBeforeTheMonthInFrench() {
        assertEquals(listOf("20 déc.", "20 déc. 2026"), rowDates())
        assertEquals("SEMAINE DU 20 DÉC. AU 26 DÉC. 2026", weekTitle())
    }

    @Test
    @Config(qualifiers = "en")
    fun theCalendarKeepsTheEnglishOrderInEnglish() {
        assertEquals(listOf("Dec 20", "Dec 20, 2026"), rowDates())
        assertEquals("WEEK OF DEC 20 - DEC 26, 2026", weekTitle())
    }
}
