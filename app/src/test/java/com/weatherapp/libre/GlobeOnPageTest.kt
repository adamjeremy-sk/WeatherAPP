// Tests the globe on the real main page: it has the place and the short name of the tab, and shows the present moment.
package com.weatherapp.libre

import com.weatherapp.libre.globe.EarthPoint
import com.weatherapp.libre.globe.GlobeView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlobeOnPageTest {

    private lateinit var screen: MainScreenHarness

    private val globe: GlobeView get() = screen.main.binding.globe

    @Before
    fun setUp() {
        screen = MainScreenHarness()
        screen.setAnimations(false)
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
    }

    @After
    fun tearDown() = screen.close()

    private fun assertPinned(place: LocationItem) {
        assertEquals(EarthPoint(place.latitude, place.longitude), globe.place)
        assertEquals("The name on the tab", place.name, globe.name)
    }

    private fun assertShowsNow() {
        val behind = System.currentTimeMillis() - globe.epochMillis
        assertTrue("$behind ms", behind in 0..60_000)
    }

    /** The third place has no forecast: its globe is there all the same. */
    @Test
    fun itGoesWithTheTab() {
        screen.open()
        assertPinned(edmonton)
        assertShowsNow()
        screen.selectTab(2)
        screen.awaitFailedLoad()
        assertEquals("Sanity", "——", screen.text(R.id.tvCurrentTemp))
        assertPinned(sydney)
        assertShowsNow()
    }

    /** Also without a forecast, and while an old one is shown. */
    @Test
    fun itFollowsTheClock() {
        for (tab in listOf(0, 2)) {
            screen.open()
            screen.selectTab(tab)
            screen.holdTheClock()
            val later = Instant.now().plusSeconds(600)
            screen.main.weatherDisplayManager.followTheClock(later)
            assertEquals(later.toEpochMilli(), globe.epochMillis)
            screen.controller.stop().destroy()
        }
        screen.open()
    }
}
