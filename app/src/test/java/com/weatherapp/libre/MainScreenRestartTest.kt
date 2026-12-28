// Tests what a turn of the phone keeps and does not start again, the error panel, and the dates of the main screen (audit M11, L7, L8, L11, L12).
package com.weatherapp.libre

import android.view.View
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34], qualifiers = "en",
    shadows = [ShadowUpdateFactory::class], instrumentedPackages = ["com.google.android.play.core.appupdate"]
)
class MainScreenRestartTest {

    private lateinit var screen: MainScreenHarness

    @Before
    fun setUp() {
        screen = MainScreenHarness()
        ShadowUpdateFactory.asked = 0
        ShadowSettings.set24HourTimeFormat(true)
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
    }

    @After
    fun tearDown() = screen.close()

    private fun choosePage(page: InlineSubTab) {
        val weather = screen.main.weatherDisplayManager
        screen.main.astronomyManager.switchInlineSubTab(page, weather.currentLocation, weather.locationTimezone)
        screen.idle()
    }

    @Test
    fun everyPageStaysOpenWhenThePhoneIsTurned() {
        screen.open()
        for (page in InlineSubTab.entries) {
            choosePage(page)
            screen.turnThePhone()
            assertEquals(page, screen.main.astronomyManager.activeInlineSubTab)
        }
        assertEquals("The last one is the lunar calendar", View.VISIBLE, screen.main.findViewById<View>(R.id.layoutInlineLunarCalendarContainer).visibility)
    }

    @Test
    fun anUnknownPageNumberOpensTheFirstPage() {
        val raw = screen.app.getSharedPreferences("weather_location_prefs", 0)
        for (number in listOf(-1, InlineSubTab.entries.size, 99)) {
            raw.edit().putInt("app_inline_sub_tab_index", number).commit()
            assertEquals(0, screen.preferences.getSavedInlineSubTab())
        }
        for (page in InlineSubTab.entries) {
            raw.edit().putInt("app_inline_sub_tab_index", page.ordinal).commit()
            assertEquals(page.ordinal, screen.preferences.getSavedInlineSubTab())
        }
    }

    @Test
    fun aTurnOfThePhoneIsNoNewStart() {
        screen.open()
        assertEquals(1, screen.preferences.getAppLaunchCount())
        assertEquals(1, ShadowUpdateFactory.asked)

        repeat(3) { screen.turnThePhone() }

        assertEquals(1, screen.preferences.getAppLaunchCount())
        assertEquals("Google Play is asked once", 1, ShadowUpdateFactory.asked)

        screen.controller.pause().stop().destroy()
        screen.open()
        assertEquals(2, screen.preferences.getAppLaunchCount())
        assertEquals(2, ShadowUpdateFactory.asked)
    }

    private fun checkClosedByATurn(show: LocationDialogManager.() -> Unit) {
        screen.open()
        screen.main.locationDialogManager.show()
        screen.idle()
        val dialog = ShadowDialog.getLatestDialog()
        assertTrue(dialog.isShowing)
        screen.turnThePhone()
        assertFalse("Its window is left behind", dialog.isShowing)
    }

    @Test
    fun thePlaceSearchIsClosedWhenThePhoneIsTurned() = checkClosedByATurn { showSearchLocationDialog { } }

    @Test
    fun theListOfRecentPlacesIsClosedWhenThePhoneIsTurned() = checkClosedByATurn { showRecentLocationsDialog { } }

    @Test
    fun theErrorPanelSaysWhatToDo() {
        screen.open()
        screen.selectTab(1)
        screen.awaitFailedLoad()
        assertEquals(
            "The forecast could not be loaded. Check the connection and try again.",
            screen.main.binding.tvErrorMessage.text.toString()
        )
    }

    @Test
    @Config(qualifiers = "fr")
    fun theErrorPanelIsInFrench() {
        screen.open()
        screen.selectTab(1)
        screen.awaitFailedLoad()
        assertEquals(
            "Impossible de charger les prévisions. Vérifiez la connexion et réessayez.",
            screen.main.binding.tvErrorMessage.text.toString()
        )
    }

    // Dates

    private fun dividers(): List<String> = screen.rowsOf(R.id.rvInlineHourly).filter { it.size == 1 }.map { it.single() }

    private fun dataInformation(): String {
        screen.main.binding.layoutHeroSection.performClick()
        screen.idle()
        val message = ShadowDialog.getLatestDialog().findViewById<android.widget.TextView>(android.R.id.message)
        return message.text.toString().lines().first()
    }

    @Test
    fun theDatesAreInTheEnglishOrder() {
        ShadowSettings.set24HourTimeFormat(false)
        screen.open()
        val day = Regex("""[A-Z][a-z]{2}, [A-Z][a-z]{2} \d{1,2}""")
        assertTrue("${dividers()}", dividers().size >= 2 && dividers().all { day.matches(it) })
        val data = dataInformation()
        assertTrue(data, Regex("""Cached: ${day.pattern} • \d{1,2}:\d{2} [AP]M""").matches(data))
    }

    @Test
    @Config(qualifiers = "fr")
    fun theDatesAreInTheFrenchOrder() {
        screen.open()
        val day = Regex("""\p{Ll}{3}\. \d{1,2} [\p{Ll}.]+""")
        assertTrue("${dividers()}", dividers().size >= 2 && dividers().all { day.matches(it) })
        val data = dataInformation()
        assertTrue(data, Regex("""Mis en cache\u00a0: ${day.pattern} • \d{2}:\d{2}""").matches(data))
    }

    /** The eighth and last day of the forecast is today, so fewer than 36 hours are left. */
    private fun lastRowOfAShortList(): String {
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(7 * 24 * 60), 5.5)
        screen.preferences.saveCacheTtlMinutes(100_000)
        screen.open()
        return screen.rowsOf(R.id.rvInlineHourly).last().single()
    }

    @Test
    fun theEndOfAShortHourlyListIsNamed() {
        assertEquals("Hourly data ends here for this model", lastRowOfAShortList())
    }

    @Test
    @Config(qualifiers = "fr")
    fun theEndOfAShortHourlyListIsNamedInFrench() {
        assertEquals("Fin des données horaires de ce modèle", lastRowOfAShortList())
    }
}
