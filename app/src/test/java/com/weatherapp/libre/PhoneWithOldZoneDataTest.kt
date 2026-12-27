// Tests that a place keeps right times on a phone whose zone data is old: there the offset of the answer is the place's zone (N-60).
package com.weatherapp.libre

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.gson.Gson
import com.weatherapp.libre.almanac.LunarDayAdapter
import com.weatherapp.libre.almanac.MoonAlmanacDay
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.lunar.MoonPhaseCalculator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone

/**
 * The answers here give an offset that the zone's rules do not give, as an answer of the service does on a phone with old
 * data. The zones and dates are ones on which every version of the tz database agrees, so the machine's data does not matter:
 * Edmonton before March 2026 (-07:00), Toronto in winter (-05:00), Regina (-06:00 all year).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class PhoneWithOldZoneDataTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val regina: ZoneId = ZoneId.of("America/Regina")
    private val ottawa = LocationItem(id = 1L, name = "Ottawa", latitude = 45.4215, longitude = -75.6972)
    private var screen: MainScreenHarness? = null
    private lateinit var savedZone: TimeZone

    @Before
    fun setUp() {
        savedZone = TimeZone.getDefault()
        // Fourteen hours ahead of UTC: a time in the phone's zone cannot pass for the place's.
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
        ShadowSettings.set24HourTimeFormat(true)
    }

    @After
    fun tearDown() {
        screen?.close()
        TimeZone.setDefault(savedZone)
    }

    /** An answer fetched at [fetched], named [zone], whose offset is [hours] and not the one of the zone's rules. */
    private fun disagreeing(zone: ZoneId, fetched: Instant, hours: Int): String {
        val json = forecastJson(zone, fetched, 5.0)
        val byTheRules = "\"utc_offset_seconds\":${zone.rules.getOffset(fetched).totalSeconds},"
        assertTrue(byTheRules, byTheRules in json && zone.rules.getOffset(fetched) != ZoneOffset.ofHours(hours))
        return json.replace(byTheRules, "\"utc_offset_seconds\":${hours * 3600},")
    }

    private fun parse(json: String): WeatherResponse = Gson().fromJson(json, WeatherResponse::class.java)

    // What is shown where the offset and the rules disagree

    @Test
    fun theMainCardTellsTheTimeOfTheFetchByTheOffsetOfTheAnswer() {
        ShadowSettings.set24HourTimeFormat(false)
        val main = MainScreenHarness().also { screen = it }
        val fetched = Instant.parse("2026-01-14T19:30:00Z")
        main.preferences.storeForecastFile(edmonton, disagreeing(edmontonZone, fetched, -6), fetched.toEpochMilli())

        main.open()
        main.await("the end of a load") { main.main.binding.pbLoading.visibility == View.GONE }

        assertEquals("Forecast from Wed, Jan 14 • 1:30 PM", main.text(R.id.tvSelectedDateHeader))
    }

    /** The temperature of an hour of [forecastJson] is that hour of the day, so a row must stand at it. */
    @Test
    fun theHourlyListShowsTheHoursOfTheAnswersOffset() {
        val main = MainScreenHarness().also { screen = it }
        val fetched = minutesAgo(0)
        main.preferences.storeForecastFile(edmonton, disagreeing(regina, fetched, -4), fetched.toEpochMilli())

        main.open()
        main.await("the end of a load") { main.main.binding.pbLoading.visibility == View.GONE }

        val time = Regex("(\\d\\d):00")
        val temperature = Regex("(\\d+)°C")
        val hours = main.rowsOf(R.id.rvInlineHourly).mapNotNull { texts ->
            val shown = texts.firstNotNullOfOrNull { time.matchEntire(it) } ?: return@mapNotNull null
            shown.groupValues[1].toInt() to texts.firstNotNullOfOrNull { temperature.matchEntire(it) }!!.groupValues[1].toInt()
        }
        assertTrue("rows: ${hours.size}", hours.size >= 30)
        hours.forEach { (label, hourOfTheAnswer) -> assertEquals(hourOfTheAnswer, label) }
    }

    /**
     * golden/usno-rstt/usno_rstt_ottawa_2026-12-21.json: the Sun sets at 21:22 UT, which is 17:22 at -04:00. The app is within
     * a minute of it.
     */
    private val sunsetAtMinusFour = setOf("17:21", "17:22", "17:23")

    private val noonInOttawa = Instant.parse("2026-12-21T17:00:00Z")

    @Test
    fun theNaturalLightPageShowsSunsetByTheOffsetOfTheAnswer() {
        val response = parse(disagreeing(montrealZone, noonInOttawa, -4))
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        val manager = AstronomyDisplayManager(activity, binding, LocationPreferences(activity))
        val adapter = SolarPhaseAdapter()
        manager.inlineSolarPhaseAdapter = adapter

        manager.setLocation(ottawa, response.placeZone().id)
        manager.inlineGoldenDate = LocalDate.parse("2026-12-21")
        manager.updateInlineGoldenHourDisplay(ottawa, noonInOttawa)

        val parent = FrameLayout(ContextThemeWrapper(context, R.style.Theme_WeatherAPP))
        val rows = (0 until adapter.itemCount).map { position ->
            val holder = adapter.createViewHolder(parent, 0)
            adapter.bindViewHolder(holder, position)
            holder.itemView.allTexts()
        }
        val sunset = rows.single { "Sunset" in it }
        assertTrue("$sunset", sunset.any { it in sunsetAtMinusFour })
    }

    @Test
    fun theWidgetShowsSunsetByTheOffsetOfTheAnswer() {
        initializeWorkManagerWithoutWidgetSync(context)
        val preferences = LocationPreferences(context)
        preferences.saveTabCount(1)
        preferences.saveTabLocation(0, ottawa)
        preferences.storeForecastFile(ottawa, disagreeing(montrealZone, noonInOttawa, -4), noonInOttawa.toEpochMilli())

        val sunset = drawWidgetAt(context, noonInOttawa).findViewById<TextView>(R.id.tv_widget_sunset).text.toString()

        assertTrue(sunset, sunset.removePrefix("↓ ") in sunsetAtMinusFour)
    }

    /** 06:30 UTC on the 15th is 00:30 of the 15th at -06:00, and still 23:30 of the 14th at -07:00. */
    @Test
    fun todayBeginsAtTheMidnightOfTheAnswersOffset() {
        val response = parse(disagreeing(edmontonZone, Instant.parse("2026-01-14T19:30:00Z"), -6))
        val clock = Clock.fixed(Instant.parse("2026-01-15T06:30:00Z"), ZoneOffset.UTC)

        val days = WeatherRepository().processDailyForecast(response, edmonton.latitude, edmonton.longitude, "EEE, MMM d", clock)
        val today = WeatherRepository().processTodayForecast(response, edmonton.latitude, edmonton.longitude, "EEE, MMM d", clock)

        assertEquals("2026-01-15", days.first().dateString)
        assertEquals(0, days.first().dayOffset)
        assertEquals("2026-01-15", today?.dateString)
        assertEquals(21.0 to 1.0, todayHighLow(response, clock))
    }

    /** India is at +05:30 and Newfoundland in winter at -03:30: an answer half an hour from that disagrees. */
    @Test
    fun aDifferenceOfHalfAnHourIsEnough() {
        for ((name, seconds) in listOf("Asia/Kolkata" to 18000, "America/St_Johns" to -10800)) {
            val response = parse(forecastJson(ZoneId.of(name), winter, 5.0)).copy(utcOffsetSeconds = seconds)
            assertEquals(name, ZoneOffset.ofTotalSeconds(seconds), response.placeZone())
        }
    }

    @Test
    fun anOffsetBehindThePhonesRulesIsUsedToo() {
        val response = edmontonAnswer().copy(utcOffsetSeconds = -28800)
        assertEquals(ZoneOffset.ofHours(-8), response.placeZone())
    }

    // Where nothing changes

    private val winter = Instant.parse("2026-01-14T19:30:00Z")

    @Test
    fun aZoneHalfAnHourFromTheWholeHoursThatAgreesKeepsItsName() {
        for ((name, seconds) in listOf("Asia/Kolkata" to 19800, "America/St_Johns" to -12600)) {
            val response = parse(forecastJson(ZoneId.of(name), winter, 5.0))
            assertEquals(name, seconds, response.utcOffsetSeconds)
            assertEquals(name, ZoneId.of(name), response.placeZone())
        }
    }

    private fun edmontonAnswer() = parse(forecastJson(edmontonZone, winter, 5.0))

    /** The zone keeps its name, so a date in July has the summer time of Edmonton, -06:00, though the answer says -07:00. */
    @Test
    fun aZoneThatAgreesKeepsItsNameAndItsClockChanges() {
        val zone = edmontonAnswer().placeZone()
        assertEquals(edmontonZone, zone)

        val peak = Instant.parse("2026-07-29T14:36:00Z")
        val day = MoonAlmanacDay(
            date = LocalDate.parse("2026-07-29"),
            primaryPhase = MoonPhaseCalculator.phaseAt(peak),
            distanceKm = 400000.0,
            eclipseInfo = null,
            moonrise = null,
            moonset = null,
            exactPhasePeakTime = peak,
        )
        val adapter = LunarDayAdapter()
        adapter.submitData(listOf(day), 1, zone)
        val holder = adapter.createViewHolder(FrameLayout(ContextThemeWrapper(context, R.style.Theme_WeatherAPP)), 0)
        adapter.bindViewHolder(holder, 0)

        val shown = holder.itemView.findViewById<TextView>(R.id.tvIlluminationText).text.toString()
        assertTrue(shown, shown.endsWith("Peak: 08:36"))
    }

    /** Toronto went from -04:00 to -05:00 on 2025-11-02 at 06:00 UTC. The offset agrees with the rules at the fetch. */
    @Test
    fun aForecastFetchedBeforeAClockChangeKeepsItsZoneAfterIt() {
        val response = parse(forecastJson(montrealZone, Instant.parse("2025-11-01T16:00:00Z"), 5.0))
        assertEquals(-14400, response.utcOffsetSeconds)

        assertEquals(montrealZone, response.placeZone())
        // 04:30 UTC on the 3rd is 23:30 of the 2nd in Toronto by then, and would be 00:30 of the 3rd at -04:00.
        assertEquals(LocalDate.parse("2025-11-02"), response.dateAtPlace(Instant.parse("2025-11-03T04:30:00Z")))
    }

    @Test
    fun anAnswerWithoutAnOffsetIsShownByItsZone() {
        val response = parse(forecastJson(edmontonZone, winter, 5.0, withOffset = false))
        assertEquals(edmontonZone, response.placeZone())
    }

    @Test
    fun anAnswerWithoutAZoneIsShownByItsOffset() {
        val response = edmontonAnswer().copy(timezone = null)
        assertEquals(ZoneOffset.ofHours(-7), response.placeZone())
    }

    @Test
    fun anUnknownZoneNameIsShownByTheOffset() {
        val response = edmontonAnswer().copy(timezone = "America/Nowhere")
        assertEquals(ZoneOffset.ofHours(-7), response.placeZone())
    }

    /** A file of an old version does not say when it was fetched, so there is no moment to compare at. */
    @Test
    fun withoutTheTimeOfTheFetchTheZoneIsKept() {
        val response = parse(disagreeing(edmontonZone, winter, -6)).also { it.fetchedAtEpochMillis = 0L }
        assertEquals(edmontonZone, response.placeZone())
    }

    /** An offset of zero has the id "Z", which travels as text to the pages like any other. */
    @Test
    fun theZoneOfAnOffsetCanBeReadFromItsId() {
        for (hours in listOf(-6, 0, 5)) {
            val zone = parse(disagreeing(edmontonZone, winter, hours)).placeZone()
            assertEquals(ZoneOffset.ofHours(hours), zone)
            assertEquals(zone, zoneNamed(zone.id))
        }
    }
}
