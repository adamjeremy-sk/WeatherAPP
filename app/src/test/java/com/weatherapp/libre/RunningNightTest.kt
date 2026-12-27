// Tests that after midnight the Dark Sky page, the Night Visibility page and the 4x2 widget start with the night that is still running.
// Source of the sunrise and sunset: U.S. Naval Observatory, golden/usno-rstt/usno_rstt_calgary_2026-11-12.json.
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.golden.UsnoRiseSet
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.robolectric.shadows.ShadowSettings

/** Calgary, the night from Wednesday 11 to Thursday 12 November 2026, three days after new moon. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class RunningNightTest {

    @get:Rule
    val activities = OpenActivities()

    private companion object {
        /** The published times are rounded to the minute and so are the shown ones. */
        const val TOLERANCE_MINUTES = 1L
        val THURSDAY: LocalDate = LocalDate.of(2026, 11, 12)
        val WEDNESDAY: LocalDate = LocalDate.of(2026, 11, 11)
    }

    private val context: Context = RuntimeEnvironment.getApplication()
    private val page = UsnoRiseSet.loadAll().single { it.city.name == "calgary" && it.dateUtc == THURSDAY }
    private val zone: ZoneId = page.city.zone
    private val calgary = LocationItem(
        id = 1L, name = "Calgary", admin1 = "Alberta", country = "Canada",
        latitude = page.city.latitudeDegrees, longitude = page.city.longitudeDegrees
    )

    private fun published(phenomenon: String): LocalTime =
        page.sunEvents.single { it.phenomenon == phenomenon }.instantUtc.atZone(zone).toLocalTime()

    private fun at(time: String): Instant = THURSDAY.atTime(LocalTime.parse(time)).atZone(zone).toInstant()

    private fun shown(instant: Instant): String =
        AstroDisplayTime.nearestMinute(instant).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))

    /** One row: its date line (null when hidden), start and end. */
    private data class Row(val date: String?, val start: LocalTime, val end: LocalTime)

    private fun <H : RecyclerView.ViewHolder> rowsOf(adapter: RecyclerView.Adapter<H>, timeId: Int, dateId: Int): List<Row> {
        val holder = adapter.createViewHolder(FrameLayout(ContextThemeWrapper(context, R.style.Theme_WeatherAPP)), 0)
        return (0 until adapter.itemCount).map { position ->
            adapter.bindViewHolder(holder, position)
            val date = holder.itemView.findViewById<TextView>(dateId)
            val (start, end) = holder.itemView.findViewById<TextView>(timeId).text.split(" – ").map { LocalTime.parse(it) }
            Row(date.text.toString().takeIf { date.visibility == View.VISIBLE }, start, end)
        }
    }

    private fun newManager(): AstronomyDisplayManager {
        val activity = activities.open(AppCompatActivity::class.java)
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        return AstronomyDisplayManager(activity, binding, LocationPreferences(activity)).also { it.setLocation(calgary, zone.id) }
    }

    private fun nightVisibilityAt(time: String): List<Row> {
        val manager = newManager()
        manager.updateNightVisDisplay(calgary, null, at(time))
        idleMainLooperUntil { manager.nightVisAdapter.itemCount > 0 }
        return rowsOf(manager.nightVisAdapter, R.id.tvPeriodTimeRange, R.id.tvPeriodDateHeader)
    }

    private fun darkSkyAt(time: String): List<Row> {
        val manager = newManager()
        manager.updateDarkSkyDisplay(calgary, at(time))
        idleMainLooperUntil { manager.darkSkyAdapter.itemCount > 0 }
        return rowsOf(manager.darkSkyAdapter, R.id.tvWindowTimeRange, R.id.tvWindowDateHeader)
    }

    private fun assertNear(message: String, expected: LocalTime, actual: LocalTime) = assertTrue(
        "$message: $actual instead of $expected", Duration.between(expected, actual).abs() <= Duration.ofMinutes(TOLERANCE_MINUTES)
    )

    private fun periodRunningAt(now: Instant): VisibilityPeriod = runBlocking {
        NightVisibilityManager().calculateVisibilityPeriods(listOf(WEDNESDAY), zone, calgary).single().periods
            .single { !now.isBefore(it.startUtc) && now.isBefore(it.endUtc) }
    }

    private fun darkWindowRunningAt(now: Instant): DarkSkyWindow = runBlocking {
        DarkSkyManager().calculateDarkSkyWindows(listOf(WEDNESDAY), zone, calgary).single().windows
            .single { !now.isBefore(it.startUtc) && now.isBefore(it.endUtc) }
    }

    @Before
    fun with24Hours() = ShadowSettings.set24HourTimeFormat(true)

    @Test
    fun nightVisibility_atOneOClockStartsWithTheRunningPeriodAndThenTheComingNight() {
        val rows = nightVisibilityAt("01:00")

        assertEquals("the true start of the running period", shown(periodRunningAt(at("01:00")).startUtc), rows.first().start.toString())
        assertTrue("it began before midnight: ${rows.first()}", rows.first().start.isAfter(LocalTime.NOON))
        assertEquals("WED, NOV 11", rows.first().date)
        assertEquals("only what began yesterday is dated", emptyList<Row>(), rows.drop(1).filter { it.date != null })

        val firstOfTheComingNight = rows.drop(1).indexOfFirst { it.start.isAfter(LocalTime.NOON) } + 1
        assertNear("the running night ends with the sunrise", published(UsnoRiseSet.RISE), rows[firstOfTheComingNight - 1].end)
        assertNear("the coming one begins with the sunset", published(UsnoRiseSet.SET), rows[firstOfTheComingNight].start)
    }

    @Test
    @Config(qualifiers = "fr")
    fun nightVisibility_namesTheDayOfTheRunningPeriodInFrench() {
        assertEquals("MER. 11 NOV.", nightVisibilityAt("01:00").first().date)
    }

    @Test
    fun nightVisibility_afterTheSunriseAndAtNoonStartsWithTheComingNight() {
        // 09:00 is after the sunrise with Alberta's winter time (UTC-7) and without it (UTC-6, time zone data from 2026c on).
        for (time in listOf("09:00", "12:00")) {
            val rows = nightVisibilityAt(time)
            assertNear(time, published(UsnoRiseSet.SET), rows.first().start)
            assertEquals("$time: no dates", emptyList<Row>(), rows.filter { it.date != null })
        }
    }

    @Test
    fun darkSky_atOneOClockStartsWithTheRunningWindowAndItsOwnDate() {
        val rows = darkSkyAt("01:00")
        val running = darkWindowRunningAt(at("01:00"))

        assertEquals(shown(running.startUtc), rows.first().start.toString())
        assertEquals(shown(running.endUtc), rows.first().end.toString())
        assertEquals("WED, NOV 11", rows.first().date)
        assertTrue("then tonight: $rows", rows.drop(1).first().date == "THU, NOV 12")
    }

    @Test
    fun darkSky_afterTheLastDarknessAndAtNoonIsTheListOfTheSevenComingNights() {
        val expected = runBlocking {
            DarkSkyManager().calculateDarkSkyWindows((0L..6L).map { THURSDAY.plusDays(it) }, zone, calgary).flatMap { it.windows }
        }.map { shown(it.startUtc) to shown(it.endUtc) }
        for (time in listOf("07:00", "12:00")) {
            assertEquals(time, expected, darkSkyAt(time).map { it.start.toString() to it.end.toString() })
        }
    }

    // The 4x2 widget

    private fun widgetAt(time: String): View {
        initializeWorkManagerWithoutWidgetSync(context)
        val prefs = LocationPreferences(context)
        context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
            .edit().putInt("app_location_tab_count", 1).apply()
        prefs.saveTabLocation(0, calgary)
        val model = prefs.getActiveModelForLocation(calgary).openMeteoKey
        val key = String.format(Locale.US, "cache_v2_%.4f_%.4f_%s", calgary.latitude, calgary.longitude, model)
        val json = """{"latitude": 51.0447, "longitude": -114.0719, "timezone": "${zone.id}", "current": {"weather_code": 2}}"""
        prefs.savePersistentCache(key, json, at(time).toEpochMilli())

        val manager = shadowOf(AppWidgetManager.getInstance(context))
        val id = manager.createWidget(WeatherWidgetProvider4x2::class.java, R.layout.widget_layout_4x2)
        manager.addBoundWidget(id, AppWidgetProviderInfo().also {
            it.provider = ComponentName(context, WeatherWidgetProvider4x2::class.java)
            it.initialLayout = R.layout.widget_layout_4x2
        })
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(context, id, Clock.fixed(at(time), ZoneOffset.UTC)) }
        shadowOf(Looper.getMainLooper()).idle()
        return manager.getViewFor(id)
    }

    @Test
    fun widget_atOneOClockShowsTheRunningNight() {
        val widget = widgetAt("01:00")
        val running = darkWindowRunningAt(at("01:00"))

        val darkSky = widget.findViewById<TextView>(R.id.tv_widget_dark_sky_period).text.toString()
        assertTrue(darkSky, darkSky.endsWith(": ${shown(running.startUtc)} - ${shown(running.endUtc)}"))
        // Deep in a night without a Moon; the evening of today begins with "Bright Night", at sunset.
        assertEquals("Night Visibility: No Natural Light", widget.findViewById<TextView>(R.id.tv_widget_night_vis).text.toString())
    }

    @Test
    fun widget_atNoonShowsTheComingNight() {
        val widget = widgetAt("12:00")
        val coming = runBlocking { DarkSkyManager().calculateDarkSkyWindows(listOf(THURSDAY), zone, calgary) }.single().windows.first()

        val darkSky = widget.findViewById<TextView>(R.id.tv_widget_dark_sky_period).text.toString()
        assertTrue(darkSky, darkSky.endsWith(": ${shown(coming.startUtc)} - ${shown(coming.endUtc)}"))
        // The darkest of the coming night, not the bright dusk that it begins with
        assertEquals("Night Visibility: No Natural Light", widget.findViewById<TextView>(R.id.tv_widget_night_vis).text.toString())
    }
}
