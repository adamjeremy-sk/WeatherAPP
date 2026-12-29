// Tests that the main screen is let go after it is closed: one that stays holds all its views, and every turn of the phone adds one.
package com.weatherapp.libre

import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.lang.ref.WeakReference
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClosedScreenIsLetGoTest {

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun closedMainScreen(): WeakReference<MainActivity> {
        val harness = MainScreenHarness()
        harness.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
        harness.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.SEVEN_DAY) // its Moons are still being calculated at the close
        val screen = WeakReference(harness.open())
        harness.close()
        return screen
    }

    @Test
    fun closedMainScreensAreLetGo() {
        val screens = List(4) { closedMainScreen() }
        repeat(20) {
            idle() // What was being calculated when a screen closed still ends on the main thread.
            System.gc()
            if (screens.none { it.get() != null }) return
            Thread.sleep(50)
        }
        assertEquals("Screens held", 0, screens.count { it.get() != null })
    }

    /** The Moons of the 7-day list are calculated beside the main thread; their result must not come to a closed screen. */
    @Test
    fun theMoonsOfTheListAreNotHandedOverAfterItIsStopped() {
        var handedOver = 0
        val dates = List(8) { edmontonZone.today().plusDays(it.toLong()) }
        fun load() = DayMoons { handedOver++ }.apply { load(dates, edmonton, edmontonZone) }

        val going = load()
        idleMainLooperUntil { handedOver == 1 }
        assertEquals("Sanity", dates.size, dates.count { going[it] != null })

        load().stop()
        repeat(40) {
            idle()
            Thread.sleep(5)
        }
        assertEquals(1, handedOver)
    }

    private fun ZoneId.today() = java.time.LocalDate.now(this)
}
