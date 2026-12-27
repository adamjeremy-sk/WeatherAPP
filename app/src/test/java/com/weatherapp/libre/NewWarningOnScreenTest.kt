// Tests that a warning is on the screen when it is new, wherever the user is on the real main page, and that nothing moves for one that was shown.
package com.weatherapp.libre

import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import androidx.core.view.GravityCompat
import androidx.core.widget.NestedScrollView
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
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
import org.robolectric.shadows.ShadowDialog
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewWarningOnScreenTest {

    private lateinit var screen: MainScreenHarness

    private val duluth =
        LocationItem(id = 3L, name = "Duluth", admin1 = "Minnesota", country = "United States", countryCode = "US", latitude = 46.7867, longitude = -92.1005)

    private val scroll: NestedScrollView get() = screen.main.binding.scrollMain
    private val banner: View get() = screen.main.binding.layoutAlertBanner.root

    @Before
    fun setUp() = newScreen()

    @After
    fun tearDown() = screen.close()

    /** Edmonton, Montreal and Duluth on the tabs, no warning anywhere, all sections closed. */
    private fun newScreen() {
        screen = MainScreenHarness()
        screen.app.getSharedPreferences(GlobalAlertCache.PREFS_NAME, 0).edit().clear().commit()
        screen.preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        screen.preferences.saveTabLocation(2, duluth)
        screen.preferences.saveActiveTabIndex(0)
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
        screen.preferences.storeForecast(montreal, montrealZone, minutesAgo(0), -7.5)
        screen.preferences.storeForecast(duluth, ZoneId.of("America/Chicago"), minutesAgo(0), 1.5)
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
        screen.setAnimations(false)
    }

    // What a sync leaves in the cache

    private fun warning(
        id: String,
        place: LocationItem = edmonton,
        severity: AlertSeverity = AlertSeverity.ORANGE,
        follows: String? = null,
        source: AlertSource = AlertSource.ECCC,
        event: String = "Tornado Warning",
        isQuiet: Boolean = false,
        lasts: Long = 7200
    ) = UnifiedAlert(
        id, source, place.latitude, place.longitude, severity, event, "$event in effect", "The description.", "Take cover.", null,
        Instant.now().plusSeconds(lasts).toString(), "area", msgType = if (follows == null) "Alert" else "Update", references = listOfNotNull(follows),
        sent = Instant.now().minusSeconds(if (follows == null) 600 else 60).toString(), isQuiet = isQuiet
    )

    private fun sync(place: LocationItem, vararg alerts: UnifiedAlert) = GlobalAlertCache.writeAlertsForLocation(screen.app, place, alerts.toList())

    private fun aMinutePasses() = shadowOf(screen.app.mainLooper).idleFor(Duration.ofMinutes(1))

    // What the user does and sees

    private fun openScreen() {
        screen.open()
        coverThePage(false)
    }

    /** Android gives the page's window the focus, and takes it when a dialog opens over it; Robolectric does neither. */
    private fun coverThePage(isCovered: Boolean) {
        screen.controller.windowFocusChanged(!isCovered)
        screen.idle()
    }

    private fun openSection(section: InlineSubTab = InlineSubTab.HOURLY) {
        screen.tap(section)
        awaitPage(section)
        assertTrue("The top of the page is out of sight: ${scroll.scrollY}", scroll.scrollY > 400)
    }

    private fun awaitPage(section: InlineSubTab) {
        val list = if (section == InlineSubTab.LUNAR_CALENDAR) R.id.rvInlineLunarWeek else R.id.rvInlineHourly
        idleMainLooperUntil { screen.rowsOf(list).isNotEmpty() && screen.main.findViewById<View>(list).height > 0 }
        assertEquals(listOf(section), screen.openPages())
    }

    private fun tapTheNotificationOf(place: LocationItem) {
        val tap = Intent().putExtra("EXTRA_LOCATION_KEY", GlobalAlertCache.cacheKey(place))
        screen.controller.pause().newIntent(tap).resume()
        screen.idle()
    }

    private fun assertInSight(what: String) {
        assertEquals("$what: a banner", View.VISIBLE, banner.visibility)
        assertEquals("$what: the page is at its top", 0, scroll.scrollY)
        val title = screen.main.findViewById<View>(R.id.tvAlertHeaderTitle)
        assertTrue("$what: the title is on the screen", title.height > 0 && title.getGlobalVisibleRect(Rect()))
    }

    private fun assertStays(what: String, position: Int) = assertEquals(what, position, scroll.scrollY)

    /** The open section goes on standing at the top of the window, which moves a little when a line above it comes or goes. */
    private fun assertRowAtTop(what: String, section: InlineSubTab = InlineSubTab.HOURLY) {
        val place = Rect().also { scroll.offsetDescendantRectToMyCoords(screen.row(section), it) }
        assertEquals(what, scroll.scrollY, place.top - scroll.paddingTop)
    }

    private fun touch(action: Int, x: Float = 300f, y: Float = 900f) {
        val time = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(time, time, action, x, y, 0)
        screen.main.dispatchTouchEvent(event)
        event.recycle()
        screen.idle()
    }

    /** [check] on a new screen for a list that is there at once and one that comes late, with pinned tabs and without. */
    private fun onEachPage(check: (what: String, section: InlineSubTab) -> Unit) {
        for (pinned in listOf(false, true)) {
            for (section in listOf(InlineSubTab.HOURLY, InlineSubTab.LUNAR_CALENDAR)) {
                screen.close()
                newScreen()
                screen.preferences.saveLocationTabsSticky(pinned)
                openScreen()
                openSection(section)
                check("$section, tabs pinned: $pinned", section)
                awaitPage(section) // the list of the place comes, and does not pull the page down again
                assertInSight("$section, tabs pinned: $pinned, with its list")
            }
        }
    }

    // The ways by which a warning comes

    @Test
    fun aTapOnTheNotificationShowsTheWarning() = onEachPage { what, _ ->
        sync(montreal, warning("a", montreal))
        tapTheNotificationOf(montreal)
        assertEquals("-7.5°C", screen.text(R.id.tvCurrentTemp))
        assertInSight(what)
    }

    @Test
    fun aChangeToATabWithAWarningShowsIt() = onEachPage { what, _ ->
        sync(montreal, warning("a", montreal))
        screen.selectTab(1)
        assertInSight(what)
    }

    @Test
    fun aWarningThatCameInTheBackgroundIsShownOnReturn() = onEachPage { what, _ ->
        screen.controller.pause().stop()
        sync(edmonton, warning("a"))
        screen.controller.start().resume()
        screen.idle()
        assertInSight(what)
    }

    @Test
    fun aWarningThatComesWhileThePageIsOpenIsShown() = onEachPage { what, _ ->
        sync(edmonton, warning("a"))
        aMinutePasses()
        assertInSight(what)
    }

    /** The page is shorter then, and the banner nearer. */
    @Test
    fun aNewWarningIsShownWithTheCurrentWeatherClosedToo() {
        openScreen()
        screen.tap(InlineSubTab.CURRENT)
        screen.tap(InlineSubTab.HOURLY)
        awaitPage(InlineSubTab.HOURLY)
        scroll.scrollBy(0, 500)
        assertTrue("Out of sight: ${scroll.scrollY}", scroll.scrollY > 400)
        sync(edmonton, warning("a"))
        aMinutePasses()
        assertInSight("Closed")
        assertEquals("It stays closed", View.GONE, screen.page(InlineSubTab.CURRENT).visibility)
    }

    /** It has no notification, so the banner is the only sign of it. */
    @Test
    fun anAdvisoryOfTheUnitedStatesIsShown() = onEachPage { what, _ ->
        sync(duluth, warning("n", duluth, AlertSeverity.YELLOW, source = AlertSource.NWS, event = "Winter Weather Advisory", isQuiet = true))
        screen.selectTab(2)
        assertInSight(what)
    }

    // 1. The notification

    /** Also one that was shown before, wherever the user has scrolled; the section stays open. */
    @Test
    fun theNotificationOfAWarningThatWasShownGoesToTheTopToo() {
        sync(edmonton, warning("a"))
        openScreen()
        assertInSight("At the start")
        openSection()
        scroll.scrollBy(0, 500)
        tapTheNotificationOf(edmonton)
        assertInSight("After the tap")
        assertEquals(listOf(InlineSubTab.HOURLY), screen.openPages())
    }

    @Test
    fun theNotificationClosesTheScreensThatCoverThePage() {
        sync(edmonton, warning("a"))
        openScreen()
        openSection()
        screen.main.binding.drawerLayout.openDrawer(GravityCompat.START, false)
        screen.main.settingsDialogManager.showSystemSettingsScreen(screen.main.weatherDisplayManager)
        screen.main.settingsDialogManager.showBehaviourSettingsScreen()
        screen.idle()
        assertEquals(2, screen.main.settingsDialogManager.getMenuStackDepth())

        tapTheNotificationOf(edmonton)

        assertEquals(0, screen.main.settingsDialogManager.getMenuStackDepth())
        assertTrue(ShadowDialog.getShownDialogs().none { it.isShowing })
        assertFalse(screen.main.binding.drawerLayout.isDrawerOpen(GravityCompat.START))
        assertInSight("Under them")
    }

    @Test
    fun theNotificationTakesNoAnswerAway() {
        sync(edmonton, warning("a"))
        openScreen()
        val main = screen.main
        main.settingsDialogManager.showSystemSettingsScreen(main.weatherDisplayManager)
        main.settingsDialogManager.showWeatherAlertsSettingsScreen()
        screen.idle()
        val minutes = ShadowDialog.getLatestDialog().findViewById<EditText>(R.id.etSolarLeadMins)
        assertTrue(minutes.requestFocus())
        minutes.setText("1") // on the way to 15
        tapTheNotificationOf(edmonton)
        assertEquals("The field that is typed in, and the screen under it", 2, main.settingsDialogManager.getMenuStackDepth())
        assertTrue(minutes.isFocused)
        minutes.clearFocus()
        main.settingsDialogManager.cleanup()
        screen.idle()

        main.locationDialogManager.showSearchLocationDialog { }
        val search = ShadowDialog.getLatestDialog()
        tapTheNotificationOf(edmonton)
        assertTrue("The search for a place", search.isShowing)
        search.findViewById<View>(R.id.etSearchLocation).clearFocus()
        tapTheNotificationOf(edmonton)
        assertFalse("Nobody types in it", search.isShowing)

        screen.preferences.saveRecentLocation(sydney)
        main.locationDialogManager.showRecentLocationsDialog { }
        val recent = ShadowDialog.getLatestDialog()
        assertTrue(recent !== search && recent.isShowing)
        tapTheNotificationOf(edmonton)
        assertFalse("The list of recent places asks nothing", recent.isShowing)

        openSection(InlineSubTab.LUNAR_CALENDAR)
        main.findViewById<View>(R.id.btnInlineLunarCache).performClick() // "Proceed?"
        val question = ShadowDialog.getLatestDialog()
        tapTheNotificationOf(edmonton)
        assertTrue("A question", question.isShowing)
        assertEquals(0, scroll.scrollY)
    }

    // 2. New and not new

    @Test
    fun whatWasShownDoesNotMoveThePageAgain() {
        sync(edmonton, warning("a"))
        sync(montreal, warning("b", montreal))
        openScreen()
        screen.selectTab(1)
        screen.selectTab(0)
        openSection()
        scroll.scrollBy(0, 200)
        val position = scroll.scrollY

        aMinutePasses()
        assertStays("A minute later", position)
        sync(edmonton, warning("a2", follows = "a"))
        aMinutePasses()
        assertStays("An update of the same warning", position)
        sync(edmonton, warning("a3", severity = AlertSeverity.YELLOW, follows = "a2"))
        aMinutePasses()
        assertStays("One that is less serious", position)
        screen.toTheBackAndToTheFront()
        assertStays("The return", position)
        screen.preferences.saveUnitSystem(UnitSystem.US_CUSTOMARY)
        screen.main.weatherDisplayManager.showInCurrentUnits()
        screen.idle()
        assertStays("Other units", position)
        screen.preferences.saveThemeMode(LocationPreferences.THEME_JADE)
        screen.main.themeManager.applyTheme(LocationPreferences.THEME_JADE)
        screen.idle()
        assertStays("Another theme", position)
        screen.selectTab(1)
        assertStays("A tab whose warning was seen", position)
        screen.selectTab(0)
        assertStays("And back", position)
    }

    /** The row that was at the top is there again, with the banner somewhere above it. */
    @Test
    fun aTurnOfThePhoneDoesNotMakeAWarningNew() {
        sync(edmonton, warning("a"))
        sync(montreal, warning("b", montreal))
        openScreen()
        screen.selectTab(1)
        openSection()
        screen.turnThePhone()
        coverThePage(false)
        awaitPage(InlineSubTab.HOURLY)
        assertRowAtTop("After the turn")
        aMinutePasses()
        assertRowAtTop("A minute later")
        screen.selectTab(0)
        awaitPage(InlineSubTab.HOURLY)
        assertRowAtTop("The other tab, seen before the turn")
    }

    @Test
    fun aWarningThatBecomesMoreSeriousIsNew() {
        sync(edmonton, warning("a"))
        openScreen()
        openSection()
        sync(edmonton, warning("a2", severity = AlertSeverity.RED, follows = "a"))
        aMinutePasses()
        assertInSight("Orange to red")

        openSection(InlineSubTab.LUNAR_CALENDAR)
        sync(edmonton, warning("a3", severity = AlertSeverity.YELLOW, follows = "a2"))
        aMinutePasses()
        sync(edmonton, warning("a4", severity = AlertSeverity.ORANGE, follows = "a3"))
        aMinutePasses()
        assertRowAtTop("It was red when it was on the screen", InlineSubTab.LUNAR_CALENDAR)
        scroll.scrollTo(0, 0) // now it is orange there
        screen.idle()
        scroll.scrollTo(0, 900)
        sync(edmonton, warning("a5", severity = AlertSeverity.RED, follows = "a4"))
        aMinutePasses()
        assertInSight("Red again")
    }

    /** The severity of a Tornado Warning of the United States is the highest from the start. */
    @Test
    fun anEmergencyIsMoreSeriousThanTheWarningThatItWas() {
        sync(duluth, warning("n", duluth, AlertSeverity.RED, source = AlertSource.NWS))
        screen.preferences.saveActiveTabIndex(2)
        openScreen()
        openSection()
        val before = GlobalAlertCache.readAlertsForLocation(screen.app, duluth).single()
        sync(duluth, before.copy(eventNative = "TORNADO EMERGENCY"))
        aMinutePasses()
        assertInSight("The emergency")
    }

    /** Two messages of the National Weather Service in force can name the same one, and a warning names its watch: it is news. */
    @Test
    fun aWarningThatNamesItsWatchIsNew() {
        sync(duluth, warning("watch", duluth, AlertSeverity.RED, source = AlertSource.NWS, event = "Tornado Watch"))
        screen.preferences.saveActiveTabIndex(2)
        openScreen()
        openSection()
        sync(duluth, warning("warning", duluth, AlertSeverity.RED, follows = "watch", source = AlertSource.NWS).copy(chainKey = "warning"))
        aMinutePasses()
        assertInSight("The warning")
    }

    /** The same warning by its references: the key of its chain went with the cache. */
    @Test
    fun anUpdateAfterTheCacheWasClearedIsNotNew() {
        sync(edmonton, warning("a"))
        openScreen()
        openSection()
        GlobalAlertCache.clearAll(screen.app)
        aMinutePasses()
        assertEquals("Cleared", View.GONE, banner.visibility)
        sync(edmonton, warning("a7", follows = "a"))
        aMinutePasses()
        assertEquals("a7", GlobalAlertCache.readAlertsForLocation(screen.app, edmonton).single().chainKey)
        assertRowAtTop("It names the one that was shown")
    }

    /** An advisory has no notification, and what it becomes has one, also when it is not more serious. */
    @Test
    fun anAdvisoryThatBecomesAnAnnouncedWarningIsNew() {
        fun advisory(id: String) = warning(id, duluth, source = AlertSource.NWS, event = "Small Craft Advisory", isQuiet = true)
        fun ended(id: String) = advisory(id).copy(msgType = "Cancel")
        sync(duluth, advisory("n"))
        screen.preferences.saveActiveTabIndex(2)
        openScreen()
        openSection()
        sync(duluth, advisory("n2").copy(chainKey = "n"), ended("n"))
        aMinutePasses()
        assertRowAtTop("Another advisory of the chain")
        sync(duluth, warning("n3", duluth, source = AlertSource.NWS, event = "Gale Warning").copy(chainKey = "n"), ended("n2"))
        aMinutePasses()
        assertInSight("Announced")
        openSection(InlineSubTab.LUNAR_CALENDAR)
        sync(duluth, advisory("n4").copy(chainKey = "n"), ended("n3"))
        aMinutePasses()
        assertRowAtTop("Quiet again", InlineSubTab.LUNAR_CALENDAR)
    }

    /** What was shown is of the place: the same message on another tab is new there. */
    @Test
    fun theSameWarningAtAnotherPlaceIsNew() {
        sync(edmonton, warning("a"))
        sync(montreal, warning("a", montreal))
        openScreen()
        openSection()
        screen.selectTab(1)
        assertInSight("At Montreal")
    }

    // 3. Shown is what was on the screen

    @Test
    fun aBannerThatWasOnlyDrawnInTheBackgroundIsNewOnReturn() {
        openScreen()
        openSection()
        val position = scroll.scrollY
        screen.controller.pause().stop()
        sync(edmonton, warning("a"))
        screen.main.weatherDisplayManager.updateAlertBanner()
        screen.idle()
        assertEquals("Drawn", View.VISIBLE, banner.visibility)
        assertTrue("Nothing moves in the background", scroll.scrollY >= position)
        screen.controller.start().resume()
        screen.idle()
        assertInSight("On return")
    }

    /** The banner is at the top of the page, but a settings screen covers it; then the phone is turned. */
    @Test
    fun aBannerUnderASettingsScreenHasNotBeenShown() {
        openScreen()
        openSection()
        screen.main.settingsDialogManager.showBehaviourSettingsScreen()
        coverThePage(true)
        sync(edmonton, warning("a"))
        aMinutePasses()
        scroll.scrollTo(0, 900)
        aMinutePasses()
        assertInSight("Still new under the screen")
        screen.main.settingsDialogManager.popTopMenu()
        coverThePage(false)
        openSection(InlineSubTab.LUNAR_CALENDAR)
        aMinutePasses()
        assertTrue("Now it was seen", scroll.scrollY > 0)
    }

    // 4. The finger and the motion

    @Test
    fun underAFingerNothingJumps() {
        openScreen()
        openSection()
        touch(MotionEvent.ACTION_DOWN)
        val position = scroll.scrollY
        sync(edmonton, warning("a"))
        screen.main.weatherDisplayManager.updateAlertBanner()
        screen.idle()
        assertTrue("Under the finger", scroll.scrollY >= position) // the row stays where it is, below the new banner
        touch(MotionEvent.ACTION_UP)
        assertInSight("Lifted")
    }

    /** The finger is lifted from the row of a section, which opens it: the warning comes first, and the section is open below. */
    @Test
    fun aTapUnderWhichAWarningCameDoesNotHideIt() {
        openScreen()
        openSection()
        screen.tap(InlineSubTab.HOURLY) // closed, its row is on the screen
        val row = Rect().also { assertTrue(screen.button(InlineSubTab.HOURLY).getGlobalVisibleRect(it)) }
        touch(MotionEvent.ACTION_DOWN, row.exactCenterX(), row.exactCenterY())
        sync(edmonton, warning("a"))
        screen.main.weatherDisplayManager.updateAlertBanner()
        touch(MotionEvent.ACTION_UP, row.exactCenterX(), row.exactCenterY())
        assertInSight("Lifted")
    }

    /** Android ends a touch so when the notification shade or another view takes it over. */
    @Test
    fun aTouchThatIsTakenOverEndsLikeALift() {
        openScreen()
        openSection()
        touch(MotionEvent.ACTION_DOWN)
        sync(edmonton, warning("a"))
        screen.main.weatherDisplayManager.updateAlertBanner()
        assertTrue(scroll.scrollY > 0)
        touch(MotionEvent.ACTION_CANCEL)
        assertInSight("Taken over")
    }

    @Test
    fun aWarningThatEndedUnderTheFingerMovesNothing() {
        openScreen()
        openSection()
        touch(MotionEvent.ACTION_DOWN)
        sync(edmonton, warning("a"))
        screen.main.weatherDisplayManager.updateAlertBanner()
        screen.preferences.dismissAlert("a", edmonton)
        screen.main.weatherDisplayManager.updateAlertBanner()
        touch(MotionEvent.ACTION_UP)
        assertTrue(scroll.scrollY > 0)
    }

    private fun frames(count: Int = 40): List<Int> = (0 until count).map {
        shadowOf(screen.app.mainLooper).idleFor(Duration.ofMillis(17))
        scroll.scrollY
    }

    private fun startTheWayToTheTop(count: Int = 6): List<Int> {
        openScreen()
        openSection()
        screen.setAnimations(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        ShadowChoreographer.setPaused(true)
        sync(edmonton, warning("a"))
        screen.main.weatherDisplayManager.updateAlertBanner()
        return frames(count)
    }

    @Test
    fun withAnimationsThePageGlides() {
        val positions = startTheWayToTheTop() + frames()
        assertEquals("Only upwards", positions.sortedDescending(), positions)
        assertTrue("In steps: $positions", positions.distinct().size > 5)
        assertInSight("At its end")
    }

    /** The list of the other place is not there yet, so the page gets shorter on the way. */
    @Test
    fun aPageThatGetsShorterDoesNotEndTheGlide() {
        startTheWayToTheTop(count = 3)
        val position = scroll.scrollY
        screen.main.findViewById<View>(R.id.layoutSections).visibility = View.GONE
        frames(1)
        val end = scroll.getChildAt(0).height - (scroll.height - scroll.paddingTop - scroll.paddingBottom)
        assertTrue("The page now ends at $end, above $position", end in 1 until position && scroll.scrollY in 1..end)
        frames()
        assertInSight("At its end")
    }

    @Test
    fun aFingerHoldsTheGlideUntilItIsLifted() {
        startTheWayToTheTop()
        touch(MotionEvent.ACTION_DOWN)
        val position = scroll.scrollY
        assertTrue("On its way: $position", position > 0)
        assertEquals(listOf(position), frames().distinct())
        touch(MotionEvent.ACTION_UP)
        frames()
        assertInSight("Lifted")
    }

    /** The banner has nothing new here, but the user asked for it with the tap. */
    @Test
    fun aFingerHoldsTheWayOfANotificationToo() {
        sync(edmonton, warning("a"))
        openScreen()
        openSection()
        screen.setAnimations(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        ShadowChoreographer.setPaused(true)
        tapTheNotificationOf(edmonton)
        frames(6)
        val position = scroll.scrollY
        assertTrue("On its way: $position", position > 0)
        touch(MotionEvent.ACTION_DOWN)
        assertEquals(1, frames().distinct().size)
        assertTrue("Held", scroll.scrollY > 0)
        touch(MotionEvent.ACTION_UP)
        frames()
        assertInSight("Lifted")
    }

    /** The finger is lifted, but the page is still on its way from the last movement. */
    @Test
    fun aPageThatGoesOnScrollingIsStopped() {
        openScreen()
        openSection()
        // Android asks for the next step when it draws the page; here nothing is drawn
        fun steps() = frames(10).also { repeat(10) { scroll.computeScroll() } }
        val before = scroll.scrollY
        scroll.fling(6000)
        steps()
        assertTrue("$before, ${scroll.scrollY}", scroll.scrollY > before)
        sync(edmonton, warning("a"))
        screen.main.weatherDisplayManager.updateAlertBanner()
        steps()
        assertInSight("At once")
    }

    // 5. After that

    @Test
    fun aSectionThatOpensAfterTheWarningGoesToTheTopAsBefore() {
        openScreen()
        openSection()
        sync(edmonton, warning("a"))
        aMinutePasses()
        assertInSight("New")
        screen.tap(InlineSubTab.HOURLY) // closes it
        openSection(InlineSubTab.LUNAR_CALENDAR)
        val position = scroll.scrollY
        repeat(2) { aMinutePasses() }
        assertStays("He has seen it", position)
    }

    // 6. Nothing to show, and several

    @Test
    fun withoutAWarningOrConsentNothingMoves() {
        sync(montreal, warning("b", montreal))
        screen.preferences.dismissAlert("b", montreal)
        openScreen()
        openSection()
        val position = scroll.scrollY
        aMinutePasses()
        assertStays("No warning", position)
        screen.selectTab(1)
        assertEquals(View.GONE, banner.visibility)
        assertRowAtTop("One that was dismissed")
        screen.preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
        sync(montreal, warning("c", montreal))
        aMinutePasses()
        assertEquals(View.GONE, banner.visibility)
        assertRowAtTop("No consent")
    }

    @Test
    fun aSecondWarningBesideTheFirstIsNewAndADismissedOneLeavesNothingNew() {
        sync(edmonton, warning("a"))
        openScreen()
        openSection()
        sync(edmonton, warning("b", event = "Wind Warning"))
        aMinutePasses()
        assertInSight("Two")
        assertEquals("🚨 2 ACTIVE WEATHER ALERTS", screen.text(R.id.tvAlertHeaderTitle))

        openSection(InlineSubTab.LUNAR_CALENDAR)
        screen.preferences.dismissAlert("a", edmonton)
        aMinutePasses()
        assertFalse("One is left, and it was shown", scroll.scrollY == 0)
    }
}
