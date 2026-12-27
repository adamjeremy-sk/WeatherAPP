// Tests that the Moon's transit and nadir of a date are its crossings of the meridian on that date, and that a date can have none.
// Source: U.S. Naval Observatory, https://aa.usno.navy.mil/api/rstt/oneday, retrieved 2026-12-21 (src/test/resources/golden/usno-rstt/README.md).
// Tolerance: 60 s, from the prompt of gate R5.3 (the published times are rounded to the minute).
package com.weatherapp.libre

import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.almanac.LunarDayAdapter
import com.weatherapp.libre.almanac.MoonAlmanacManager
import com.weatherapp.libre.almanac.MoonTransits
import com.weatherapp.libre.golden.UsnoRiseSet
import com.weatherapp.libre.lunar.LunarCalculator
import com.weatherapp.libre.lunar.Observer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class MoonTransitTest {

    private companion object {
        const val UPPER_TRANSIT = "Upper Transit"
        const val TOLERANCE_SECONDS = 60.0

        /** One in each of the 28 files but Reykjavik's of 2026-11-12, where the Moon is below the horizon all day and no time is given. */
        const val PUBLISHED_TRANSITS = 27

        /** On the meridian the Moon is due south or due north; near the zenith one second is up to 0.05 degree of azimuth. */
        const val AZIMUTH_TOLERANCE_DEGREES = 0.1

        /**
         * The Moon crosses the meridian once less per synodic month (29.53 days) than the Sun, so the 365 days of 2026
         * miss 365 / 29.53 = 12.4 transits: 12 or 13 dates have none.
         */
        val DATES_WITHOUT_ONE = 12..13
    }

    private class City(val name: String, val latitude: Double, val longitude: Double, zoneName: String) {
        val zone: ZoneId = ZoneId.of(zoneName)
        val observer = Observer(latitude, longitude)
        val location = LocationItem(id = 1L, name = name, latitude = latitude, longitude = longitude)
    }

    private val calgary = City("Calgary", 51.0447, -114.0719, "America/Edmonton")
    private val cities = listOf(
        City("Regina", 50.4452, -104.6189, "America/Regina"),
        calgary,
        City("London", 51.5074, -0.1278, "Europe/London"),
        City("Sydney", -33.8688, 151.2093, "Australia/Sydney")
    )

    private fun solunar(city: City, date: LocalDate): SolunarDaySummary =
        runBlocking { SolunarManager().calculateSolunarForecast(listOf(date), city.zone, city.location) }.single()

    private fun shown(instant: Instant, zone: ZoneId) = AstroDisplayTime.nearestMinute(instant).atZone(zone)

    @Before
    fun with24Hours() = ShadowSettings.set24HourTimeFormat(true)

    @Test
    fun transit_matchesNavalObservatory() {
        val misses = mutableListOf<String>()
        val differences = mutableListOf<Double>()
        for (page in UsnoRiseSet.loadAll()) {
            val city = City(page.city.name, page.city.latitudeDegrees, page.city.longitudeDegrees, page.city.zone.id)
            for (published in page.moonEvents.filter { it.phenomenon == UPPER_TRANSIT }.map { it.instantUtc }) {
                val date = published.atZone(city.zone).toLocalDate()
                val actual = solunar(city, date).transit
                val difference = actual?.let { Duration.between(published, it).toMillis() / 1000.0 }
                val line = "${city.name} $date $UPPER_TRANSIT of the Moon | $published | $actual | $difference s"
                println("GOLDEN | $line")
                if (difference == null || abs(difference) > TOLERANCE_SECONDS) misses.add(line)
                if (difference != null) differences.add(abs(difference))
            }
        }
        println("GOLDEN | largest difference (s) | ${differences.maxOrNull()}")
        assertTrue("Outside the tolerance:\n" + misses.joinToString("\n"), misses.isEmpty())
        assertEquals("transits compared", PUBLISHED_TRANSITS, differences.size)
    }

    @Test
    fun everyTransitAndNadirOf2026IsOnTheMeridianAndOnItsDate() {
        val wrong = mutableListOf<String>()
        for (city in cities) {
            val days = generateSequence(LocalDate.of(2026, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == 2026 }
                .associateWith { MoonTransits.ofDate(it, city.zone, city.observer) }
            for ((kind, of) in listOf<Pair<String, (MoonTransits) -> Instant?>>("transit" to { it.transit }, "nadir" to { it.nadir })) {
                val found = days.mapNotNull { (date, transits) -> of(transits)?.let { date to it } }
                for ((date, instant) in found) {
                    val azimuth = LunarCalculator.topocentricHorizontalState(instant, city.observer).azimuthDegrees
                    val offMeridian = abs((azimuth + 90.0) % 180.0 - 90.0)
                    val shown = shown(instant, city.zone)
                    if (offMeridian > AZIMUTH_TOLERANCE_DEGREES) wrong.add("${city.name} $date $kind $shown: azimuth $azimuth")
                    if (shown.toLocalDate() != date) wrong.add("${city.name} $date $kind is shown on $shown")
                }
                for ((earlier, later) in found.map { it.second }.zipWithNext()) {
                    val hours = Duration.between(earlier, later).toMinutes() / 60.0
                    if (hours !in 24.0..26.0) wrong.add("${city.name} $kind: $hours hours from $earlier to $later")
                }
                val atMidnight = found.filter { (_, instant) -> shown(instant, city.zone).toLocalTime() == LocalTime.MIDNIGHT }.map { it.first }
                val without = days.keys - found.map { it.first }.toSet()
                println("TRANSIT | ${city.name} 2026 | dates without $kind | ${without.size} | shown at 00:00 | $atMidnight")
                if (without.size !in DATES_WITHOUT_ONE) wrong.add("${city.name}: ${without.size} dates without a $kind")
            }
        }
        assertTrue("${wrong.size} wrong:\n" + wrong.take(20).joinToString("\n"), wrong.isEmpty())
    }

    /** The audit of 2026-12-23 (M9) names this evening; the next transit is 24 hours and about 50 minutes later, on March 3. */
    @Test
    fun calgary_hasATransitLateOnMarch1AndNoneOnMarch2() {
        val march1 = solunar(calgary, LocalDate.of(2026, 3, 1))
        assertEquals("2026-03-01T23:54", shown(march1.transit!!, calgary.zone).toLocalDateTime().toString())

        val march2 = solunar(calgary, LocalDate.of(2026, 3, 2))
        assertNull(march2.transit)
        assertEquals("no major period around it", listOf("Nadir"), march2.majorPeriods.map { it.centerEvent })
    }

    // What the pages show for a date without a transit

    private fun <H : RecyclerView.ViewHolder> RecyclerView.Adapter<H>.expandedRow(clickId: Int?): View {
        val holder = createViewHolder(FrameLayout(ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_WeatherAPP)), 0)
        bindViewHolder(holder, 0)
        (clickId?.let { holder.itemView.findViewById(it) } ?: holder.itemView).performClick()
        bindViewHolder(holder, 0)
        return holder.itemView
    }

    @Test
    fun solunarRow_showsDashesForAMissingTransit() {
        val adapter = SolunarDayAdapter()
        adapter.submitList(listOf(solunar(calgary, LocalDate.of(2026, 3, 2))), calgary.zone)
        val text = adapter.expandedRow(null).findViewById<TextView>(R.id.tvSolunarTransitNadir).text.toString()
        assertTrue(text, Regex("""Transit: —— • Nadir: \d{2}:\d{2}""").matches(text))
    }

    private fun calendarTransit(date: LocalDate): String {
        val adapter = LunarDayAdapter()
        adapter.submitData(MoonAlmanacManager.getMoonAlmanac(date, 1, calgary.location, calgary.zone), 1, calgary.zone)
        return adapter.expandedRow(R.id.cardLunarDay).findViewById<TextView>(R.id.tvTransitInfo).text.toString()
    }

    @Test
    fun calendarRow_showsTheTransitDueSouthAndDashesWithoutOne() {
        val march1 = calendarTransit(LocalDate.of(2026, 3, 1))
        assertTrue(march1, march1.endsWith("Transit Azimuth: 180.0°"))
        assertEquals("Transit: ——", calendarTransit(LocalDate.of(2026, 3, 2)))
    }
}
