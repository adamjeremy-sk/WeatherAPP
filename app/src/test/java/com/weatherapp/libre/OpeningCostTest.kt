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

    private lateinit var screen: MainScreenHarness
    private var isOpen = false

    private fun millis(work: () -> Unit): Double {
        val before = System.nanoTime()
        work()
        return (System.nanoTime() - before) / 1e6
    }

    /** The work of the main thread from the start of the activity over a stored fresh forecast, with what comes back from other threads. */
    private fun opening(start: InlineSubTab): Double {
        if (isOpen) screen.controller.pause().stop().destroy()
        isOpen = true
        screen.preferences.menu.saveDefaultLaunchSubTab(start)
        val opening = millis { screen.open() }
        Thread.sleep(PAUSE_MS)
        return opening + millis { screen.idle() }
    }

    private fun List<Double>.median(): Double = sorted()[size / 2]

    @Test
    fun whatOpeningTheAppCosts() {
        val file = System.getenv("OPENING_COST")?.let(::File)
        assumeTrue("OPENING_COST is not set", file != null)
        screen = MainScreenHarness()
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)

        // One warm-up for all, then the start pages in turn, so that a slow moment of the computer meets them all
        repeat(WARM_UP) { STARTS.forEach { opening(it) } }
        val times = STARTS.associateWith { mutableListOf<Double>() }
        repeat(COUNTED) { for (start in STARTS) times.getValue(start).add(opening(start)) }
        val lines = times.map { (start, of) -> "start page %-14s median %6.1f ms, fastest %6.1f of %d".format(start, of.median(), of.min(), of.size) }

        val response = screen.main.weatherDisplayManager.currentResponse!!
        val days = screen.main.repository.processDailyForecast(response, edmonton.latitude, edmonton.longitude, "EEE")
        val list = List(COUNTED) {
            millis { screen.main.repository.processDailyForecast(response, edmonton.latitude, edmonton.longitude, "EEE") }
        }.median()
        val moons = List(COUNTED) {
            var isDone = false
            millis {
                DayMoons { isDone = true }.load(days.map { it.dateString }.map(java.time.LocalDate::parse), edmonton, edmontonZone)
                while (!isDone) screen.idle()
            }
        }.median()
        file!!.writeText((lines + "the 7-day list %.1f ms on the main thread, its moons %.1f ms beside it".format(list, moons)).joinToString("\n", postfix = "\n"))
        screen.close()
    }

    private companion object {
        val STARTS = listOf(InlineSubTab.CURRENT, InlineSubTab.HOURLY, InlineSubTab.SEVEN_DAY, InlineSubTab.NATURAL_LIGHT, InlineSubTab.DARK_SKY)
        const val WARM_UP = 25
        const val COUNTED = 40
        const val PAUSE_MS = 250L
    }
}
