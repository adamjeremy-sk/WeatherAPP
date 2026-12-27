// Tests that a change of the phone's 12/24-hour setting is on the screen when the user returns to the app.
package com.weatherapp.libre

import android.view.View
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class TimeFormatChangeTest {

    private lateinit var screen: MainScreenHarness

    @Before
    fun setUp() {
        ShadowSettings.set24HourTimeFormat(true)
        screen = MainScreenHarness()
        screen.setAnimations(false)
        screen.phoneIn("America/Edmonton")
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
        screen.open()
        screen.tap(InlineSubTab.HOURLY)
    }

    @After
    fun tearDown() = screen.close()

    private fun header() = screen.text(R.id.tvSelectedDateHeader)

    private fun hours() = screen.rowsOf(R.id.rvInlineHourly).flatten().filter { ':' in it }

    private fun marked(text: String) = text.endsWith(" AM") || text.endsWith(" PM")

    @Test
    fun theReturnToTheAppWritesTheTimesTheNewWay() {
        val first = screen.main
        assertTrue(header(), " AM " !in header() && " PM " !in header())
        assertTrue("${hours()}", hours().none(::marked))

        ShadowSettings.set24HourTimeFormat(false)
        screen.toTheBackAndToTheFront()

        assertTrue("the screen is built again", screen.main !== first)
        assertTrue(header(), " AM " in header() || " PM " in header())
        assertTrue("${hours()}", hours().isNotEmpty() && hours().all(::marked))
        assertEquals("the open section stays open", listOf(InlineSubTab.HOURLY), screen.openPages())
        assertEquals(View.VISIBLE, screen.page(InlineSubTab.HOURLY).visibility)
    }

    @Test
    fun aReturnWithTheSameSettingKeepsTheScreen() {
        val first = screen.main
        screen.toTheBackAndToTheFront()
        assertTrue(screen.main === first)
    }
}
