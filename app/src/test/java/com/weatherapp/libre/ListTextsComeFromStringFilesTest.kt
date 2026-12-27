// Tests that every text the code puts into a row of a list, units and what a screen reader says included, comes from the string files.
package com.weatherapp.libre

import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.almanac.LunarDayAdapter
import com.weatherapp.libre.almanac.MoonAlmanacManager
import com.weatherapp.libre.lunar.Observer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ru")
class ListTextsComeFromStringFilesTest {

    private val context = OtherLettersContext.themed(RuntimeEnvironment.getApplication())
    private val zone = ZoneId.of("America/Toronto")
    private val ottawa = LocationItem(name = "Оттава", latitude = 45.4215, longitude = -75.6972)
    private val date = LocalDate.of(2026, 12, 23) // a full moon at 20:28 that day

    @Before
    fun with24Hours() = ShadowSettings.set24HourTimeFormat(true) // the words for AM and PM are Latin in some languages

    private fun View.textsById(): Map<View, String> = withDescendants().associateWith { "${(it as? TextView)?.text ?: ""}|${it.contentDescription ?: ""}" }

    /** What [bind] has written into the row, without what the layout says by itself. */
    private fun RecyclerView.Adapter<*>.written(position: Int = 0, clickId: Int? = null): List<String> {
        @Suppress("UNCHECKED_CAST")
        val adapter = this as RecyclerView.Adapter<RecyclerView.ViewHolder>
        val row = adapter.createViewHolder(FrameLayout(context), adapter.getItemViewType(position))
        val before = row.itemView.textsById()
        adapter.bindViewHolder(row, position)
        if (clickId != null) {
            row.itemView.findViewById<View>(clickId).performClick()
            adapter.bindViewHolder(row, position)
        }
        return row.itemView.textsById().filter { (view, text) -> before[view] != text }.values.toList()
    }

    private fun assertNoLatinLetter(texts: List<String>, atLeast: Int, allowed: Regex? = null) {
        assertTrue("Only ${texts.size} texts written: $texts", texts.size >= atLeast)
        assertEquals(emptyList<String>(), texts.map { if (allowed == null) it else allowed.replace(it, "") }.filter(OtherLettersContext::hasLatinLetter))
    }

    private fun day(isImperial: Boolean): List<String> {
        val adapter = DayForecastAdapter(if (isImperial) UnitSystem.US_CUSTOMARY else UnitSystem.METRIC)
        adapter.setLocation(ottawa, zone.id)
        adapter.submitList(
            listOf(
                DayForecast(
                    dateString = "$date", dayOfWeek = "", formattedDate = "", weatherCode = 63, weatherDescription = "", iconEmoji = "",
                    tempMax = 4.0, tempMin = -3.0, windSpeedMaxKmH = 20.0, windGustsMaxKmH = 45.0, windDirectionDominant = 270.0, uvIndexMax = 1.0,
                    humidityPct = 60, visibilityMeters = 9000.0, cloudCoverPct = 50, airQualityIndex = 30, isExpanded = true, dayOffset = 0,
                    precipitationSumMm = 3.2, precipitationProbabilityMax = 80,
                    solarSummary = SolarDaySummary(
                        Instant.parse("2026-12-23T12:40:00Z"), Instant.parse("2026-12-23T21:23:00Z"), sunriseAzimuthDegrees = 122, sunsetAzimuthDegrees = 238,
                        daylightDurationMinutes = 523
                    )
                )
            )
        )
        return adapter.written()
    }

    @Test
    fun aDayOfTheForecast() {
        assertNoLatinLetter(day(isImperial = false), atLeast = 12)
        assertNoLatinLetter(day(isImperial = true), atLeast = 12)
    }

