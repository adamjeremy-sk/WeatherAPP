// Measures what opening the app costs the main thread, for a report: runs only when OPENING_COST names a file to write to.
package com.weatherapp.libre

import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OpeningCostTest {

    /** The time from the start of the activity until the main thread has nothing left to do, over a stored fresh forecast. */
    private fun openings(start: InlineSubTab?): List<Double> {
        val screen = MainScreenHarness()
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
        if (start != null) screen.preferences.menu.saveDefaultLaunchSubTab(start)
        val times = (0 until WARM_UP + COUNTED).map { number ->
            if (number > 0) screen.controller.pause().stop().destroy()
            val before = System.nanoTime()
            screen.open()
            val time = (System.nanoTime() - before) / 1e6
            Thread.sleep(PAUSE_MS) // what runs off the main thread ends before the next opening
            screen.idle()
            time
        }
        screen.close()
        return times.drop(WARM_UP).sorted()
    }

    @Test
    fun whatOpeningTheAppCosts() {
        val file = System.getenv("OPENING_COST")?.let(::File)
        assumeTrue("OPENING_COST is not set", file != null)

        val lines = listOf(null, InlineSubTab.CURRENT, InlineSubTab.HOURLY, InlineSubTab.SEVEN_DAY, InlineSubTab.NATURAL_LIGHT).map { start ->
            val times = openings(start)
            "start page %-14s median %6.1f ms, fastest %6.1f, slowest %6.1f of %d".format(
                start ?: "not chosen", times[times.size / 2], times.first(), times.last(), times.size
            )
        }

        file!!.writeText(lines.joinToString("\n", postfix = "\n"))
    }

    private companion object {
        const val WARM_UP = 10
        const val COUNTED = 15
        const val PAUSE_MS = 300L
    }
}
