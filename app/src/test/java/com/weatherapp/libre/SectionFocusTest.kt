// Tests that the lists of the sections do not take the focus of a keyboard when they come back, which would scroll the page, and that they can be reached.
package com.weatherapp.libre

import android.graphics.Rect
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowInstrumentation

/**
 * While the drawer layout, which is around the whole page, has the focus itself, Android passes it on to any view inside that appears and
 * can take it. So it is here from the start of the screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SectionFocusTest {

    private lateinit var screen: MainScreenHarness

    private val lists = mapOf(
        InlineSubTab.HOURLY to R.id.rvInlineHourly, InlineSubTab.SEVEN_DAY to R.id.rvForecast,
        InlineSubTab.NATURAL_LIGHT to R.id.rvInlineSolarPhases, InlineSubTab.DARK_SKY to R.id.rvDarkSkyWindows,
        InlineSubTab.NIGHT_VISIBILITY to R.id.rvNightVisPeriods, InlineSubTab.SOLUNAR to R.id.rvSolunarDays,
        InlineSubTab.LUNAR_CALENDAR to R.id.rvInlineLunarWeek
    )

    private val scroll get() = screen.main.binding.scrollMain

    @Before
    fun setUp() = newScreen()

    @After
    fun tearDown() = screen.close()

    private fun newScreen() {
        screen = MainScreenHarness()
        screen.preferences.storeForecast(montreal, montrealZone, minutesAgo(0), 5.5)
        screen.preferences.storeForecast(sydney, sydneyZone, minutesAgo(0), 21.5)
        screen.preferences.saveActiveTabIndex(1) // Montreal and Sydney have dark hours in every night of the year
        screen.preferences.saveLocationTabsSticky(true)
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
        screen.setAnimations(false)
    }

    private fun list(section: InlineSubTab): RecyclerView = screen.main.findViewById(lists.getValue(section))

    private fun awaitList(section: InlineSubTab) {
        idleMainLooperUntil { list(section).visibility == View.VISIBLE && list(section).childCount > 0 && list(section).height > 0 }
        repeat(20) { idleMainLooperUntil { true } }
    }

    private fun focused(): View? = screen.main.window.decorView.findFocus()

    /** The user is at the end of the open page; the warning of the other place takes the page to its top, and then its list comes. */
    @Test
    fun aListThatComesBackDoesNotMoveThePage() {
        val moved = mutableListOf<String>()
        for (section in lists.keys) {
            screen.close()
            newScreen()
            screen.open()
            screen.controller.windowFocusChanged(true)
            screen.tap(section)
            awaitList(section)
            screen.main.mainSections.goToTop()
            assertEquals("Around the page", screen.main.binding.drawerLayout, focused())
            assertEquals("Montreal", screen.main.weatherDisplayManager.currentLocation.name)
            screen.main.binding.tabLayoutLocations.getTabAt(2)!!.select()
            awaitList(section)
            if (scroll.scrollY != 0) moved += "$section to ${scroll.scrollY}, focus on ${focused()}"
        }
        assertEquals(emptyList<String>(), moved)
    }

    private fun press(key: Int) {
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) screen.main.window.decorView.dispatchKeyEvent(KeyEvent(action, key))
        screen.idle()
    }

    /** From the row of the section downwards the page scrolls through the list; a row that can be tapped gets the focus. */
    @Test
    fun theirRowsAreReachedWithTheKeysAndByAScreenReader() {
        ShadowInstrumentation.getInstrumentation().setInTouchMode(false)
        for (section in listOf(InlineSubTab.DARK_SKY, InlineSubTab.NIGHT_VISIBILITY, InlineSubTab.SOLUNAR)) {
            screen.close()
            newScreen()
            screen.preferences.saveActiveTabIndex(2)
            screen.open()
            screen.controller.windowFocusChanged(true)
            screen.tap(section)
            awaitList(section)
            val rows = (0 until list(section).childCount).map { list(section).getChildAt(it) }
            assertTrue("$section", rows.all { row -> row.withDescendants().any { it is TextView && it.isImportantForAccessibility } })
            assertTrue(screen.button(section).requestFocus())
            val seen = mutableSetOf<View>()
            val touched = mutableSetOf<View>()
            repeat(40) { number ->
                if (number > 0) press(KeyEvent.KEYCODE_DPAD_DOWN) // first what is on the screen before the first key
                seen += rows.filter { it.getGlobalVisibleRect(Rect()) }
                focused()?.let { touched += it }
            }
            assertEquals("$section: rows on the screen", rows.size, seen.size)
            assertEquals("$section: rows with the focus", rows.filter { it.isFocusable }.toSet(), rows.filter { it in touched }.toSet())
        }
    }
}
