// Tests the key facts on the rows of the real main page: they are those of the pages, of the place, in the phone's words, heard and seen.
package com.weatherapp.libre

import android.view.View
import android.widget.TextView
import com.weatherapp.libre.almanac.LunarCalendarManager
import com.weatherapp.libre.almanac.nextPhaseNameRes
import com.weatherapp.libre.lunar.MoonPhaseName
import com.weatherapp.libre.lunar.getNameRes
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KeyFactsOnScreenTest {

    private lateinit var screen: MainScreenHarness

    private val sections = InlineSubTab.entries - InlineSubTab.CURRENT

    @Before
    fun setUp() {
        ShadowSettings.set24HourTimeFormat(true)
        screen = MainScreenHarness()
        screen.setAnimations(false)
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
        store(edmonton, edmontonZone, minutesAgo(0))
        store(montreal, montrealZone, minutesAgo(0))
    }

    @After
    fun tearDown() = screen.close()

    /** With a chance of precipitation of 30 % in every hour. */
    private fun store(place: LocationItem, zoneId: ZoneId, fetched: Instant) {
        val json = forecastJson(zoneId, fetched, 5.5)
            .replace("\"hourly\":{", "\"hourly\":{\"precipitation_probability\":[${List(192) { 30 }.joinToString(",")}],")
        screen.preferences.storeForecastFile(place, json, fetched.toEpochMilli())
    }

    private fun line(section: InlineSubTab): TextView = screen.row(section).findViewById(R.id.tvSectionFact)

    /** Null when the row shows none. */
    private fun fact(section: InlineSubTab): String? = line(section).takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    private fun facts(): Map<InlineSubTab, String?> = sections.associateWith(::fact)

    private fun awaitFacts() = idleMainLooperUntil { sections.all { fact(it) != null } }

    /** After a change of place a list is hidden until it has the rows of the new one. */
    private fun isVisible(id: Int): Boolean = screen.main.findViewById<View>(id).visibility == View.VISIBLE

    /** The rows of the page of [section], opened for this. */
    private fun rows(section: InlineSubTab, list: Int): List<List<String>> {
        if (section !in screen.openPages()) screen.tap(section)
        idleMainLooperUntil { isVisible(list) && screen.rowsOf(list).isNotEmpty() }
        return screen.rowsOf(list)
    }

    private fun checkFactsAreThoseOfThePages(place: LocationItem, zoneId: ZoneId, until: String, tomorrow: String, precipitation: String, noDarkSky: String, day: String, beforeDegrees: String = "", beforePercent: String = "") {
        awaitFacts()
        keepClearOfTheEndOf(ChronoUnit.MINUTES, seconds = 20) // the facts and the pages are to be of one minute
        screen.main.weatherDisplayManager.followTheClock(Instant.now())
        awaitFacts()
        val facts = facts()

        val nextHour = rows(InlineSubTab.HOURLY, R.id.rvInlineHourly).filter { it.size > 1 }[1]
        val (time, temperature, chance) = facts.getValue(InlineSubTab.HOURLY)!!.split(" • ")
        assertTrue("$nextHour, $time, $temperature", time in nextHour && temperature in nextHour)
        assertEquals(precipitation, chance)
        assertTrue("$nextHour", "30$beforePercent%" in nextHour)

        val nextDay = rows(InlineSubTab.SEVEN_DAY, R.id.rvForecast)[1]
        assertEquals("$tomorrow 21$beforeDegrees°C / 1$beforeDegrees°C", facts[InlineSubTab.SEVEN_DAY])
        assertTrue("$nextDay", "21$beforeDegrees°C" in nextDay && "1$beforeDegrees°C" in nextDay)

        // The night goes on with the list of the next day
        val light = facts.getValue(InlineSubTab.NATURAL_LIGHT)!!
        val phases = rows(InlineSubTab.NATURAL_LIGHT, R.id.rvInlineSolarPhases).toMutableList()
        screen.main.findViewById<View>(R.id.btnInlineNextDay).performClick()
        phases += screen.rowsOf(R.id.rvInlineSolarPhases)
        screen.main.findViewById<View>(R.id.btnInlinePrevDay).performClick()
        val lasting = phases.any { row -> row.any { "– " in it && light == "${row[0]} $until ${it.substringAfter("– ")}" } }
        val isAMoment = phases.any { row -> light.startsWith(row[0]) && light.endsWith(" ${row[1]}") } // sunrise or sunset
        assertTrue("$light in $phases", lasting || isAMoment)

        screen.tap(InlineSubTab.DARK_SKY)
        idleMainLooperUntil { isVisible(R.id.rvDarkSkyWindows) || isVisible(R.id.tvDarkSkyEmptyState) }
        // The page begins with the windows of tonight, also those that are over
        val now = AstroDisplayTime.momentOfTheMinute(Instant.now())
        val tonight = runBlocking { DarkSkyManager().nightsFrom(now, 1, zoneId, place) }.first().windows
        val window = screen.rowsOf(R.id.rvDarkSkyWindows).getOrNull(tonight.indexOfFirst { it.endUtc.isAfter(now) })
        val dark = facts.getValue(InlineSubTab.DARK_SKY)!!
        assertTrue("$dark in $window", if (window == null) dark == noDarkSky else dark.split(" • ").all { it in window })

        val periods = rows(InlineSubTab.NIGHT_VISIBILITY, R.id.rvNightVisPeriods)
        val (hours, category) = facts.getValue(InlineSubTab.NIGHT_VISIBILITY)!!.split(" • ")
        val ofCategory = periods.filter { category in it }.flatten()
        assertTrue("$category $hours in $periods", ofCategory.any { it.startsWith(hours.substringBefore(" –")) } && ofCategory.any { it.endsWith(hours.substringAfter("– ")) })

        assertTrue("${facts[InlineSubTab.SOLUNAR]}", facts[InlineSubTab.SOLUNAR]!! in rows(InlineSubTab.SOLUNAR, R.id.rvSolunarDays)[0])

        // What the rows of the calendar say of the next phase, counted from their day: today, or tomorrow when today's has passed
        rows(InlineSubTab.LUNAR_CALENDAR, R.id.rvInlineLunarWeek)
        val today = Instant.now().atZone(zoneId).toLocalDate()
        val ofTheCalendar = LunarCalendarManager.getWeeklyForecast(today, place, null, zoneId).take(2).map {
            screen.main.getString(it.nextPhaseNameRes()) to it.date.plusDays(it.daysUntilNextPhase.toLong())
        }
        val moon = facts.getValue(InlineSubTab.LUNAR_CALENDAR)!!
        val format = DateTimeFormatter.ofPattern(day, Locale.getDefault())
        assertTrue("$moon in $ofTheCalendar", ofTheCalendar.any { (phase, date) -> if (date == today) moon.startsWith("$phase ") else moon == "$phase • ${date.format(format)}" })
    }

    @Test
    fun theFactsAreThoseOfThePagesAtTwoPlaces() {
        store(sydney, sydneyZone, minutesAgo(0))
        screen.open()
        fun check(place: LocationItem, zoneId: ZoneId) =
            checkFactsAreThoseOfThePages(place, zoneId, "until", "Tomorrow:", "30% precip.", "No True Dark Sky tonight", screen.main.getString(R.string.date_pattern_day))
        check(edmonton, edmontonZone)
        val ofEdmonton = facts()
        screen.selectTab(2)
        check(sydney, sydneyZone)
        assertFalse("Another place, another sky", ofEdmonton[InlineSubTab.HOURLY] == fact(InlineSubTab.HOURLY))
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi")
    fun theFactsAreThoseOfThePagesInFrench() {
        screen.open()
        checkFactsAreThoseOfThePages(
            edmonton, edmontonZone, "jusqu'à", "Demain\u00a0:", "précip. 30\u00a0%", "Aucun ciel vraiment noir ce soir", screen.main.getString(R.string.date_pattern_day),
            beforeDegrees = "\u202f", beforePercent = "\u00a0"
        )
    }

    // The place

    @Test
    fun aChangeOfPlaceLeavesNoFactOfTheOldOneNotEvenForAFrame() {
        screen.open()
        awaitFacts()
        screen.network.gate = CountDownLatch(1)
        screen.main.binding.tabLayoutLocations.getTabAt(2)!!.select() // Sydney has no forecast
        assertEquals("Before anything else runs", emptySet<String>(), facts().values.filterNotNull().toSet())
        repeat(20) { idleMainLooperUntil { true } }
        assertEquals("And none comes", emptySet<String>(), facts().values.filterNotNull().toSet())

        screen.selectTab(1)
        awaitFacts()
    }

    /** No fact, no zero, and nothing moves when one comes. */
    @Test
    fun withoutAForecastTheRowsAreAsHighAndSayNothing() {
        screen.open()
        awaitFacts()
        val heights = sections.map { screen.row(it).height }
        assertTrue("$heights", heights.all { it > 0 })
        screen.selectTab(2)
        screen.awaitFailedLoad()
        assertEquals(heights, sections.map { screen.row(it).height })
        for (section in sections) {
            assertEquals("${screen.main.getString(section.nameRes())}, collapsed", screen.button(section).contentDescription)
        }
    }

    // The clock

    /** The facts follow the clock of the header; the open page is drawn again with its fact. */
    @Test
    fun theFactOfNowChangesWhenItsTimeComes() {
        store(edmonton, edmontonZone, minutesAgo(3 * 60)) // an old one is not loaded again when the clock moves
        screen.open()
        screen.awaitFailedLoad()
        awaitFacts()
        screen.holdTheClock()
        // Tomorrow: always later than the moment of the test
        val tomorrow = LocalDate.now(edmontonZone).plusDays(1)
        fun tickAt(hour: Int) = screen.main.weatherDisplayManager.followTheClock(tomorrow.atTime(hour, 0).atZone(edmontonZone).toInstant())

        tickAt(hour = 12)
        idleMainLooperUntil { fact(InlineSubTab.HOURLY).orEmpty().startsWith("13:00 • ") }
        awaitFacts()
        val atNoon = fact(InlineSubTab.NATURAL_LIGHT)
        tickAt(hour = 23)
        idleMainLooperUntil { fact(InlineSubTab.HOURLY).orEmpty().startsWith("00:00 • ") }
        idleMainLooperUntil { fact(InlineSubTab.NATURAL_LIGHT).let { it != null && it != atNoon } }
    }

    @Test
    fun theFactsFollowTheClockSettingOfThePhoneOnReturn() {
        screen.open()
        awaitFacts()
        assertTrue("${facts()}", Regex("""\d\d:\d\d • .*""").matches(fact(InlineSubTab.HOURLY)!!))
        ShadowSettings.set24HourTimeFormat(false)
        screen.toTheBackAndToTheFront()
        idleMainLooperUntil { Regex("""\d{1,2}:\d\d [AP]M • .*""").matches(fact(InlineSubTab.HOURLY).orEmpty()) }
    }

    @Test
    fun theFactsFollowTheUnits() {
        screen.open()
        awaitFacts()
        screen.preferences.saveUnitSystem(UnitSystem.US_CUSTOMARY)
        screen.main.weatherDisplayManager.showInCurrentUnits()
        idleMainLooperUntil { fact(InlineSubTab.SEVEN_DAY) == "Tomorrow: 70°F / 34°F" && "°F" in fact(InlineSubTab.HOURLY).orEmpty() }
    }

    /** The second day of yesterday's forecast is today, so tomorrow is its third. */
    @Test
    fun anOldForecastHasTheFactsOfToday() {
        store(edmonton, edmontonZone, LocalDate.now(edmontonZone).minusDays(1).atTime(12, 0).atZone(edmontonZone).toInstant())
        screen.open()
        screen.awaitFailedLoad()
        awaitFacts()
        assertEquals("Tomorrow: 22°C / 2°C", fact(InlineSubTab.SEVEN_DAY))
    }

    // Heard

    @Test
    fun aScreenReaderSaysNameFactAndState() {
        screen.open()
        awaitFacts()
        screen.tap(InlineSubTab.SEVEN_DAY)
        assertEquals("7-Day Forecast, tomorrow, high 21°C, low 1°C, expanded", screen.button(InlineSubTab.SEVEN_DAY).contentDescription)
        val hourly = screen.button(InlineSubTab.HOURLY).contentDescription
        assertTrue("$hourly", Regex("""Hourly Forecast, at \d\d:\d\d, \d+°C, chance of precipitation 30%, collapsed""").matches(hourly))
        val moon = screen.button(InlineSubTab.LUNAR_CALENDAR).contentDescription
        assertTrue("$moon", Regex("""Lunar Calendar, next phase: [\w ]+(, [A-Z][a-z]{2} \d+| today at \d\d:\d\d), collapsed""").matches(moon))
        val solunar = screen.button(InlineSubTab.SOLUNAR).contentDescription
        assertTrue("$solunar", Regex("""Solunar Activity, rating \d+ out of 100, \w+, collapsed""").matches(solunar))
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi")
    fun aScreenReaderSaysTheFactsInFrench() {
        screen.open()
        awaitFacts()
        assertEquals("Prévisions sur 7 jours, demain, maximum 21\u202f°C, minimum 1\u202f°C, réduit", screen.button(InlineSubTab.SEVEN_DAY).contentDescription)
        val hourly = screen.button(InlineSubTab.HOURLY).contentDescription
        assertTrue("$hourly", Regex("""Prévisions horaires, à \d\d:\d\d, \d+\u202f°C, probabilité de précipitations 30\u00a0%, réduit""").matches(hourly))
    }

    // Seen

    /** The longest facts that a section can have: not only those of the day on which the test runs. */
    private fun longestFacts(): Map<InlineSubTab, List<String>> {
        fun text(id: Int, vararg values: Any): String = screen.main.getString(id, *values)
        fun texts(vararg ids: Int): List<String> = ids.map { text(it) }
        val (time, date) = "20:00" to LocalDate.of(2026, 9, 30).format(DateTimeFormatter.ofPattern(text(R.string.date_pattern_day), Locale.getDefault()))
        val phases = texts(
            R.string.phase_night, R.string.phase_astronomical_twilight, R.string.phase_nautical_twilight, R.string.phase_blue_hour,
            R.string.phase_civil_twilight, R.string.phase_golden_hour, R.string.phase_daytime
        )
        val events = texts(R.string.phase_sunrise, R.string.phase_sunset)
        val qualities = texts(R.string.rating_excellent, R.string.rating_good, R.string.rating_moderate, R.string.rating_poor)
        val categories = texts(
            R.string.vis_no_natural_light, R.string.vis_minimal_light, R.string.vis_low_light, R.string.vis_moderate_light, R.string.vis_bright_night
        )
        return mapOf(
            InlineSubTab.HOURLY to listOf(text(R.string.fact_next_hour_precipitation, time, "-40°C", 100)),
            InlineSubTab.SEVEN_DAY to listOf(text(R.string.fact_tomorrow, "-30°C", "-40°C")),
            InlineSubTab.NATURAL_LIGHT to phases.map { text(R.string.fact_light_until, it, time) } + events.map { text(R.string.fact_light_event, it, time) },
            InlineSubTab.DARK_SKY to qualities.map { text(R.string.fact_hours, time, time, it) } + text(R.string.widget_no_dark_sky),
            InlineSubTab.NIGHT_VISIBILITY to categories.map { text(R.string.fact_hours, time, time, it) },
            InlineSubTab.SOLUNAR to (qualities + text(R.string.rating_fair)).map { text(R.string.fact_solunar, 100, it) },
            InlineSubTab.LUNAR_CALENDAR to MoonPhaseName.entries.map { text(it.getNameRes()) }
                .flatMap { listOf(text(R.string.fact_moon, it, date), text(R.string.fact_moon_today, it, time)) }
        )
    }

    /** One line that is not cut, under a whole name; [isWhole]: nothing is left out of it. */
    private fun checkLines(isOnOneLine: Boolean) {
        screen.open()
        awaitFacts()
        screen.holdTheClock()
        val longest = longestFacts()
        assertEquals(sections.toSet(), longest.keys)
        for ((section, text) in longest.flatMap { (section, texts) -> texts.map { section to it } }) {
            screen.main.mainSections.setFact(section, SectionFact(text, text))
            screen.idle()
            val line = line(section)
            val name = screen.row(section).findViewById<TextView>(R.id.tvSectionName)
            if (isOnOneLine) assertEquals(text, 1, line.layout.lineCount)
            assertTrue("$text is cut: ${line.layout.height} in ${line.height}", line.layout.height <= line.height)
            assertTrue("$section is under the name", line.top >= name.bottom && name.height >= name.layout.height)
            assertTrue("$section names nothing", (0 until name.layout.lineCount).all { name.layout.getEllipsisCount(it) == 0 })
            assertTrue(text, (0 until line.layout.lineCount).all { line.layout.getEllipsisCount(it) == 0 })
        }
    }

    @Test
    fun theFactsAreWhole() = checkLines(isOnOneLine = true)

    @Test
    @Config(fontScale = 1.3f)
    fun theFactsAreWholeWithLargeLetters() = checkLines(isOnOneLine = false)

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi", fontScale = 1.3f)
    fun theFrenchFactsAreWholeWithLargeLetters() = checkLines(isOnOneLine = false)

    @Test
    @Config(fontScale = 2f)
    fun theFactsAreWholeWithTheLargestLetters() = checkLines(isOnOneLine = false)

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi", fontScale = 2f)
    fun theFrenchFactsAreWholeWithTheLargestLetters() = checkLines(isOnOneLine = false)

    // The 7-day list

    @Test
    fun aClosedSevenDaySectionHasNoList() {
        screen.open()
        awaitFacts()
        assertEquals(0, screen.rowsOf(R.id.rvForecast).size)
        screen.tap(InlineSubTab.SEVEN_DAY)
        assertEquals(8, screen.rowsOf(R.id.rvForecast).size)
        screen.selectTab(1)
        assertEquals("Open at another place", 8, screen.rowsOf(R.id.rvForecast).size)
        screen.tap(InlineSubTab.SEVEN_DAY)
        screen.selectTab(0)
        assertEquals(0, screen.rowsOf(R.id.rvForecast).size)
        shadowOf(screen.app.mainLooper).idle()
    }
}
