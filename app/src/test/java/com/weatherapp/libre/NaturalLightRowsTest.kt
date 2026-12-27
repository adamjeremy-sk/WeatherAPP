// Tests which rows the Natural Light list shows: after midnight today's list starts with what is still current of yesterday's evening.
// Source of the times: docs/sources/r2-reference/oracle/oracle.py, the independent model (sunalt and cross, elevation 0).
package com.weatherapp.libre

import android.content.Context
import android.view.ContextThemeWrapper
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarLightingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class NaturalLightRowsTest {

    private companion object {
        const val TOLERANCE_SECONDS = 60L
    }

    private class Place(val name: String, val latitude: Double, val longitude: Double, zone: String) {
        val zone: ZoneId = ZoneId.of(zone)
    }

    private val coruna = Place("A Coruna", 43.3623, -8.4115, "Europe/Madrid")
    private val nome = Place("Nome", 64.5011, -165.4064, "America/Nome")
    private val ottawa = Place("Ottawa", 45.4215, -75.6972, "America/Toronto")

    /** One row as the user sees it. */
    private data class Row(val name: String, val times: String, val isHighlighted: Boolean)

    private val context: Context = RuntimeEnvironment.getApplication()

    private fun Place.at(localTime: String): Instant = LocalDateTime.parse(localTime).atZone(zone).toInstant()

    /** What the Natural Light tab shows of [date] when it is [localNow] at [place]. */
    private fun shown(place: Place, date: String, localNow: String): List<Row> {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        val manager = AstronomyDisplayManager(activity, binding, LocationPreferences(activity))
        val adapter = SolarPhaseAdapter()
        val location = LocationItem(
            id = 1L, name = place.name, admin1 = "", country = "", latitude = place.latitude, longitude = place.longitude
        )
        manager.inlineSolarPhaseAdapter = adapter
        manager.setLocation(location, place.zone.id)
        manager.inlineGoldenDate = LocalDate.parse(date)
        manager.updateInlineGoldenHourDisplay(location, place.at(localNow))

        val parent = FrameLayout(ContextThemeWrapper(context, R.style.Theme_WeatherAPP))
        return (0 until adapter.itemCount).map { position ->
            val view = adapter.onCreateViewHolder(parent, 0).also { adapter.onBindViewHolder(it, position) }.itemView
            Row(
                name = view.findViewById<TextView>(R.id.tvPhaseName).text.toString(),
                times = view.findViewById<TextView>(R.id.tvPhaseTimeRange).text.toString(),
                isHighlighted = view.findViewById<MaterialCardView>(R.id.cardPhase).strokeWidth > 1
            )
        }
    }

    /** The engine's own list of [date], as the rows it would be shown in. */
    private fun ownRows(place: Place, date: String, localNow: String): List<Row> =
        SolarLightingEngine.solarPhasesOfDate(
            LocalDate.parse(date), place.zone, Observer(place.latitude, place.longitude), nowInstant = place.at(localNow)
        ).map { SolarPhaseText.withShownMinutes(it, place.zone, is24Hour = true) }
            .map { Row(it.getDisplayName(context), SolarPhaseText.timeRange(context, it), it.isCurrentActivePhase) }

    /** The shown start and end are the nearest minutes, so each is a minute that lies within the tolerance of the expected time. */
    private fun assertAddedRow(name: String, start: String, end: String, row: Row) {
        assertEquals(name, row.name)
        assertTrue("$name is highlighted", row.isHighlighted)
        val times = row.times.split(" – ").map { LocalTime.parse(it) }
        for ((expected, actual) in listOf(start, end).map { LocalTime.parse(it) }.zip(times)) {
            fun nearestMinute(time: LocalTime) = time.plusSeconds(30).truncatedTo(ChronoUnit.MINUTES)
            val earliest = nearestMinute(expected.minusSeconds(TOLERANCE_SECONDS))
            val latest = nearestMinute(expected.plusSeconds(TOLERANCE_SECONDS))
            assertTrue("$name: ${row.times}, expected $start – $end", actual in earliest..latest)
        }
        assertEquals("$name: two times in ${row.times}", 2, times.size)
    }

    @Before
    fun with24Hours() = ShadowSettings.set24HourTimeFormat(true)

    @Test
    fun coruna_afterMidnight_startsWithTheEveningsAstronomicalTwilight() {
        val rows = shown(coruna, "2026-06-21", "2026-06-21T00:10")
        assertAddedRow("Astronomical Twilight", "23:39:55", "00:38:25", rows.first())
        assertEquals(Row("Night", "00:38 – 04:32", false), rows[1])
        assertEquals("the rest is today's own list", ownRows(coruna, "2026-06-21", "2026-06-21T00:10"), rows.drop(1))
    }

    /**
     * The Sun sinks only to -2.063 degrees in this night, so the evening's golden hour lasts to its lower transit. Source of
     * the golden hour's times: the independent model of golden/golden-blue-hours/README.md.
     */
    @Test
    fun nome_afterMidnight_startsWithTheDaytimeOfTheDayBefore() {
        val rows = shown(nome, "2026-06-21", "2026-06-21T00:10")
        assertAddedRow("Daytime", "04:19:13", "01:47:32", rows.first())
        assertAddedRow("Golden Hour", "23:43:50", "03:03:26", rows[1])
        assertEquals("the rest is today's own list", ownRows(nome, "2026-06-21", "2026-06-21T00:10"), rows.drop(2))
    }

    /** At 00:10 on 2026-07-29 the Sun is still up, and below 6 degrees since 22:56: two phases of the evening are current. */
    @Test
    fun nome_afterMidnight_addsBothPhasesThatAreCurrent() {
        val rows = shown(nome, "2026-07-29", "2026-07-29T00:10")
        assertAddedRow("Daytime", "05:52:46", "00:20:58", rows[0])
        assertAddedRow("Golden Hour", "22:56:10", "01:15:00", rows[1])
        assertEquals("the rest is today's own list", ownRows(nome, "2026-07-29", "2026-07-29T00:10"), rows.drop(2))
    }

    @Test
    fun coruna_onceTheEveningIsOver_addsNoRow() {
        val rows = shown(coruna, "2026-06-21", "2026-06-21T00:45")
        assertEquals(ownRows(coruna, "2026-06-21", "2026-06-21T00:45"), rows)
        assertEquals(listOf(Row("Night", "00:38 – 04:32", true)), rows.filter { it.isHighlighted })
    }

    @Test
    fun ottawa_afterMidnightAndAtNoon_addsNoRow() {
        for ((now, current) in listOf("2026-06-21T00:10" to "Night", "2026-06-21T12:00" to "Daytime")) {
            val rows = shown(ottawa, "2026-06-21", now)
            assertEquals(now, ownRows(ottawa, "2026-06-21", now), rows)
            assertEquals(now, listOf(current), rows.filter { it.isHighlighted }.map { it.name })
        }
    }

    /** London in a zone about 12 hours off its own: yesterday's list has the same noon as today's. It is 13:10 there, so the Sun is up. */
    @Test
    fun placeInAZoneTwelveHoursAway_showsNoRowTwice() {
        val rows = shown(Place("London", 51.5074, -0.1278, "Pacific/Auckland"), "2026-06-11", "2026-06-11T00:10")
        assertEquals(rows.distinct(), rows)
        assertEquals(listOf("Daytime"), rows.filter { it.isHighlighted }.map { it.name })
    }

    @Test
    fun yesterdayAndTomorrow_addNoRow() {
        for (place in listOf(coruna, nome)) {
            for (date in listOf("2026-06-20", "2026-06-22")) {
                val now = "2026-06-21T00:10"
                assertEquals("${place.name} $date", ownRows(place, date, now), shown(place, date, now))
            }
        }
    }
}
