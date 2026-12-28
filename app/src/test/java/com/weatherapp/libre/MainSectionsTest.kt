// Tests the sections of the real main page: opening, switching and closing, their order, Back, the widget's link and a screen reader.
package com.weatherapp.libre

import android.content.Intent
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.GravityCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.weatherapp.theme.BoutiqueThemeEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainSectionsTest {

    private lateinit var screen: MainScreenHarness

    private val allSections = InlineSubTab.entries - InlineSubTab.CURRENT

    @Before
    fun setUp() {
        ShadowSettings.set24HourTimeFormat(true)
        screen = MainScreenHarness()
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
        screen.preferences.storeForecast(montreal, montrealZone, minutesAgo(0), -7.5)
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.CURRENT) // all closed at the start
    }

    @After
    fun tearDown() {
        screen.close()
        RuntimeEnvironment.setFontScale(1f)
    }

    private fun active() = screen.main.astronomyManager.activeInlineSubTab

    private fun back() {
        screen.main.onBackPressedDispatcher.onBackPressed()
        screen.idle()
    }

    private fun assertOpen(section: InlineSubTab) {
        val expected = listOf(section).filter { it != InlineSubTab.CURRENT }
        assertEquals(expected, screen.openPages())
        assertEquals(section, active())
        assertEquals("After a turn", section.ordinal, screen.preferences.getSavedInlineSubTab())
        for (id in listOf(R.id.layoutPlaceClock, R.id.globe, R.id.layoutHeroSection, R.id.layoutWeatherDetailsContainer)) {
            assertEquals("The current weather", View.VISIBLE, screen.main.findViewById<View>(id).visibility)
        }
        for (other in allSections) {
            val state = if (other == section) "expanded" else "collapsed"
            assertTrue("$other: ${screen.button(other).contentDescription}", screen.button(other).contentDescription.endsWith(", $state"))
            val arrow = screen.row(other).findViewById<View>(R.id.ivSectionArrow)
            assertEquals("The arrow of $other, $state", if (other == section) 180f else 0f, arrow.rotation, 0f)
        }
    }

    @Test
    fun aTapOpensASectionAnotherSwitchesAndTheSameCloses() {
        screen.open()
        assertOpen(InlineSubTab.CURRENT)
        for (section in allSections) {
            screen.tap(section)
            assertOpen(section)
        }
        for (section in allSections) {
            if (active() != section) screen.tap(section)
            screen.tap(section)
            assertOpen(InlineSubTab.CURRENT)
        }
    }

    @Test
    fun everyPageIsFilledWhenItOpens() {
        screen.open()
        for ((section, list) in mapOf(
            InlineSubTab.HOURLY to R.id.rvInlineHourly, InlineSubTab.SEVEN_DAY to R.id.rvForecast,
            InlineSubTab.NATURAL_LIGHT to R.id.rvInlineSolarPhases, InlineSubTab.SOLUNAR to R.id.rvSolunarDays,
            InlineSubTab.NIGHT_VISIBILITY to R.id.rvNightVisPeriods, InlineSubTab.LUNAR_CALENDAR to R.id.rvInlineLunarWeek
        )) {
            screen.tap(section)
            idleMainLooperUntil { screen.rowsOf(list).isNotEmpty() }
            assertTrue(section.name, screen.main.findViewById<ViewGroup>(list).childCount > 0)
        }
        // A bright summer night has no dark window: then the page says so.
        screen.tap(InlineSubTab.DARK_SKY)
        idleMainLooperUntil { screen.rowsOf(R.id.rvDarkSkyWindows).isNotEmpty() || screen.text(R.id.tvDarkSkyEmptyState).isNotEmpty() }
    }

    /** A closed page is not drawn: the Sun of the day is worked out when it opens. */
    @Test
    fun aClosedNaturalLightIsNotDrawn() {
        screen.open()
        assertEquals(0, screen.rowsOf(R.id.rvInlineSolarPhases).size)
    }

    // Order

    private fun gapAbove(section: InlineSubTab): Int = (screen.row(section).layoutParams as ViewGroup.MarginLayoutParams).topMargin

    @Test
    fun theOrderAndTheHiddenOnesAreThoseOfTheMenu() {
        screen.preferences.menu.saveMenuOrder(
            listOf("SOLUNAR", "SEPARATOR", "CURRENT", "LUNAR_CALENDAR", "DARK_SKY", "HOURLY", "NATURAL_LIGHT", "SEPARATOR", "SEVEN_DAY", "NIGHT_VISIBILITY")
        )
        screen.preferences.menu.saveMenuEnabledFlags(InlineSubTab.entries.associateWith { it !in setOf(InlineSubTab.CURRENT, InlineSubTab.DARK_SKY) })
        screen.open()

        assertEquals(
            listOf(
                InlineSubTab.SOLUNAR, InlineSubTab.LUNAR_CALENDAR, InlineSubTab.HOURLY, InlineSubTab.NATURAL_LIGHT,
                InlineSubTab.SEVEN_DAY, InlineSubTab.NIGHT_VISIBILITY
            ),
            screen.shownRows()
        )
        assertOpen(InlineSubTab.CURRENT) // hidden in the old menu, but always there
        val wide = setOf(InlineSubTab.LUNAR_CALENDAR, InlineSubTab.SEVEN_DAY)
        for (section in screen.shownRows()) {
            assertEquals("$section begins a group", section in wide, gapAbove(section) > 2 * gapAbove(InlineSubTab.SOLUNAR))
        }
        for (section in screen.shownRows()) {
            screen.tap(section)
            assertOpen(section)
        }
    }

    @Test
    fun theOpenSectionStaysOpenInANewOrderAndClosesWhenItIsHidden() {
        screen.open()
        screen.tap(InlineSubTab.HOURLY)
        screen.preferences.menu.saveMenuOrder(MenuPreferences.DEFAULT_MENU_ORDER.reversed())
        screen.main.mainSections.arrange()
        assertOpen(InlineSubTab.HOURLY)
        assertEquals(InlineSubTab.SOLUNAR, screen.shownRows().first())
        assertEquals(InlineSubTab.HOURLY, screen.shownRows().last())

        screen.preferences.menu.saveMenuEnabledFlags(InlineSubTab.entries.associateWith { it != InlineSubTab.HOURLY })
        screen.main.mainSections.arrange()
        assertOpen(InlineSubTab.CURRENT)
        assertFalse(InlineSubTab.HOURLY in screen.shownRows())
    }

    // The section of the start

    @Test
    fun aFreshStartOpensTheChosenSectionAndATurnKeepsIt() {
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.NATURAL_LIGHT)
        screen.preferences.saveInlineSubTab(InlineSubTab.SOLUNAR.ordinal) // open when the app was closed the last time
        screen.open()
        assertOpen(InlineSubTab.NATURAL_LIGHT)
        screen.turnThePhone()
        assertOpen(InlineSubTab.NATURAL_LIGHT)

        screen.tap(InlineSubTab.DARK_SKY)
        screen.turnThePhone()
        assertOpen(InlineSubTab.DARK_SKY)
        screen.tap(InlineSubTab.DARK_SKY)
        screen.turnThePhone()
        assertOpen(InlineSubTab.CURRENT)

        screen.controller.pause().stop().destroy()
        screen.open()
        assertOpen(InlineSubTab.NATURAL_LIGHT)
    }

    @Test
    fun aChosenSectionThatIsHiddenLeavesAllClosed() {
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.SOLUNAR)
        screen.preferences.menu.saveMenuEnabledFlags(InlineSubTab.entries.associateWith { it != InlineSubTab.SOLUNAR })
        screen.open()
        assertOpen(InlineSubTab.CURRENT)
        screen.tap(InlineSubTab.HOURLY)
        back()
        assertOpen(InlineSubTab.CURRENT)
    }

    // Back

    @Test
    fun backClosesTheMenusThenTheDrawerThenTheSectionThenTheApp() {
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.SEVEN_DAY)
        screen.open()
        screen.tap(InlineSubTab.SOLUNAR)
        screen.main.binding.drawerLayout.openDrawer(GravityCompat.START, false)
        screen.main.settingsDialogManager.showMenuOrganizationScreen()
        screen.idle()

        back()
        assertEquals(0, screen.main.settingsDialogManager.getMenuStackDepth())
        assertTrue(screen.main.binding.drawerLayout.isDrawerOpen(GravityCompat.START))
        assertOpen(InlineSubTab.SOLUNAR)

        // The drawer closes with an animation, so only the call is looked at here.
        back()
        assertOpen(InlineSubTab.SOLUNAR)
        screen.main.binding.drawerLayout.closeDrawer(GravityCompat.START, false)

        back()
        assertOpen(InlineSubTab.CURRENT)
        assertFalse(screen.main.isFinishing)
        back()
        assertTrue(screen.main.isFinishing)
    }

    @Test
    fun backWithTheSectionOfTheStartClosesTheApp() {
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.SEVEN_DAY)
        screen.open()
        assertOpen(InlineSubTab.SEVEN_DAY)
        back()
        assertOpen(InlineSubTab.SEVEN_DAY)
        assertTrue(screen.main.isFinishing)
    }

    // The widget

    private fun widgetTap(section: String) = screen.main.handleWidgetIntent(
        Intent().putExtra(WeatherWidgetProvider.EXTRA_WIDGET_TAB_INDEX, 1).putExtra(WeatherWidgetProvider.EXTRA_WIDGET_SUBTAB, section)
    ).also { screen.idle() }

    @Test
    fun theLinkOfTheWidgetGoesToTheTopOfThePage() {
        screen.setAnimations(false)
        screen.open()
        screen.tap(InlineSubTab.HOURLY)
        assertTrue(screen.main.binding.scrollMain.scrollY > 0)

        assertTrue(widgetTap("CURRENT"))

        assertEquals(0, screen.main.binding.scrollMain.scrollY)
        assertEquals("-7.5°C", screen.text(R.id.tvCurrentTemp))
        // A later layout does not go back to the section.
        screen.main.binding.scrollMain.requestLayout()
        screen.idle()
        assertEquals(0, screen.main.binding.scrollMain.scrollY)

        widgetTap("SOLUNAR")
        assertOpen(InlineSubTab.SOLUNAR)
    }

    // The volume keys

    private fun volumeUp(): Boolean {
        val event = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)
        val isTaken = screen.main.onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, event)
        screen.main.onKeyUp(KeyEvent.KEYCODE_VOLUME_UP, event)
        return isTaken
    }

    @Test
    fun theVolumeKeysActOnTheOpenSection() {
        screen.open()
        val astronomy = screen.main.astronomyManager
        val (day, week) = astronomy.inlineGoldenDate to astronomy.inlineLunarWeekDate
        assertFalse("Nothing is open", volumeUp())
        screen.tap(InlineSubTab.NATURAL_LIGHT)
        assertTrue(volumeUp())
        screen.tap(InlineSubTab.LUNAR_CALENDAR)
        assertTrue(volumeUp())
        screen.tap(InlineSubTab.SOLUNAR)
        assertFalse("It has no dates", volumeUp())
        assertEquals(day.plusDays(1) to week.plusWeeks(1), astronomy.inlineGoldenDate to astronomy.inlineLunarWeekDate)
    }

    // A screen reader

    @Test
    fun aRowIsOneButtonAndAHeading() {
        screen.open()
        for (section in allSections) {
            val row = screen.button(section)
            val node = row.createAccessibilityNodeInfo()
            assertEquals(Button::class.java.name, node.className)
            assertFalse("The card is no second button", screen.row(section).isClickable || screen.row(section).isFocusable)
            assertTrue("$section", node.isHeading && node.isClickable && row.isFocusable)
            val spoken = row.contentDescription // its fact between the two: KeyFactsOnScreenTest
            assertTrue("$spoken", spoken.startsWith("${screen.main.getString(section.nameRes())}, ") && spoken.endsWith(", collapsed"))
            assertTrue("$section is ${row.height} high", row.height >= 48 * screen.main.resources.displayMetrics.density)
            val pictures = row.withDescendants().filterIsInstance<ImageView>()
            assertEquals(2, pictures.size)
            assertTrue(pictures.all { it.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_NO })
        }
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi")
    fun aRowSpeaksFrench() {
        screen.open()
        screen.tap(InlineSubTab.NATURAL_LIGHT)
        for ((section, name, state) in listOf(
            Triple(InlineSubTab.NATURAL_LIGHT, "Lumière naturelle, ", ", développé"),
            Triple(InlineSubTab.SEVEN_DAY, "Prévisions sur 7 jours, ", ", réduit")
        )) {
            val spoken = screen.button(section).contentDescription
            assertTrue("$spoken", spoken.startsWith(name) && spoken.endsWith(state))
        }
    }

    // The theme and the clock

    @Test
    fun theRowsTakeTheColoursOfANewTheme() {
        screen.open()
        screen.tap(InlineSubTab.SOLUNAR)
        for (mode in listOf(LocationPreferences.THEME_CREMA, LocationPreferences.THEME_JADE)) {
            screen.preferences.saveThemeMode(mode)
            screen.main.themeManager.applyTheme(mode)
            val palette = BoutiqueThemeEngine.getThemePalette(mode)
            for (section in allSections) {
                val row = screen.row(section)
                val card = row.findViewById<MaterialCardView>(R.id.cardSection)
                val background = if (section == InlineSubTab.SOLUNAR) palette.surfaceCardSecondary else palette.surfaceCard
                assertEquals("$section in theme $mode", background, card.cardBackgroundColor.defaultColor)
                assertEquals(palette.dividerColor, card.strokeColorStateList!!.defaultColor)
                assertEquals(palette.textPrimary, row.findViewById<TextView>(R.id.tvSectionName).currentTextColor)
                assertEquals(palette.textSecondary, row.findViewById<TextView>(R.id.tvSectionFact).currentTextColor)
                assertEquals(palette.brandPrimary, row.findViewById<ImageView>(R.id.ivSectionIcon).imageTintList!!.defaultColor)
                assertEquals(palette.textSecondary, row.findViewById<ImageView>(R.id.ivSectionArrow).imageTintList!!.defaultColor)
            }
        }
    }

    /** The names of the rows of Natural Light with the frame of what is now. */
    private fun framedPhases(): List<String> {
        val list = screen.main.findViewById<RecyclerView>(R.id.rvInlineSolarPhases)
        val holders = (0 until list.adapter!!.itemCount).map { place ->
            list.adapter!!.createViewHolder(list, 0).also { list.adapter!!.bindViewHolder(it, place) }.itemView
        }
        val widest = holders.maxOf { it.findViewById<MaterialCardView>(R.id.cardPhase).strokeWidth }
        return holders.filter { it.findViewById<MaterialCardView>(R.id.cardPhase).strokeWidth == widest }.map { it.allTexts().first() }
    }

    /** From three minutes before it on sunset is framed, while the fact of the row stays: so the page has a clock of its own. */
    @Test
    fun anOpenNaturalLightFollowsTheClock() {
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(3 * 60), 5.5) // an old one is not loaded again
        screen.open()
        screen.awaitFailedLoad()
        screen.tap(InlineSubTab.NATURAL_LIGHT)
        // Tomorrow's sunset is always still to come, whenever the test runs
        screen.main.findViewById<View>(R.id.btnInlineNextDay).performClick()
        screen.holdTheClock()
        val time = screen.rowsOf(R.id.rvInlineSolarPhases).single { it[0] == "Sunset" }[1]
        val sunset = LocalTime.parse(time).atDate(screen.main.astronomyManager.inlineGoldenDate).atZone(edmontonZone).toInstant()
        fun tickBefore(minutes: Long) = screen.main.weatherDisplayManager.followTheClock(sunset.minusSeconds(minutes * 60))

        val fact = screen.row(InlineSubTab.NATURAL_LIGHT).findViewById<TextView>(R.id.tvSectionFact)
        tickBefore(minutes = 8)
        // A fact that is over draws the page as well: this one must be in place, so that it does not
        idleMainLooperUntil { fact.text.startsWith("Golden Hour until") }
        tickBefore(minutes = 7)
        assertFalse("${framedPhases()}", "Sunset" in framedPhases())
        tickBefore(minutes = 2)
        assertTrue("${framedPhases()}", "Sunset" in framedPhases())
    }

    // Large letters

    private fun checkNamesAreWhole(scale: Float) {
        RuntimeEnvironment.setFontScale(scale)
        screen.open()
        for (section in allSections) {
            val name = screen.row(section).findViewById<TextView>(R.id.tvSectionName)
            val layout = name.layout
            assertTrue("$section at $scale", name.width > 0 && layout.lineCount <= 2 && (0 until layout.lineCount).all { layout.getEllipsisCount(it) == 0 })
            assertTrue("$section is cut", name.height >= layout.height)
        }
    }

    @Test
    fun theNamesAreWholeWithLargeLetters() = checkNamesAreWhole(1.3f)

    @Test
    fun theNamesAreWholeWithTheLargestLetters() = checkNamesAreWhole(2f)

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi")
    fun theFrenchNamesAreWholeWithTheLargestLetters() = checkNamesAreWhole(2f)
}
