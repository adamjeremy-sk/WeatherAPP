// Tests that every page shows the same Moon for a date, with its whole diameter, and that the lists do not calculate it on the main thread.
package com.weatherapp.libre

import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.almanac.LunarDayAdapter
import com.weatherapp.libre.almanac.MoonAlmanacDay
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.lunar.LunarCalculator
import com.weatherapp.libre.lunar.MoonPhaseCalculator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Collections
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class MoonOfADateTest {

    @get:Rule
    val activities = OpenActivities()

    private companion object {
        const val DASHES = "——"

        /** The range that the app's own almanac page gives (assets/pages/almanac.md): at apogee and at perigee. */
        const val SMALLEST_DIAMETER = 29.3
        const val LARGEST_DIAMETER = 34.1
    }

    private val regina: ZoneId = ZoneId.of("America/Regina")
    private val reginaPlace = LocationItem(id = 1L, name = "Regina", latitude = 50.4452, longitude = -104.6189)
    private val sydney: ZoneId = ZoneId.of("Australia/Sydney")
    private val sydneyPlace = LocationItem(id = 2L, name = "Sydney", latitude = -33.8688, longitude = 151.2093)

    private val parent get() = FrameLayout(ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_WeatherAPP))

    private fun View.textOf(id: Int): String = findViewById<TextView>(id).text.toString()

    private fun phaseAtNoon(date: LocalDate, zone: ZoneId) =
        MoonPhaseCalculator.phaseAt(date.atTime(12, 0).atZone(zone).toInstant())

    private fun moonDay(date: LocalDate, zone: ZoneId): MoonAlmanacDay {
        val phase = phaseAtNoon(date, zone)
        return MoonAlmanacDay(date, phase, phase.geocentricDistanceKm, eclipseInfo = null, moonrise = null, moonset = null)
    }

    private fun forecastDay(date: LocalDate) = DayForecast(
        dateString = date.toString(), dayOfWeek = "", formattedDate = "", weatherCode = 0, weatherDescription = "",
        iconEmoji = "", tempMax = 1.0, tempMin = 0.0, windSpeedMaxKmH = 0.0, uvIndexMax = 0.0, humidityPct = 0,
        visibilityMeters = 0.0, cloudCoverPct = 0, airQualityIndex = 0, isExpanded = true
    )

    /** The texts of the view [id] in all rows of the list. */
    private fun <H : RecyclerView.ViewHolder> RecyclerView.Adapter<H>.texts(id: Int): List<String> {
        val holder = createViewHolder(parent, 0)
        return (0 until itemCount).map { position ->
            bindViewHolder(holder, position)
            holder.itemView.textOf(id)
        }
    }

    private fun percent(text: String): Int = Regex("""(\d+)%""").find(text)!!.groupValues[1].toInt()

    @Test
    fun everyPageShowsTheRoundedPercentageOfNoon() {
        val dates = (1..31).map { LocalDate.of(2026, 12, it) }
        val expected = dates.map { (phaseAtNoon(it, regina).illuminationFraction * 100).roundToInt() }

        val calendar = LunarDayAdapter()
        calendar.submitData(dates.map { moonDay(it, regina) }, 1, regina)
        assertEquals("Lunar Calendar", expected, calendar.texts(R.id.tvIlluminationText).map(::percent))

        val solunar = SolunarDayAdapter()
        solunar.submitList(runBlocking { SolunarManager().calculateSolunarForecast(dates, regina, reginaPlace) }, regina)
        assertEquals("Solunar", expected, solunar.texts(R.id.tvSolunarIllumination).map(::percent))

        val sevenDays = DayForecastAdapter()
        sevenDays.setLocation(reginaPlace, regina.id)
        sevenDays.submitList(dates.map(::forecastDay))
        idleMainLooperUntil { DASHES !in sevenDays.texts(R.id.tvExpandedMoonPhase) }
        assertEquals("7-day list", expected, sevenDays.texts(R.id.tvExpandedMoonPhase).map(::percent))
    }

    @Test
    fun theCalendarShowsTheWholeDiameter() {
        val dates = generateSequence(LocalDate.of(2026, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == 2026 }.toList()
        val adapter = LunarDayAdapter()
        adapter.submitData(dates.map { moonDay(it, regina) }, 1, regina)
        val shown = adapter.texts(R.id.tvApparentDiameter).map { it.removePrefix("AD: ").removeSuffix("'").toDouble() }

        println("DIAMETER | 2026 | smallest ${shown.min()} | largest ${shown.max()}")
        assertTrue("smallest ${shown.min()}", shown.min() in SMALLEST_DIAMETER..30.0)
        assertTrue("largest ${shown.max()}", shown.max() in 33.0..LARGEST_DIAMETER)
        val noon = phaseAtNoon(dates.first(), regina).instantUtc
        assertEquals(2 * 60 * LunarCalculator.geocentricState(noon).apparentSemidiameterDegrees, shown.first(), 0.051)
    }

    // The 7-day list

    @Test
    fun aRowOfTheSevenDayListIsBoundBeforeItsMoonIsCalculated() {
        val adapter = DayForecastAdapter()
        adapter.setLocation(reginaPlace, regina.id)
        adapter.submitList(listOf(forecastDay(LocalDate.of(2026, 12, 21))))
        assertEquals(listOf(DASHES), adapter.texts(R.id.tvExpandedMoonPhase))
        assertEquals(listOf(DASHES), adapter.texts(R.id.tvExpandedMoonAzimuth))

        idleMainLooperUntil { adapter.texts(R.id.tvExpandedMoonPhase) != listOf(DASHES) }
        assertTrue(adapter.texts(R.id.tvExpandedMoonAzimuth).single().contains("\n"))
    }

    @Test
    fun aNewPlaceNeverShowsTheMoonOfTheOldOne() {
        val day = listOf(forecastDay(LocalDate.of(2026, 12, 21)))
        val adapter = DayForecastAdapter()
        fun moon() = adapter.texts(R.id.tvExpandedMoonAzimuth).single()
        adapter.setLocation(reginaPlace, regina.id)
        adapter.submitList(day)
        idleMainLooperUntil { moon() != DASHES }
        val ofRegina = moon()

        adapter.setLocation(sydneyPlace, sydney.id)
        assertEquals("at once", DASHES, moon())
        adapter.submitList(day)
        idleMainLooperUntil { moon() != DASHES }
        assertNotEquals(ofRegina, moon())
    }

    @Test
    fun theSameDaysAgainKeepTheirMoon() {
        val day = forecastDay(LocalDate.of(2026, 12, 21))
        val adapter = DayForecastAdapter()
        adapter.setLocation(reginaPlace, regina.id)
        adapter.submitList(listOf(day))
        idleMainLooperUntil { adapter.texts(R.id.tvExpandedMoonPhase) != listOf(DASHES) }
        val before = adapter.texts(R.id.tvExpandedMoonPhase)

        adapter.setLocation(reginaPlace, regina.id)
        adapter.submitList(listOf(day.copy()))
        assertEquals("without a wait", before, adapter.texts(R.id.tvExpandedMoonPhase))
    }

    // The calendar week

    private fun newManager(): AstronomyDisplayManager {
        val activity = activities.open(AppCompatActivity::class.java)
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        return AstronomyDisplayManager(activity, binding, LocationPreferences(activity))
    }

    /** The viewing scores of the week read the cloud cover, so this map sees the thread that calculates them. */
    private class ThreadsThatRead(private val clouds: Map<Instant, Double>) : Map<Instant, Double> by clouds {
        val threads: MutableSet<Thread> = Collections.synchronizedSet(mutableSetOf())
        override val entries: Set<Map.Entry<Instant, Double>>
            get() {
                threads.add(Thread.currentThread())
                return clouds.entries
            }
    }

    @Test
    fun theCalendarWeekIsNotCalculatedOnTheMainThread() {
        val manager = newManager()
        val clouds = ThreadsThatRead(mapOf(Instant.EPOCH to 0.5))
        manager.setLocation(reginaPlace, regina.id) // First: a change of place forgets the clouds (R5.2).
        manager.currentHourlyCloudCoverMap = clouds
        manager.updateInlineLunarCalendarDisplay(reginaPlace)
        idleMainLooperUntil { manager.lunarCalendarAdapter.itemCount == 7 }

        assertTrue("the week was not calculated", clouds.threads.isNotEmpty())
        assertFalse("on the main thread", Looper.getMainLooper().thread in clouds.threads)
    }

    @Test
    fun theCalendarOfANewPlaceDoesNotShowTheOldOnesDays() {
        val manager = newManager()
        manager.setLocation(reginaPlace, regina.id)
        manager.updateInlineLunarCalendarDisplay(reginaPlace)
        idleMainLooperUntil { manager.lunarCalendarAdapter.itemCount == 7 }

        manager.setLocation(sydneyPlace, sydney.id)
        manager.updateInlineLunarCalendarDisplay(sydneyPlace)
        assertEquals("until its own days are there", 0, manager.lunarCalendarAdapter.itemCount)
        idleMainLooperUntil { manager.lunarCalendarAdapter.itemCount == 7 }
    }
}
