// Tests the key facts on the rows of the real main page: they are those of the pages, of the place, in the phone's words, heard and seen.
package com.weatherapp.libre

import android.view.View
import android.widget.TextView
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
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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

    private fun checkFactsAreThoseOfThePages(zoneId: ZoneId, until: String, tomorrow: String, precipitation: String, noDarkSky: String, day: String) {
        awaitFacts()
        val facts = facts()

        val nextHour = rows(InlineSubTab.HOURLY, R.id.rvInlineHourly).filter { it.size > 1 }[1]
        val (time, temperature, chance) = facts.getValue(InlineSubTab.HOURLY)!!.split(" • ")
        assertTrue("$nextHour, $time, $temperature", time in nextHour && temperature in nextHour)
        assertEquals(precipitation, chance)
        assertTrue("$nextHour", "30%" in nextHour)

        val nextDay = rows(InlineSubTab.SEVEN_DAY, R.id.rvForecast)[1]
        assertEquals("$tomorrow 21°C / 1°C", facts[InlineSubTab.SEVEN_DAY])
        assertTrue("$nextDay", "21°C" in nextDay && "1°C" in nextDay)

        // The night goes on with the list of the next day
        val light = facts.getValue(InlineSubTab.NATURAL_LIGHT)!!
        val phases = rows(InlineSubTab.NATURAL_LIGHT, R.id.rvInlineSolarPhases).toMutableList()
        screen.main.findViewById<View>(R.id.btnInlineNextDay).performClick()
        phases += screen.rowsOf(R.id.rvInlineSolarPhases)
        val lasting = phases.any { row -> row.any { "– " in it && light == "${row[0]} $until ${it.substringAfter("– ")}" } }
        val isAMoment = phases.any { row -> light.startsWith(row[0]) && light.endsWith(" ${row[1]}") } // sunrise or sunset
        assertTrue("$light in $phases", lasting || isAMoment)

        screen.tap(InlineSubTab.DARK_SKY)
        idleMainLooperUntil { isVisible(R.id.rvDarkSkyWindows) || isVisible(R.id.tvDarkSkyEmptyState) }
        val window = screen.rowsOf(R.id.rvDarkSkyWindows).firstOrNull()
        val dark = facts.getValue(InlineSubTab.DARK_SKY)!!
        assertTrue("$dark in $window", dark == noDarkSky || dark.split(" • ").all { it in window!! })

        val periods = rows(InlineSubTab.NIGHT_VISIBILITY, R.id.rvNightVisPeriods)
        val (category, hours) = facts.getValue(InlineSubTab.NIGHT_VISIBILITY)!!.split(" • ")
        val ofCategory = periods.filter { category in it }.flatten()
        assertTrue("$category $hours in $periods", ofCategory.any { it.startsWith(hours.substringBefore(" –")) } && ofCategory.any { it.endsWith(hours.substringAfter("– ")) })

        assertTrue("${facts[InlineSubTab.SOLUNAR]}", facts[InlineSubTab.SOLUNAR]!! in rows(InlineSubTab.SOLUNAR, R.id.rvSolunarDays)[0])

        val date = Instant.now().atZone(zoneId).format(DateTimeFormatter.ofPattern(day, Locale.getDefault()))
        val moon = rows(InlineSubTab.LUNAR_CALENDAR, R.id.rvInlineLunarWeek).single { date in it }
        val (phase, percent) = facts.getValue(InlineSubTab.LUNAR_CALENDAR)!!.split(" • ")
        assertTrue("$phase $percent in $moon", moon.any { it.startsWith("$phase ") } && moon.any { percent in it })
    }

    @Test
    fun theFactsAreThoseOfThePagesAtTwoPlaces() {
        store(sydney, sydneyZone, minutesAgo(0))
        screen.open()
        fun check(zoneId: ZoneId) =
            checkFactsAreThoseOfThePages(zoneId, "until", "Tomorrow:", "30% precip.", "No True Dark Sky tonight", screen.main.getString(R.string.date_pattern_day))
        check(edmontonZone)
        val ofEdmonton = facts()
        screen.selectTab(2)
        check(sydneyZone)
        assertFalse("Another place, another sky", ofEdmonton[InlineSubTab.NATURAL_LIGHT] == fact(InlineSubTab.NATURAL_LIGHT))
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi")
    fun theFactsAreThoseOfThePagesInFrench() {
        screen.open()
        checkFactsAreThoseOfThePages(
            edmontonZone, "jusqu'à", "Demain :", "précip. 30 %", "Aucun ciel vraiment noir ce soir", screen.main.getString(R.string.date_pattern_day)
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
        val before = fact(InlineSubTab.HOURLY)
        val weather = screen.main.weatherDisplayManager
        val inAnHour = Instant.now().plus(Duration.ofHours(1))
        weather.followTheClock(inAnHour)
        idleMainLooperUntil { fact(InlineSubTab.HOURLY) != before }
        awaitFacts()

        // No phase of Edmonton that lasts so long has the same end sixteen hours later
        val light = fact(InlineSubTab.NATURAL_LIGHT)
        weather.followTheClock(inAnHour.plus(Duration.ofHours(16)))
        idleMainLooperUntil { fact(InlineSubTab.NATURAL_LIGHT).let { it != null && it != light } }
    }

    @Test
    fun theFactsFollowTheClockSettingOfThePhoneOnReturn() {
        screen.open()
        awaitFacts()
        assertTrue("${facts()}", Regex("""\d\d:\d\d • .*""").matches(fact(InlineSubTab.HOURLY)!!))
        ShadowSettings.set24HourTimeFormat(false)
        screen.toTheBackAndToTheFront()
        idleMainLooperUntil { Regex("""\d{1,2}:\d\d [AP]M • .*""").matches(fact(InlineSubTab.HOURLY)!!) }
    }

    @Test
    fun theFactsFollowTheUnits() {
        screen.open()
        awaitFacts()
        screen.preferences.saveUnitSystem(UnitSystem.US_CUSTOMARY)
        screen.main.weatherDisplayManager.showInCurrentUnits()
        idleMainLooperUntil { fact(InlineSubTab.SEVEN_DAY) == "Tomorrow: 70°F / 34°F" && "°F" in fact(InlineSubTab.HOURLY)!! }
    }

    /** The second day of yesterday's forecast is today, so tomorrow is its third. */
    @Test
    fun anOldForecastHasTheFactsOfToday() {
        store(edmonton, edmontonZone, minutesAgo(24 * 60))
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
        assertTrue("$moon", Regex("""Lunar Calendar, [\w ]+, \d+% illuminated, collapsed""").matches(moon))
        val solunar = screen.button(InlineSubTab.SOLUNAR).contentDescription
        assertTrue("$solunar", Regex("""Solunar Activity, rating \d+ out of 100, \w+, collapsed""").matches(solunar))
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi")
    fun aScreenReaderSaysTheFactsInFrench() {
        screen.open()
        awaitFacts()
        assertEquals("Prévisions sur 7 jours, demain, maximum 21°C, minimum 1°C, réduit", screen.button(InlineSubTab.SEVEN_DAY).contentDescription)
        val hourly = screen.button(InlineSubTab.HOURLY).contentDescription
        assertTrue("$hourly", Regex("""Prévisions horaires, à \d\d:\d\d, \d+°C, probabilité de précipitations 30 %, réduit""").matches(hourly))
    }

    // Seen

    /** One line that is not cut, under a whole name; [isWhole]: nothing is left out of it. */
    private fun checkLines(isWhole: Boolean) {
        screen.open()
        awaitFacts()
        screen.idle()
        for (section in sections) {
            val line = line(section)
            val name = screen.row(section).findViewById<TextView>(R.id.tvSectionName)
            assertEquals("$section", 1, line.layout.lineCount)
            assertTrue("$section is cut: ${line.layout.height} in ${line.height}", line.layout.height <= line.height)
            assertTrue("$section is under the name", line.top >= name.bottom && name.height >= name.layout.height)
            assertTrue("$section names nothing", (0 until name.layout.lineCount).all { name.layout.getEllipsisCount(it) == 0 })
            if (isWhole) assertEquals("$section: ${line.text}", 0, line.layout.getEllipsisCount(0))
        }
    }

    @Test
    fun theFactsAreWhole() = checkLines(isWhole = true)

    @Test
    @Config(fontScale = 1.3f)
    fun theFactsAreWholeWithLargeLetters() = checkLines(isWhole = true)

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi", fontScale = 1.3f)
    fun theFrenchFactsAreWholeWithLargeLetters() = checkLines(isWhole = true)

    @Test
    @Config(fontScale = 2f)
    fun theFactsFitWithTheLargestLetters() = checkLines(isWhole = false)

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi", fontScale = 2f)
    fun theFrenchFactsFitWithTheLargestLetters() = checkLines(isWhole = false)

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
