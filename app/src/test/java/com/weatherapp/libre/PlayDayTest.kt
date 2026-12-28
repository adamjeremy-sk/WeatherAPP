// Tests "Play the day" on the real main page: the day passes in 20 seconds, clock, globe and weather go together, all say that it is the forecast, and everything leads back to now.
package com.weatherapp.libre

import android.os.Looper
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.TextView
import androidx.core.os.bundleOf
import com.google.android.material.button.MaterialButton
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
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowSettings
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayDayTest {

    private lateinit var screen: MainScreenHarness

    /** All places here have the time of Regina, whose clocks never change: an hour of the forecast is that hour on the clock on every date. */
    private val inRegina = ZoneId.of("America/Regina")

    private val controls get() = screen.main.binding.sectionPlayDay
    private val globe get() = screen.main.binding.globe

    @Before
    fun setUp() {
        ShadowSettings.set24HourTimeFormat(true)
        // Frames come with the time that a test lets pass, not all at once.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        screen = MainScreenHarness()
        screen.setAnimations(true)
        screen.phoneIn("America/Regina")
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
        store(edmonton, 5.5)
    }

    @After
    fun tearDown() {
        screen.setAnimations(true)
        screen.close()
    }

    /** The temperature of each hour is that hour of the day; measured now: [temperature], and an air quality. */
    private fun store(place: LocationItem, temperature: Double, change: (String) -> String = { it }) {
        val now = minutesAgo(0)
        val json = forecastJson(inRegina, now, temperature)
            .replace(""""weather_code":3,""", """"weather_code":61,"airQualityIndex":23,""")
            .replace("\"hourly\":{", "\"hourly\":{\"weather_code\":[${List(192) { 0 }.joinToString(",")}],\"relative_humidity_2m\":[${List(192) { 30 + it % 24 }.joinToString(",")}],")
        screen.preferences.storeForecastFile(place, change(json), now.toEpochMilli())
    }

    private fun pass(millis: Long) {
        for (step in 0 until millis step 100) shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(minOf(100, millis - step)))
    }

    private fun shows(id: Int): Boolean = screen.main.findViewById<View>(id).visibility == View.VISIBLE

    /** As a finger or a screen reader does it. */
    private fun moveTheBarTo(minutes: Int) {
        val action = AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id
        assertTrue(controls.barDay.performAccessibilityAction(action, bundleOf(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE to minutes.toFloat())))
        screen.idle()
    }

    /** The time and date on the page, as a moment of today or tomorrow. */
    private fun clock(): ZonedDateTime {
        val (hour, minute) = screen.text(R.id.tvPlaceTime).split(":").map(String::toInt)
        val shown = Instant.ofEpochMilli(globe.epochMillis).atZone(inRegina)
        assertEquals("The clock and the globe", listOf(shown.hour, shown.minute / 5), listOf(hour, minute / 5))
        return shown
    }

    private fun assertForecastFor(moment: ZonedDateTime) {
        assertEquals("${moment.hour}.0°C", screen.text(R.id.tvCurrentTemp))
        assertEquals("Clear Sky", screen.text(R.id.tvMainCondition))
        assertEquals("Humidity: ${30 + moment.hour}%", screen.text(R.id.tvHumidity))
        assertTrue(screen.text(R.id.tvPlaceDate), screen.text(R.id.tvPlaceDate).startsWith("Forecast for "))
        assertEquals("It says so once, under the clock", null, screen.age())
        assertEquals("What the forecast does not have", "——", screen.text(R.id.tvAqi))
        assertTrue(screen.main.findViewById<View>(R.id.tvAqi).alpha < 1f)
        assertEquals(1f, screen.main.findViewById<View>(R.id.tvHumidity).alpha, 0f)
    }

    private fun assertNow(what: String, temperature: String = "5.5°C") {
        assertEquals(what, temperature, screen.text(R.id.tvCurrentTemp))
        assertEquals(what, null, screen.age())
        assertFalse(what, "Forecast" in screen.text(R.id.tvPlaceDate))
        assertEquals(what, 0, controls.barDay.progress)
        assertFalse(what, shows(R.id.btnDayNow))
        assertEquals(what, "Play the day", controls.btnPlayDay.text.toString())
        assertEquals(what, 1f, screen.main.findViewById<View>(R.id.tvAqi).alpha, 0f)
        assertTrue(what, System.currentTimeMillis() - globe.epochMillis in 0..60_000)
    }

    private fun play() {
        controls.btnPlayDay.performClick()
        screen.idle()
    }

    @Test
    fun aDayPassesInTwentySeconds() {
        screen.open()
        assertNow("At the start")
        assertEquals("23 • Good", screen.text(R.id.tvAqi))
        val start = globe.epochMillis
        play()
        assertEquals("Pause", controls.btnPlayDay.text.toString())
        assertTrue(shows(R.id.btnDayNow))
        for (seconds in 1..19) {
            pass(1000)
            val hours = (globe.epochMillis - start) / 3_600_000.0
            assertEquals("After $seconds s", seconds * 1.2, hours, 0.06)
            assertForecastFor(clock())
            assertEquals(hours * 60, controls.barDay.progress.toDouble(), 2.0)
        }
        pass(1100)
        assertNow("At the end")
        assertEquals("23 • Good", screen.text(R.id.tvAqi))
        pass(3000)
        assertNow("And it stays there")
    }

    /** Tomorrow's high and low are 21 and 1 in the test forecast, and its Sun is worked out for its date. */
    @Test
    fun afterMidnightTheDayIsTheNextOne() {
        screen.open()
        assertEquals(listOf("20°C", "0°C"), listOf(R.id.tvDailyHigh, R.id.tvDailyLow).map(screen::text))
        val now = Instant.now().atZone(inRegina)
        val untilTomorrow = ChronoUnit.MINUTES.between(now, now.toLocalDate().plusDays(1).atStartOfDay(inRegina)).toInt()
        moveTheBarTo(minOf(untilTomorrow + 10, 1440))
        assertForecastFor(clock())
        assertEquals(listOf("21°C", "1°C"), listOf(R.id.tvDailyHigh, R.id.tvDailyLow).map(screen::text))
        val tomorrow = screen.main.repository.calculateSolarSummary(edmonton.latitude, edmonton.longitude, 0.0, now.toLocalDate().plusDays(1), inRegina.id)
        assertEquals(timeOfDay(screen.main, tomorrow.sunset!!, inRegina), screen.text(R.id.tvSunset))
        controls.btnDayNow.performClick()
        assertEquals(listOf("20°C", "0°C"), listOf(R.id.tvDailyHigh, R.id.tvDailyLow).map(screen::text))
    }

    /** The Sun or the Moon in the picture of the weather, as the light on the globe has it. */
    @Test
    fun theIconIsThatOfTheMoment() {
        screen.open()
        for (minutes in 60..1440 step 180) {
            moveTheBarTo(minutes)
            val icon = shadowOf(screen.main.findViewById<ImageView>(R.id.ivMainConditionIcon).drawable).createdFromResId
            val isNight = isNightAt(edmonton, clock().toInstant())
            assertEquals("$minutes", if (isNight) R.drawable.ic_condition_clear_night else R.drawable.ic_condition_clear_sky, icon)
        }
    }

    @Test
    fun itPausesAndGoesOnFromThere() {
        screen.open()
        play()
        pass(5000)
        play()
        assertEquals("Play the day", controls.btnPlayDay.text.toString())
        val stood = globe.epochMillis
        assertEquals("The globe has the moment that the clock says", 0, stood % 300_000)
        pass(3000)
        assertEquals("It stands still", stood, globe.epochMillis)
        assertForecastFor(clock())
        play()
        pass(1000)
        assertEquals(1.2, (globe.epochMillis - stood) / 3_600_000.0, 0.06)
        controls.btnDayNow.performClick()
        assertNow("A tap on Now")
        pass(1000)
        assertNow("It does not go on by itself")
    }

    @Test
    fun theBarChoosesAMoment() {
        screen.open()
        val now = Instant.now()
        moveTheBarTo(600)
        assertEquals("Play the day", controls.btnPlayDay.text.toString())
        assertEquals(600.0, Duration.between(now, clock().toInstant()).toMinutes().toDouble(), 6.0)
        assertForecastFor(clock())
        moveTheBarTo(1440)
        assertForecastFor(clock())
        play()
        pass(500)
        assertTrue("From its end it begins again", controls.barDay.progress in 1..60)
        moveTheBarTo(300)
        pass(2000)
        assertEquals("A bar that is moved stops the play", 300, controls.barDay.progress, 5)
        moveTheBarTo(0)
        assertNow("At its beginning")
    }

    private fun assertEquals(what: String, expected: Int, actual: Int, within: Int) = assertTrue("$what: $actual", actual in expected - within..expected + within)

    @Test
    fun theMinuteThatPassesLeavesItAlone() {
        screen.open()
        moveTheBarTo(400)
        val stood = globe.epochMillis
        val temperature = screen.text(R.id.tvCurrentTemp)
        screen.main.weatherDisplayManager.followTheClock(Instant.now().plusSeconds(60))
        assertEquals(stood, globe.epochMillis)
        assertEquals(temperature, screen.text(R.id.tvCurrentTemp))
        assertForecastFor(clock())
    }

    @Test
    fun allElseLeadsBackToNow() {
        store(montreal, -7.5)
        screen.open()
        play()
        pass(3000)
        screen.selectTab(1)
        assertNow("Another place", "-7.5°C")
        pass(2000)
        assertNow("Another place, later", "-7.5°C")

        play()
        pass(3000)
        store(montreal, -8.5)
        screen.main.weatherDisplayManager.loadWeather()
        assertNow("A new forecast", "-8.5°C")

        play()
        pass(3000)
        screen.controller.pause()
        screen.idle()
        assertNow("The app in the back", "-8.5°C")
        screen.controller.resume()
        pass(2000)
        assertNow("In front again", "-8.5°C")

        moveTheBarTo(500)
        screen.turnThePhone()
        assertNow("Turned", "-8.5°C")
    }

    /** Only the light plays. */
    @Test
    fun withoutAForecastNothingIsMadeUp() {
        screen.open()
        screen.selectTab(2)
        screen.awaitFailedLoad()
        val start = globe.epochMillis
        play()
        pass(5000)
        assertEquals(6.0, (globe.epochMillis - start) / 3_600_000.0, 0.1)
        for (id in listOf(R.id.tvPlaceTime, R.id.tvCurrentTemp, R.id.tvMainCondition, R.id.tvWindSpeed)) assertEquals("——", screen.text(id))
        assertEquals(null, screen.age())
        assertFalse("Forecast" in screen.text(R.id.tvPlaceDate))
        controls.btnDayNow.performClick()
        assertEquals("——", screen.text(R.id.tvCurrentTemp))
        assertFalse(shows(R.id.btnDayNow))
    }

    /** A model whose hours end early: from there on dashes, not the values of now, and no word of a forecast. */
    @Test
    fun whereTheHoursEndThereAreDashes() {
        store(edmonton, 5.5) { json ->
            Regex("\"time\":\\[(\"[^\"]*T[^]]*)]").replace(json) { "\"time\":[${it.groupValues[1].split(",").take(1).joinToString(",")}]" }
        }
        screen.open()
        moveTheBarTo(700)
        for (id in listOf(R.id.tvCurrentTemp, R.id.tvMainCondition, R.id.tvWindSpeed, R.id.tvHumidity, R.id.tvUvIndex, R.id.tvVisibility)) assertEquals("——", screen.text(id))
        assertEquals(null, screen.age())
        assertFalse("Forecast" in screen.text(R.id.tvPlaceDate))
        controls.btnDayNow.performClick()
        assertNow("Back")
    }

    @Test
    fun withReducedMotionItGoesHourByHour() {
        screen.setAnimations(false)
        screen.open()
        val start = globe.epochMillis
        play()
        pass(20) // so that each look falls between two steps
        for (hour in 1..24) {
            assertEquals("Second $hour", hour * 3_600_000L, globe.epochMillis - start, 60_000)
            assertForecastFor(clock())
            val stands = globe.epochMillis
            pass(900)
            assertEquals("Nothing glides", stands, globe.epochMillis)
            pass(100)
        }
        assertNow("At the end")
    }

    private fun assertEquals(what: String, expected: Long, actual: Long, within: Long) = assertTrue("$what: $actual", actual in expected - within..expected + within)

    /** Its line above the temperature goes while the day plays and comes back after it, and what is under it stays where it is. */
    @Test
    fun overAnOldForecastNothingMoves() {
        val fetched = minutesAgo(180)
        screen.preferences.storeForecast(edmonton, inRegina, fetched, 5.5)
        screen.open()
        screen.awaitFailedLoad()
        pass(100)
        fun place() = screen.main.findViewById<View>(R.id.tvCurrentTemp).run { top to bottom }
        val (age, before) = screen.age() to place()
        assertTrue("$age", age!!.startsWith("Forecast from ") && before.second > 0)
        play()
        pass(1000)
        assertEquals(null, screen.age())
        assertEquals(before, place())
        controls.btnDayNow.performClick()
        pass(100)
        assertEquals(age, screen.age())
        assertEquals(before, place())
    }

    /** The button does not move under the finger, and nothing above the weather changes its place. */
    @Test
    fun theControlsStayWhereTheyAre() {
        screen.open()
        fun places() = listOf<View>(globe, controls.barDay, controls.root).map { it.top to it.bottom } + (controls.btnPlayDay.let { it.left + it.width / 2 } to controls.btnPlayDay.top)
        pass(100)
        val before = places()
        assertTrue("Sanity: laid out", globe.height > 0 && controls.barDay.height > 0)
        fun temperature() = screen.main.findViewById<View>(R.id.tvCurrentTemp).top
        val temperatureBefore = temperature()
        play()
        pass(2000)
        assertEquals(before, places())
        assertEquals("The temperature too", temperatureBefore, temperature())
        controls.btnDayNow.performClick()
        pass(100)
        assertEquals(before, places())
        for (button in listOf(controls.btnPlayDay, controls.btnDayNow)) assertTrue((button as MaterialButton).height >= 48 * 2)
    }

    /** What a step costs once the code is warm. Not a check. */
    @Test
    fun costOfAStep() {
        screen.open()
        repeat(3) { for (minutes in 5..1440 step 5) moveTheBarTo(minutes) }
        moveTheBarTo(0)
        val times = (5..1440 step 5).map { minutes -> System.nanoTime().let { start -> moveTheBarTo(minutes).let { System.nanoTime() - start } } }.sorted()
        println("PLAY | a step: ${times[times.size / 2] / 1000} µs, 9 of 10 within ${times[times.size * 9 / 10] / 1000}, the longest ${times.last() / 1000}")
        val start = System.nanoTime()
        repeat(20) { screen.main.repository.calculateSolarSummary(edmonton.latitude, edmonton.longitude, 0.0, java.time.LocalDate.of(2027, 1, 1).plusDays(it.toLong()), inRegina.id) }
        println("PLAY | the Sun of a day: ${(System.nanoTime() - start) / 20_000} µs")
        assertTrue(screen.main.findViewById<TextView>(R.id.tvPlaceTime).text.isNotEmpty())
    }
}
