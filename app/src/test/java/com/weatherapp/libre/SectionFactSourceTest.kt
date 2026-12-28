// Tests what the key facts say at fixed moments: around midnight, in the far north, with little or no forecast, and the minute in which they change.
package com.weatherapp.libre

import com.google.gson.Gson
import com.weatherapp.libre.lunar.Observer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** The expected times are those of the lists of the pages, which have their own golden tests. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class SectionFactSourceTest {

    /**
     * For Edmonton: 7 hours behind UTC in winter. Alberta itself stays at 6 since 2026-11-01, which only a Java with zone
     * data from 2026c on knows; the rules of Denver are the same in both.
     */
    private val mountainTime = ZoneId.of("America/Denver")
    private val longyearbyen = LocationItem(id = 9L, name = "Longyearbyen", country = "Norway", latitude = 78.22, longitude = 15.65)
    private val oslo = ZoneId.of("Europe/Oslo")

    private fun source() = SectionFactSource(
        RuntimeEnvironment.getApplication(), WeatherRepository(), DarkSkyManager(), NightVisibilityManager(), SolunarManager()
    )

    @Before
    fun with24Hours() = ShadowSettings.set24HourTimeFormat(true)

    private fun at(time: String, zoneId: ZoneId = mountainTime): Instant = LocalDateTime.parse(time).atZone(zoneId).toInstant()

    private fun inputs(
        now: Instant,
        place: LocationItem = edmonton,
        zoneId: ZoneId = mountainTime,
        fetched: Instant = now,
        unitSystem: UnitSystem = UnitSystem.METRIC,
        change: (String) -> String = { it }
    ) = FactInputs(place, zoneId, Gson().fromJson(change(forecastJson(zoneId, fetched, 5.5)), WeatherResponse::class.java), unitSystem, true, now)

    private fun fact(section: InlineSubTab, inputs: FactInputs): SectionFact? = runBlocking { source().factOf(section, inputs) }

    private fun text(section: InlineSubTab, inputs: FactInputs): String? = fact(section, inputs)?.text

    // Natural Light

    private fun rows(date: String, place: LocationItem = edmonton, zoneId: ZoneId = mountainTime): List<SolarPhaseDetail> = naturalLightRows(
        LocalDate.parse(date), zoneId, Observer(place.latitude, place.longitude, place.elevationMeters), at("2000-01-01T00:00", zoneId), is24Hour = true
    )

    private fun endOf(kind: SolarPhaseKind, date: String): String = rows(date).single { it.kind == kind }.timeRangeText.substringAfter(" – ")

    /** The page cuts the night at midnight. */
    @Test
    fun theNightLastsUntilTheNextMorningBeforeAndAfterMidnight() {
        val morning = endOf(SolarPhaseKind.NIGHT_MORNING, "2026-12-27")
        assertTrue(morning, morning.startsWith("06:"))
        for (time in listOf("2026-12-26T21:00", "2026-12-26T23:59:59", "2026-12-27T00:00", "2026-12-27T03:00")) {
            assertEquals(time, "Night until $morning", text(InlineSubTab.NATURAL_LIGHT, inputs(at(time))))
        }
    }

    /** In June the Sun of London stays above -18°: its night is a twilight, and the page cuts that at midnight too. */
    @Test
    fun aBrightNightLastsUntilTheMorningToo() {
        val london = LocationItem(id = 8L, name = "London", country = "United Kingdom", latitude = 51.5072, longitude = -0.1276)
        val zoneId = ZoneId.of("Europe/London")
        val morning = rows("2026-06-21", london, zoneId).first()
        assertEquals(SolarPhaseKind.ASTRONOMICAL_TWILIGHT_MORNING to "00:00", morning.kind to morning.timeRangeText.substringBefore(" – "))
        for (time in listOf("2026-06-20T23:58", "2026-06-21T00:30")) {
            val expected = "Astronomical Twilight until ${morning.timeRangeText.substringAfter(" – ")}"
            assertEquals(time, expected, text(InlineSubTab.NATURAL_LIGHT, inputs(at(time, zoneId), london, zoneId)))
        }
    }

    /** "Until 16:19" ends when it is 16:19 on the clock, not up to half a minute before or after it. */
    @Test
    fun aPhaseIsOverInTheMinuteThatItNames() {
        var now = at("2026-12-26T12:00")
        val names = mutableListOf<String>()
        while (names.lastOrNull() != "Night") {
            val fact = text(InlineSubTab.NATURAL_LIGHT, inputs(now))!!
            val (name, end) = fact.split(" until ")
            names.add(name)
            now = at("2026-12-26T$end")
            if (name == "Night") break
            // A narrower phase can begin before the end: the golden hour in the daytime
            val last = text(InlineSubTab.NATURAL_LIGHT, inputs(now.minusMillis(1)))!!
            val first = text(InlineSubTab.NATURAL_LIGHT, inputs(now))!!
            assertTrue("$end is still named the minute before: $last", last == fact || !last.startsWith(name))
            assertFalse("$first at $end", first.endsWith(" until $end"))
            if (" at " in first) now = now.plusSeconds(300) // sunset
        }
        assertTrue("$names", names.size >= 4 && "Daytime" in names)
    }

    /** While a fact stands, it is true: worked out again at any minute before [SectionFact.changesAt] it is the same. */
    @Test
    fun everyFactIsTrueUntilItSaysThatItChanges() {
        val start = at("2026-12-26T00:00")
        for (section in listOf(InlineSubTab.NATURAL_LIGHT, InlineSubTab.DARK_SKY, InlineSubTab.NIGHT_VISIBILITY, InlineSubTab.HOURLY, InlineSubTab.LUNAR_CALENDAR)) {
            var known: SectionFact? = null
            for (minute in 0L until 24 * 60 step 7) {
                val inputs = inputs(start.plusSeconds(minute * 60), fetched = start)
                val now = fact(section, inputs)
                val before = known
                if (before != null && before.changesAt?.isAfter(inputs.moment) != false) assertEquals("$section at minute $minute", before.text, now?.text)
                known = now
            }
        }
    }

    @Test
    fun sunsetHasATimeAndNoEnd() {
        val sunset = rows("2026-12-26").single { it.kind == SolarPhaseKind.SUNSET }.timeRangeText
        val fact = fact(InlineSubTab.NATURAL_LIGHT, inputs(at("2026-12-26T$sunset")))!!
        assertEquals("Sunset at $sunset", fact.text)
        assertTrue("Asked again in the next minute", fact.changesAt!! <= at("2026-12-26T$sunset").plusSeconds(60))
    }

    // The far north

    @Test
    fun inThePolarNight() {
        val inputs = inputs(at("2026-12-26T12:00", oslo), longyearbyen, oslo)
        assertEquals("Polar Night", text(InlineSubTab.NATURAL_LIGHT, inputs))
        assertEquals("Polar Night", text(InlineSubTab.DARK_SKY, inputs))
        assertEquals("Polar Night", text(InlineSubTab.NIGHT_VISIBILITY, inputs))
        assertNotNull(text(InlineSubTab.SOLUNAR, inputs))
    }

    @Test
    fun underTheMidnightSun() {
        val inputs = inputs(at("2026-06-21T12:00", oslo), longyearbyen, oslo)
        assertEquals("Midnight Sun", text(InlineSubTab.NATURAL_LIGHT, inputs))
        assertEquals("No True Dark Sky tonight", text(InlineSubTab.DARK_SKY, inputs))
        assertEquals("Midnight Sun", text(InlineSubTab.NIGHT_VISIBILITY, inputs))
    }

    // Dark Sky and Night Visibility

    /** After midnight tonight is still the night that began yesterday. */
    @Test
    fun afterMidnightTheRunningNightIsMeant() = runBlocking {
        val windows = DarkSkyManager().calculateDarkSkyWindows(listOf(LocalDate.parse("2026-12-26")), mountainTime, edmonton).single().windows
        val last = windows.last()
        val end = timeOfDay(RuntimeEnvironment.getApplication(), last.endUtc, mountainTime)
        val fact = fact(InlineSubTab.DARK_SKY, inputs(last.endUtc.minusSeconds(600)))!!
        assertTrue("${fact.text}, end $end", "– $end •" in fact.text)
        assertTrue("$end is after midnight", end < "12:00")

        val over = fact(InlineSubTab.DARK_SKY, inputs(last.endUtc.plusSeconds(60)))!!
        assertFalse("The next evening: ${over.text}", over.text == fact.text)
    }

    /** The Moon rises in the evening: the dark window ends there, and one of a poor quality follows. */
    @Test
    fun aWindowThatIsOverGivesWayToTheNextOneBeforeMidnight() = runBlocking {
        val windows = DarkSkyManager().calculateDarkSkyWindows(listOf(LocalDate.parse("2026-12-26")), mountainTime, edmonton).single().windows
        val (first, second) = windows.map { window ->
            listOf(window.startUtc, window.endUtc).joinToString(" – ") { timeOfDay(RuntimeEnvironment.getApplication(), it, mountainTime) }
        }
        val end = windows.first().endUtc
        assertTrue("$windows", end < at("2026-12-26T23:00"))
        for ((now, hours) in listOf(end.minusSeconds(120) to first, end.plusSeconds(60) to second, at("2026-12-26T23:58") to second)) {
            assertEquals("$now", hours, text(InlineSubTab.DARK_SKY, inputs(now))!!.substringBefore(" •"))
        }
    }

    /** Under the Moon the clouds make the night darker: the fact counts them, as the page does. */
    @Test
    fun theNightFactCountsTheClouds() = runBlocking {
        val now = at("2026-12-26T12:00")
        fun covered(percent: Int) = inputs(now) { it.replace(Regex(""""cloud_cover":\[[0-9,]*]"""), "\"cloud_cover\":[${List(192) { percent }.joinToString(",")}]") }
        val facts = listOf(0, 100).map { percent ->
            val inputs = covered(percent)
            val clouds = HourlyMapper.hourlyCloudCover(inputs.forecast)!!
            assertEquals(setOf(percent / 100.0), clouds.values.toSet())
            val darkest = darkestOf(NightVisibilityManager().nightsFrom(inputs.moment, 1, mountainTime, edmonton, clouds).single().periods)!!
            text(InlineSubTab.NIGHT_VISIBILITY, inputs)!!.also { fact ->
                assertTrue("$percent %: $fact", fact.endsWith(darkest.getLocalizedCategory(RuntimeEnvironment.getApplication())))
            }
        }
        assertFalse("$facts", facts[0] == facts[1])
    }

    private fun period(category: String, from: Int, to: Int) =
        VisibilityPeriod(Instant.ofEpochSecond(from * 60L), Instant.ofEpochSecond(to * 60L), category, 0.0, 0.0, "", null)

    @Test
    fun theDarkestStretchIsTheLongestOfItsCategory() {
        val periods = listOf(
            period("Bright Night", 0, 100), period("Minimal Light", 100, 110), period("Low Light", 110, 200),
            period("Minimal Light", 200, 230), period("Minimal Light", 230, 240), period("Moderate Light", 240, 500)
        )
        val darkest = darkestOf(periods)!!
        assertEquals("Minimal Light", darkest.category)
        assertEquals(200L * 60 to 240L * 60, darkest.startUtc.epochSecond to darkest.endUtc.epochSecond)
        assertEquals("No Natural Light", darkestOf(periods + period("No Natural Light", 500, 501))!!.category)
        assertNull(darkestOf(emptyList()))
    }

    // The next main phase. Times: U.S. Naval Observatory, golden/usno_moon_phases_2026.json: Full Moon 2026-12-24 01:28 UT,
    // Last Quarter 2026-12-30 18:59 UT, Full Moon 2026-01-03 10:03 UT. [mountainTime] is 7 hours behind, Auckland 13 ahead.

    private fun moon(time: String, place: LocationItem = edmonton, zoneId: ZoneId = mountainTime): String? =
        text(InlineSubTab.LUNAR_CALENDAR, inputs(at(time, zoneId), place, zoneId))

    @Test
    fun aMainPhaseHasItsDateThenItsTimeThenTheNextOneFollows() {
        assertEquals("The day before", "Full Moon • Dec 23", moon("2026-12-22T23:59"))
        assertEquals("Its day", "Full Moon today, 18:28", moon("2026-12-23T00:00"))
        assertEquals("The minute before", "Full Moon today, 18:28", moon("2026-12-23T18:27:59"))
        assertEquals("Its minute", "Last Quarter • Dec 30", moon("2026-12-23T18:28"))
        assertEquals("The day after", "Last Quarter • Dec 30", moon("2026-12-24T09:00"))
        ShadowSettings.set24HourTimeFormat(false)
        assertEquals("Full Moon today, 6:28 PM", moon("2026-12-23T12:00"))
    }

    /** The fact says itself when it is over. */
    @Test
    fun theFactOfAMainPhaseEndsWithIt() {
        for (time in listOf("2026-12-20T12:00", "2026-12-23T12:00")) {
            val fact = fact(InlineSubTab.LUNAR_CALENDAR, inputs(at(time)))!!
            assertTrue(time, fact.changesAt!!.isAfter(inputs(at("2026-12-23T18:27")).moment))
            assertFalse(time, fact.changesAt!!.isAfter(inputs(at("2026-12-23T18:28")).moment))
        }
    }

    @Test
    fun beyondTheDateLineThePhaseIsOnAnotherDate() {
        val auckland = LocationItem(id = 7L, name = "Auckland", country = "New Zealand", latitude = -36.85, longitude = 174.76)
        val zoneId = ZoneId.of("Pacific/Auckland")
        assertEquals("Last Quarter • Dec 30", moon("2026-12-29T12:00"))
        assertEquals("Last Quarter • Dec 31", moon("2026-12-30T12:00", auckland, zoneId))
        // The app's phases are within 60 s of the published ones (MoonPhaseGoldenTest), so their minutes within one
        for ((published, shown) in listOf("11:59" to moon("2026-12-30T08:00"), "07:59" to moon("2026-12-31T01:00", auckland, zoneId))) {
            assertTrue("$shown", shown!!.startsWith("Last Quarter today, "))
            val minutes = Duration.between(LocalTime.parse(published), LocalTime.parse(shown.takeLast(5))).toMinutes()
            assertTrue("$shown, published $published", minutes in -1L..1L)
        }
    }

    @Test
    fun atTheEndOfTheYearThePhaseOfTheNextOneFollows() {
        assertEquals("Full Moon • Jan 3", moon("2025-12-31T23:59"))
        assertEquals("Full Moon • Jan 3", moon("2026-01-01T00:00"))
        assertEquals("Full Moon today, 03:03", moon("2026-01-03T00:00"))
    }

    @Test
    fun theNextPhaseIsHeardAsSuch() {
        assertEquals("next phase: Last Quarter, Dec 30", fact(InlineSubTab.LUNAR_CALENDAR, inputs(at("2026-12-26T12:00")))!!.spoken)
        assertEquals("next phase: Full Moon today at 18:28", fact(InlineSubTab.LUNAR_CALENDAR, inputs(at("2026-12-23T12:00")))!!.spoken)
    }

    @Test
    @Config(qualifiers = "fr")
    fun theNextPhaseInFrench() {
        val (before, onTheDay) = listOf("2026-12-26T12:00", "2026-12-23T12:00").map { fact(InlineSubTab.LUNAR_CALENDAR, inputs(at(it)))!! }
        assertEquals("Dernier quartier • 30 déc.", before.text)
        assertEquals("prochaine phase\u00a0: Dernier quartier, 30 déc.", before.spoken)
        assertEquals("Pleine lune aujourd'hui à 18:28", onTheDay.text)
        assertEquals("prochaine phase\u00a0: Pleine lune aujourd'hui à 18:28", onTheDay.spoken)
    }

    /** The hours come first, so that large letters cut the word and not them. */
    @Test
    fun theDarkestHoursStandBeforeTheirRating() {
        val fact = fact(InlineSubTab.NIGHT_VISIBILITY, inputs(at("2026-12-26T12:00")))!!
        val (from, to, rating) = Regex("""(\d\d:\d\d) – (\d\d:\d\d) • (.+)""").matchEntire(fact.text)!!.destructured
        assertEquals("darkest from $from to $to: $rating", fact.spoken)
    }

    // The forecast

    /** Every hour with this chance of precipitation. */
    private fun chance(percent: Int): (String) -> String =
        { it.replace("\"hourly\":{", "\"hourly\":{\"precipitation_probability\":[${List(192) { percent }.joinToString(",")}],") }

    @Test
    fun theNextHourWithAndWithoutAChanceOfPrecipitation() {
        val now = at("2026-12-26T14:20") // the temperature of an hour is that hour, see forecastJson
        assertEquals("15:00 • 15°C", text(InlineSubTab.HOURLY, inputs(now)))
        assertEquals("15:00 • 15°C", text(InlineSubTab.HOURLY, inputs(now, change = chance(0))))
        val fact = fact(InlineSubTab.HOURLY, inputs(now, change = chance(30)))!!
        assertEquals("15:00 • 15°C • 30% precip.", fact.text)
        assertEquals("at 15:00, 15°C, chance of precipitation 30%", fact.spoken)
        assertEquals("15:00 • 59°F", text(InlineSubTab.HOURLY, inputs(now, unitSystem = UnitSystem.US_CUSTOMARY)))
        assertEquals("After midnight", "00:00 • 0°C", text(InlineSubTab.HOURLY, inputs(at("2026-12-26T23:59"))))
    }

    /** A gap in the forecast: the next hour that has a temperature, until it is there. */
    @Test
    fun anHourWithoutATemperatureIsPassedOver() {
        fun fact(time: String) = fact(InlineSubTab.HOURLY, inputs(at(time), fetched = at("2026-12-26T14:20")) { it.replaceFirst("14.0,15.0,16.0,17.0", "14.0,null,null,17.0") })
        for (time in listOf("2026-12-26T14:20", "2026-12-26T15:30", "2026-12-26T16:59")) {
            assertEquals(time, "17:00 • 17°C" to at("2026-12-26T17:00"), fact(time)?.let { it.text to it.changesAt })
        }
        assertEquals("18:00 • 18°C", fact("2026-12-26T17:00")?.text)
    }

    /** The maximum of day n of a forecast is 20 + n and its minimum n. */
    @Test
    fun tomorrowIsTomorrowAlsoInAnOldForecast() {
        val now = at("2026-12-26T14:20")
        assertEquals("Tomorrow: 21°C / 1°C", text(InlineSubTab.SEVEN_DAY, inputs(now)))
        assertEquals("Tomorrow: 23°C / 3°C", text(InlineSubTab.SEVEN_DAY, inputs(now, fetched = at("2026-12-24T14:20"))))
        assertEquals("15:00 • 15°C", text(InlineSubTab.HOURLY, inputs(now, fetched = at("2026-12-24T14:20"))))
    }

    @Test
    fun aForecastThatDoesNotReachThereGivesNoFactAndNoZero() {
        val now = at("2026-12-26T14:20")
        val old = inputs(now, fetched = at("2026-12-10T14:20"))
        assertNull(text(InlineSubTab.HOURLY, old))
        assertNull(text(InlineSubTab.SEVEN_DAY, old))
        assertNull("Its last day", text(InlineSubTab.SEVEN_DAY, inputs(now, fetched = at("2026-12-19T14:20"))))
        assertNull("No minimum", text(InlineSubTab.SEVEN_DAY, inputs(now) { it.replace("temperature_2m_min", "x") }))
        assertNull("No temperature", text(InlineSubTab.HOURLY, inputs(now) { json -> json.replace(Regex(""""hourly":\{(.*?)"temperature_2m"""", RegexOption.DOT_MATCHES_ALL), "\"hourly\":{$1\"x\"") }))
        assertNotNull("The sky needs no forecast but its zone", text(InlineSubTab.NATURAL_LIGHT, old))
    }

    // What a fact depends on

    @Test
    fun theFactsWithATimeFollowTheClockSetting() {
        val with24 = inputs(at("2026-12-26T14:20"))
        val with12 = FactInputs(with24.place, with24.zoneId, with24.forecast, with24.unitSystem, is24Hour = false, now = with24.moment)
        val changed = InlineSubTab.entries.filter { source().keyOf(it, with24) != source().keyOf(it, with12) }
        assertEquals(
            listOf(InlineSubTab.HOURLY, InlineSubTab.NATURAL_LIGHT, InlineSubTab.DARK_SKY, InlineSubTab.NIGHT_VISIBILITY, InlineSubTab.LUNAR_CALENDAR), changed
        )
    }

    @Test
    fun aNewForecastChangesOnlyTheFactsMadeOfIt() {
        val now = at("2026-12-26T14:20")
        val (before, after) = inputs(now) to inputs(now.plusSeconds(60), change = chance(30))
        val changed = InlineSubTab.entries.filter { source().keyOf(it, before) != source().keyOf(it, after) }
        assertEquals(listOf(InlineSubTab.HOURLY, InlineSubTab.SEVEN_DAY, InlineSubTab.NIGHT_VISIBILITY), changed)
        val nextDay = inputs(now.plusSeconds(86_400))
        assertTrue(InlineSubTab.entries.all { source().keyOf(it, before) != source().keyOf(it, nextDay) })
    }
}
