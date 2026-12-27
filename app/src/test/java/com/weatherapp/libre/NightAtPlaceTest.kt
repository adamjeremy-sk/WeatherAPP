// Tests when it counts as night at a place, against published sunrises and sunsets, and that the card follows the clock.
// Source of the sunrises and sunsets: U.S. Naval Observatory, golden/usno-rstt/.
package com.weatherapp.libre

import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.golden.UsnoRiseSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NightAtPlaceTest {

    @get:Rule
    val activities = OpenActivities()

    private val longyearbyen = LocationItem(id = 3L, name = "Longyearbyen", latitude = 78.22, longitude = 15.65)

    private fun utc(time: String): Instant = LocalDateTime.parse(time).toInstant(ZoneOffset.UTC)

    @Test
    fun nightBeginsAtThePublishedSunsetAndEndsAtThePublishedSunrise() {
        val margin = Duration.ofMinutes(2) // the published times are rounded to the minute
        var events = 0
        for (page in UsnoRiseSet.loadAll()) {
            val place = LocationItem(name = page.city.name, latitude = page.city.latitudeDegrees, longitude = page.city.longitudeDegrees)
            for (event in page.sunEvents) {
                if (event.phenomenon != UsnoRiseSet.RISE && event.phenomenon != UsnoRiseSet.SET) continue
                val isSet = event.phenomenon == UsnoRiseSet.SET
                val name = "${page.city.name} ${event.phenomenon} ${event.instantUtc}"
                assertEquals("before $name", !isSet, isNightAt(place, event.instantUtc.minus(margin)))
                assertEquals("after $name", isSet, isNightAt(place, event.instantUtc.plus(margin)))
                events++
            }
        }
        assertTrue("$events events", events > 40)
    }

    @Test
    fun underTheMidnightSunItIsNeverNightAndInThePolarNightAlways() {
        for (hour in 0L..23L) {
            assertFalse("June, $hour h", isNightAt(longyearbyen, utc("2026-06-21T00:00").plus(Duration.ofHours(hour))))
            assertTrue("December, $hour h", isNightAt(longyearbyen, utc("2026-12-21T00:00").plus(Duration.ofHours(hour))))
        }
    }

    /** The hours of a sunset in Edmonton (about 16:50 in mid-January, UTC-7), far ahead so that the list never depends on today. */
    @Test
    fun theHourlyListChangesFromSunToMoonAcrossASunset() {
        val activity = activities.open(AppCompatActivity::class.java)
        activity.setTheme(R.style.Theme_WeatherAPP)
        val adapter = HourlyForecastAdapter()
        val hours = listOf("2100-01-15T22:00", "2100-01-16T02:00").map { HourlyForecast(time = utc(it), weatherCode = 0) }
        adapter.submitForecastData(hours, "America/Edmonton", edmonton)
        val holder = adapter.createViewHolder(android.widget.FrameLayout(activity), 0) as HourlyForecastAdapter.RowViewHolder

        val icons = (0 until adapter.itemCount).filter { adapter.getItemViewType(it) == 0 }.map {
            adapter.bindViewHolder(holder, it)
            shadowOf(holder.binding.ivHourlyConditionIcon.drawable).createdFromResId
        }

        assertEquals(listOf(R.drawable.ic_condition_clear_sky, R.drawable.ic_condition_clear_night), icons)
    }

    /** While the screen is open only the header is drawn again each minute; the icon goes with it. */
    @Test
    fun theCardChangesToTheMoonWhenTheSunSetsWhileItIsShown() {
        val activity = activities.open(AppCompatActivity::class.java)
        activity.setTheme(R.style.Theme_WeatherAPP)
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        val preferences = LocationPreferences(activity)
        val card = TodayCard(activity, binding, preferences, AstronomyDisplayManager(activity, binding, preferences))
        val byDay = utc("2026-01-15T22:00")
        val response = com.google.gson.Gson()
            .fromJson(forecastJson(edmontonZone, byDay, 5.0), WeatherResponse::class.java)
        val day = WeatherRepository().processTodayForecast(
            response, edmonton.latitude, edmonton.longitude, "EEE, MMM d", Clock.fixed(byDay, ZoneOffset.UTC)
        )!!
        fun icon() = shadowOf(binding.root.findViewById<ImageView>(R.id.ivMainConditionIcon).drawable).createdFromResId
        card.show(day, response.current!!.copy(weatherCode = 0), edmonton, edmontonZone.id, byDay, isPresent = true, saysItsAge = false)
        assertEquals(R.drawable.ic_condition_clear_sky, icon())

        card.showTime(day, edmontonZone.id, utc("2026-01-16T02:00"))

        assertEquals(R.drawable.ic_condition_clear_night, icon())
    }

    /** Not a check: it prints what 36 hours cost, once the code is warm. */
    @Test
    fun costOf36Hours() {
        val times = (0L until 36L).map { utc("2026-01-15T00:00").plus(Duration.ofHours(it)) }
        repeat(50) { times.forEach { isNightAt(edmonton, it) } }
        val start = System.nanoTime()
        times.forEach { isNightAt(edmonton, it) }
        println("isNightAt for 36 hours: ${(System.nanoTime() - start) / 1000} µs")
    }
}
