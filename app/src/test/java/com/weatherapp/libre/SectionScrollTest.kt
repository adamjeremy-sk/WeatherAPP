// Tests that a section that opens on the real main page comes to the top of the window, and when the page leaves the position to the user.
package com.weatherapp.libre

import android.graphics.Rect
import android.view.View
import androidx.core.widget.NestedScrollView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SectionScrollTest {

    private lateinit var screen: MainScreenHarness

    private val scroll: NestedScrollView get() = screen.main.binding.scrollMain

    @Before
    fun setUp() {
        screen = MainScreenHarness()
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
        screen.preferences.storeForecast(montreal, montrealZone, minutesAgo(0), -7.5)
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.CURRENT) // all closed at the start
        screen.setAnimations(false)
    }

    @After
    fun tearDown() = screen.close()

    /** How far the top of the row is below the top of the window under the pinned tabs. */
    private fun distance(section: InlineSubTab): Int {
        val place = Rect()
        scroll.offsetDescendantRectToMyCoords(screen.row(section), place)
        return place.top - scroll.paddingTop - scroll.scrollY
    }

    private fun end(): Int = scroll.getChildAt(0).height - (scroll.height - scroll.paddingTop - scroll.paddingBottom)

    /** The list of the page is there, and what is posted has run. */
    private fun awaitPage(section: InlineSubTab, list: Int) {
        idleMainLooperUntil { screen.rowsOf(list).isNotEmpty() && screen.main.findViewById<View>(list).height > 0 }
        assertEquals(listOf(section), screen.openPages())
    }

    private fun assertAtTop(section: InlineSubTab) = assertEquals("$section, scrolled to ${scroll.scrollY} of ${end()}", 0, distance(section))

    private fun checkOpeningBelowAnOpenOne(pinned: Boolean) {
        screen.preferences.saveLocationTabsSticky(pinned)
        screen.open()
        assertEquals(0, scroll.scrollY)

        screen.tap(InlineSubTab.HOURLY)
        assertAtTop(InlineSubTab.HOURLY)
        screen.tap(InlineSubTab.NATURAL_LIGHT) // its page is below the 36 hours that close now
        assertAtTop(InlineSubTab.NATURAL_LIGHT)
        screen.tap(InlineSubTab.HOURLY) // and back to one above
        assertAtTop(InlineSubTab.HOURLY)

        val tabs = Rect().also { screen.main.binding.cardLocationTabs.getGlobalVisibleRect(it) }
        val row = Rect().also { screen.row(InlineSubTab.HOURLY).getGlobalVisibleRect(it) }
        if (pinned) {
            assertTrue("The tabs $tabs are above the row $row", tabs.height() > 0 && tabs.bottom <= row.top)
        } else {
            assertTrue("The tabs have scrolled away: $tabs", !screen.main.binding.cardLocationTabs.getGlobalVisibleRect(Rect()))
        }
    }

    @Test
    fun aSectionBelowAnOpenOneComesToTheTopUnderPinnedTabs() = checkOpeningBelowAnOpenOne(pinned = true)

    @Test
    fun aSectionBelowAnOpenOneComesToTheTopWithoutPinnedTabs() = checkOpeningBelowAnOpenOne(pinned = false)

    /** The lunar calendar comes a moment after it is opened, and only then the page is long enough. */
    @Test
    fun aListThatComesLaterStillBringsItsRowToTheTop() {
        screen.preferences.menu.saveMenuOrder(MenuPreferences.DEFAULT_MENU_ORDER - "LUNAR_CALENDAR" + "LUNAR_CALENDAR") // the last one
        screen.open()
        screen.tap(InlineSubTab.LUNAR_CALENDAR)
        assertTrue("Too short yet: ${distance(InlineSubTab.LUNAR_CALENDAR)}", distance(InlineSubTab.LUNAR_CALENDAR) > 0)
        awaitPage(InlineSubTab.LUNAR_CALENDAR, R.id.rvInlineLunarWeek)
        assertAtTop(InlineSubTab.LUNAR_CALENDAR)
    }

    @Test
    fun aShortPageAtTheEndIsShownWhole() {
        screen.open()
        screen.tap(InlineSubTab.SOLUNAR)
        awaitPage(InlineSubTab.SOLUNAR, R.id.rvSolunarDays)
        assertTrue(distance(InlineSubTab.SOLUNAR) >= 0)
        assertTrue(distance(InlineSubTab.SOLUNAR) == 0 || scroll.scrollY == end())
    }

    @Test
    fun aUserWhoHasScrolledIsLeftAlone() {
        screen.open()
        screen.tap(InlineSubTab.HOURLY)
        scroll.scrollBy(0, 300)
        val position = scroll.scrollY
        screen.main.weatherDisplayManager.showInCurrentUnits()
        scroll.getChildAt(0).requestLayout()
        screen.idle()
        assertEquals(position, scroll.scrollY)
    }

    @Test
    fun closingLeavesTheRowWhereItIs() {
        screen.open()
        screen.tap(InlineSubTab.HOURLY)
        screen.tap(InlineSubTab.HOURLY)
        assertEquals("As near to the top as the page allows", minOf(distance(InlineSubTab.HOURLY) + scroll.scrollY, end()), scroll.scrollY)
    }

    /** Without a stored forecast the list of the new place is empty first: the page is short and would stay scrolled up. */
    @Test
    fun aChangeOfPlaceKeepsTheOpenSectionAtTheTop() {
        screen.open()
        screen.tap(InlineSubTab.LUNAR_CALENDAR)
        awaitPage(InlineSubTab.LUNAR_CALENDAR, R.id.rvInlineLunarWeek)
        assertAtTop(InlineSubTab.LUNAR_CALENDAR)
        screen.selectTab(2)
        screen.awaitFailedLoad()
        assertEquals(0, screen.rowsOf(R.id.rvInlineLunarWeek).size)
        screen.selectTab(1)
        awaitPage(InlineSubTab.LUNAR_CALENDAR, R.id.rvInlineLunarWeek)
        assertAtTop(InlineSubTab.LUNAR_CALENDAR)
    }

    @Test
    fun aTurnKeepsTheOpenSectionAtTheTopOnlyIfItWasThere() {
        screen.open()
        screen.tap(InlineSubTab.HOURLY)
        scroll.scrollBy(0, 500) // reading the list
        screen.turnThePhone()
        assertAtTop(InlineSubTab.HOURLY)

        scroll.scrollTo(0, 0) // reading the current weather
        screen.turnThePhone()
        assertEquals(0, scroll.scrollY)
        assertEquals(listOf(InlineSubTab.HOURLY), screen.openPages())
    }

    @Test
    fun aFreshStartShowsTheTopOfThePage() {
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.HOURLY)
        screen.open()
        assertEquals(listOf(InlineSubTab.HOURLY), screen.openPages())
        assertEquals(0, scroll.scrollY)
    }

    /** The positions in the next frames, of half a second if [count] is not given. A longer step of the clock would be one frame. */
    private fun frames(count: Int = 30): List<Int> = (0 until count).map {
        shadowOf(screen.app.mainLooper).idleFor(Duration.ofMillis(17))
        scroll.scrollY
    }

    /**
     * From here on a frame comes only when a test moves the clock. Otherwise every idle() moves it until no frame is asked
     * for, half a second at a tap, and the whole glide is over before the test looks.
     */
    private fun holdTheFrames() {
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        ShadowChoreographer.setPaused(true)
    }

    /** With animations on the page glides from where the row was tapped, and ends at the same place. */
    @Test
    fun theGlideStartsWhereTheRowWasTappedAndEndsAtTheTop() {
        screen.setAnimations(true)
        screen.open()
        screen.tap(InlineSubTab.HOURLY)
        frames()
        assertAtTop(InlineSubTab.HOURLY)

        scroll.scrollTo(0, distance(InlineSubTab.NATURAL_LIGHT) + scroll.scrollY - 400) // below the 36 hours, on the screen
        screen.idle()
        val before = scroll.scrollY
        val finger = distance(InlineSubTab.NATURAL_LIGHT) // as near to 400 as the end of the page allows
        assertTrue("On the screen: $finger", finger in 300..scroll.height)
        holdTheFrames()
        screen.tap(InlineSubTab.NATURAL_LIGHT)
        frames(1) // the one that lays the page out
        assertTrue("The page is shorter: ${scroll.scrollY} after $before", scroll.scrollY < before)
        assertEquals("The hours have closed, the row is under the finger", finger, distance(InlineSubTab.NATURAL_LIGHT))
        val positions = frames()
        assertAtTop(InlineSubTab.NATURAL_LIGHT)
        assertEquals("Only forwards", positions.sorted(), positions)
        assertTrue("In steps: $positions", positions.distinct().size > 5)
    }

    /** The page is on its way after a tap on Hourly. */
    private fun startAGlide() {
        screen.setAnimations(true)
        screen.open()
        holdTheFrames()
        screen.tap(InlineSubTab.HOURLY)
        frames(6)
        assertTrue("On its way: ${scroll.scrollY}", scroll.scrollY > 0 && distance(InlineSubTab.HOURLY) > 0)
    }

    @Test
    fun theLinkOfTheWidgetEndsAGlide() {
        startAGlide()
        screen.main.mainSections.goToTop()
        frames()
        assertEquals(0, scroll.scrollY)
    }

    @Test
    fun aFingerEndsAGlide() {
        startAGlide()
        val position = scroll.scrollY + 40
        scroll.scrollTo(0, position)
        assertEquals(listOf(position), frames().distinct())
    }
}