    private fun hour(unitSystem: UnitSystem, precipitation: Double): List<String> {
        val start = Instant.now().atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()
        val forecasts = (0 until 48).map {
            HourlyForecast(
                time = start.plusSeconds(it * 3600L), temperature = -4.0, apparentTemperature = -9.0, precipitationProbability = 40, precipitation = precipitation,
                weatherCode = 73, windSpeed = 12.0, windGusts = 40.0, windDirection = 90.0, humidity = 80, dewPoint = -6.0, cloudCover = 90, visibility = 4000.0, uvIndex = 1.2
            )
        }
        val adapter = HourlyForecastAdapter(unitSystem).apply { submitForecastData(forecasts, zone.id) }
        val firstHour = (0 until adapter.itemCount).first { adapter.getItemViewType(it) == 0 }
        return adapter.written(firstHour, clickId = R.id.cardHourlyRow)
    }

    @Test
    fun anHourOfTheForecast() {
        assertNoLatinLetter(hour(UnitSystem.METRIC, 1.5), atLeast = 10)
        assertNoLatinLetter(hour(UnitSystem.US_CUSTOMARY, 1.5), atLeast = 10)
        assertNoLatinLetter(hour(UnitSystem.METRIC, 0.05), atLeast = 10)
    }

    @Test
    fun aDarkWindow() {
        val start = Instant.parse("2026-12-24T01:00:00Z")
        for (status in listOf("Moon below horizon", "Moon above horizon (45% ill.)")) for (minutes in listOf(387, 27)) {
            val adapter = DarkSkyWindowAdapter()
            adapter.submitList(listOf(DarkSkyWindow(start, start.plusSeconds(minutes * 60L), minutes, "Good", 12, status)), isMultiNight = true, zoneId = zone)
            assertNoLatinLetter(adapter.written(), atLeast = 5)
        }
    }

    @Test
    fun aPeriodOfTheNight() {
        val adapter = NightVisibilityPeriodAdapter()
        val start = Instant.parse("2026-12-24T01:00:00Z")
        adapter.submitList(
            listOf(VisibilityPeriod(start, start.plusSeconds(3600), "Low Light", 0.5, 20.0, "Nautical Twilight", "45% Cloud Cover")), isMultiNight = true, zoneId = zone
        )
        assertNoLatinLetter(adapter.written(), atLeast = 5)
    }

    @Test
    fun thePhasesOfTheSun() {
        val places = listOf(ottawa, ottawa.copy(latitude = 82.5018, longitude = -62.3481))
        for (place in places) for (on in listOf(date, LocalDate.of(2026, 6, 21))) {
            val rows = naturalLightRows(on, zone, Observer(place.latitude, place.longitude, 0.0), on.atTime(12, 0).atZone(zone).toInstant(), is24Hour = true)
            val adapter = SolarPhaseAdapter().apply { submitList(rows) }
            for (position in rows.indices) assertNoLatinLetter(adapter.written(position), atLeast = 3)
        }
    }

    @Test
    fun aSolunarDay() {
        val days = runBlocking { SolunarManager().calculateSolunarForecast(listOf(date), zone, ottawa) }
        val adapter = SolunarDayAdapter().apply { submitList(days, zone) }
        assertNoLatinLetter(adapter.written(clickId = R.id.cardSolunarDay), atLeast = 7)
    }

    /** The names of the contacts of an eclipse, P1 and U1 to U4 and P4, are the same in every language. */
    @Test
    fun aDayOfTheMoonCalendar() {
        for (on in listOf(date, LocalDate.of(2026, 8, 28), LocalDate.of(2026, 3, 3))) {
            val days = MoonAlmanacManager.getMoonAlmanac(on, 1, ottawa, zone).map { it.copy(deepSkyScore = 50.0, lunarViewingScore = 20.0) }
            val adapter = LunarDayAdapter().apply { submitData(days, 1, zone) }
            assertNoLatinLetter(adapter.written(clickId = R.id.cardLunarDay), atLeast = 8, allowed = Regex("[PU][1-4]: "))
        }
    }
}
