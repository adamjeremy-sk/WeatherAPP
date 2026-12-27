// Tests that the app loads again when it comes to the front with an old forecast, and never shows an old one as today's (audit M2).
package com.weatherapp.libre

import android.view.View
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.job
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ForecastAgeOnScreenTest {

    private lateinit var screen: MainScreenHarness

    @Before
    fun setUp() {
        screen = MainScreenHarness()
        ShadowSettings.set24HourTimeFormat(true)
    }

    @After
    fun tearDown() = screen.close()

    private fun oldHeader(moment: Instant): String =
        "Forecast from " + moment.atZone(edmontonZone).format(DateTimeFormatter.ofPattern("EEE, MMM d • h:mm a", Locale.US))

    /** The header of the present weather: a date, the time it is, "Local Time". */
    private fun showsThePresent(): Boolean = screen.text(R.id.tvSelectedDateHeader).endsWith(" • Local Time")

    /** The app was opened with a fresh forecast, went to the back, and [minutes] went by. */
    private fun openThenAge(minutes: Long, isYesterdays: Boolean = false): Instant {
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(if (isYesterdays) minutes else 0), 5.5)
        // Opened yesterday: the forecast on the screen is a file of yesterday, taken as valid.
        if (isYesterdays) screen.preferences.saveCacheTtlMinutes(Int.MAX_VALUE)
        screen.open()
        screen.await("the end of a load") { screen.main.binding.pbLoading.visibility == View.GONE }
        screen.preferences.saveCacheTtlMinutes(60)
        val fetched = minutesAgo(minutes)
        screen.main.weatherDisplayManager.currentResponse!!.fetchedAtEpochMillis = fetched.toEpochMilli()
        assertEquals("5.5°C", screen.text(R.id.tvCurrentTemp))
        screen.network.hosts.clear()
        return fetched
    }

    @Test
    fun aForecastOlderThanTheCacheTimeIsLoadedAgain() {
        openThenAge(61)
        screen.toTheBackAndToTheFront()
        screen.await("a request") { screen.network.forecastRequests > 0 }
    }

    @Test
    fun aFreshForecastIsNotLoadedAgain() {
        openThenAge(0)
        screen.toTheBackAndToTheFront()
        assertEquals(0, screen.network.forecastRequests)
        assertEquals(View.GONE, screen.main.binding.layoutError.visibility)
    }

    @Test
    fun withCachingOffTheLimitIsAnHour() {
        openThenAge(59)
        screen.preferences.saveCacheTtlEnabled(false)
        screen.preferences.saveCacheTtlMinutes(30)
        val sameHour = Instant.now().minusSeconds(59 * 60).atZone(edmontonZone).toLocalDate() == Instant.now().atZone(edmontonZone).toLocalDate()
        screen.toTheBackAndToTheFront()
        if (sameHour) assertEquals(0, screen.network.forecastRequests)

        screen.main.weatherDisplayManager.currentResponse!!.fetchedAtEpochMillis = minutesAgo(61).toEpochMilli()
        screen.toTheBackAndToTheFront()
        screen.await("a request") { screen.network.forecastRequests > 0 }
    }

    @Test
    fun withoutANetworkYesterdaysForecastKeepsItsOwnDate() {
        ShadowSettings.set24HourTimeFormat(false)
        val fetched = openThenAge(24 * 60, isYesterdays = true)
        screen.preferences.saveCacheTtlMinutes(360)

        screen.toTheBackAndToTheFront()
        screen.awaitFailedLoad()

        assertEquals("The old one stays", "5.5°C", screen.text(R.id.tvCurrentTemp))
        assertEquals("20°C", screen.text(R.id.tvDailyHigh))
        assertEquals(oldHeader(fetched), screen.text(R.id.tvSelectedDateHeader))
        // Its second day is the day it is now.
        val days = screen.rowsOf(R.id.rvForecast)
        assertEquals(7, days.size)
        val today = Instant.now().atZone(edmontonZone).format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US))
        assertTrue("${days[0]}", "Today" in days[0] && today in days[0] && "21°C" in days[0])
        assertEquals(1, days.count { "Today" in it })
    }

    private fun openOffline(minutes: Long): Instant {
        val fetched = minutesAgo(minutes)
        screen.preferences.storeForecast(edmonton, edmontonZone, fetched, 5.5)
        screen.open()
        screen.awaitFailedLoad()
        return fetched
    }

    @Test
    fun anOldForecastSaysWhenItIsFrom() {
        ShadowSettings.set24HourTimeFormat(false)
        assertEquals(oldHeader(openOffline(3 * 60)), screen.text(R.id.tvSelectedDateHeader))
    }

    @Test
    @Config(qualifiers = "fr")
    fun anOldForecastSaysWhenItIsFromInFrench() {
        val fetched = openOffline(3 * 60)
        val time = fetched.atZone(edmontonZone).format(DateTimeFormatter.ofPattern("EEE d MMM • HH:mm", Locale.FRENCH))
        assertEquals("Prévisions de $time", screen.text(R.id.tvSelectedDateHeader))
    }

    /** The user keeps forecasts for six hours and pulls down after three: that there is nothing newer has just been seen. */
    @Test
    fun afterAPullWithoutANetworkAForecastWithinTheCacheTimeSaysSoToo() {
        ShadowSettings.set24HourTimeFormat(false)
        openThenAge(3 * 60)
        screen.preferences.saveCacheTtlMinutes(100_000)

        screen.main.weatherDisplayManager.loadWeather(forceRefresh = true)
        screen.awaitFailedLoad()

        val fetched = screen.main.weatherDisplayManager.currentResponse!!.fetchedAt
        assertEquals(oldHeader(fetched), screen.text(R.id.tvSelectedDateHeader))
        screen.toTheBackAndToTheFront()
        assertEquals("and goes on saying so", oldHeader(fetched), screen.text(R.id.tvSelectedDateHeader))
    }

    /** The user keeps forecasts for half an hour only: too old to be the present one, but not an hour old. */
    @Test
    fun aForecastOfTheLastHourPastTheCacheTimeKeepsItsDateAndTime() {
        screen.preferences.saveCacheTtlMinutes(30)
        val fetched = openOffline(45)
        val time = fetched.atZone(edmontonZone).format(DateTimeFormatter.ofPattern("EEE, MMM d • HH:mm", Locale.US)).uppercase(Locale.US)
        assertEquals("$time • Local Time", screen.text(R.id.tvSelectedDateHeader))
    }

    @Test
    fun afterAPullWithoutANetworkAForecastOfTheLastHourStaysThePresentOne() {
        openThenAge(0)
        screen.main.weatherDisplayManager.loadWeather(forceRefresh = true)
        screen.awaitFailedLoad()
        assertTrue(screen.text(R.id.tvSelectedDateHeader), showsThePresent())
    }

    /** At midnight there the date changes, although by the cache time the forecast would do for longer. */
    @Test
    fun aForecastOfYesterdayIsLoadedAgainEvenWithinTheCacheTime() {
        openThenAge(24 * 60, isYesterdays = true)
        screen.preferences.saveCacheTtlMinutes(100_000)

        screen.toTheBackAndToTheFront()

        screen.await("a request") { screen.network.forecastRequests > 0 }
    }

    // With the app in front, where only the clock runs

    private fun aMinutePasses() = shadowOf(screen.app.mainLooper).idleFor(Duration.ofMinutes(1))

    @Test
    fun aForecastThatGetsOldInFrontOfTheUserIsLoadedAgainOnce() {
        openThenAge(61)

        aMinutePasses()
        screen.await("a request") { screen.network.forecastRequests > 0 }
        screen.awaitFailedLoad()

        aMinutePasses()
        assertEquals("Without a network one try is enough", 1, screen.network.forecastRequests)
    }

    @Test
    fun aNewDayBeginsInFrontOfTheUser() {
        openOffline(3 * 60)
        val today = Instant.now()
        fun dayOf(moment: Instant) = moment.atZone(edmontonZone).format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US))
        val before = screen.rowsOf(R.id.rvForecast)
        assertTrue("${before[0]}", "Today" in before[0] && dayOf(today) in before[0])

        val tomorrow = today.atZone(edmontonZone).plusDays(1).toInstant() // a day can have 23 or 25 hours
        screen.main.weatherDisplayManager.followTheClock(tomorrow)
        screen.idle()

        val after = screen.rowsOf(R.id.rvForecast)
        assertTrue("${after[0]}", "Today" in after[0] && dayOf(tomorrow) in after[0])
        assertEquals(before.size - 1, after.size)
    }

    /** A second load would not show in the requests: the repository joins one that is the same as a running one. */
    @Test
    fun aLoadThatIsUnderWayIsLeftAloneOnReturn() {
        screen.network.gate = CountDownLatch(1)
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(3 * 60), 5.5)
        screen.open()
        screen.await("a request") { screen.network.forecastRequests > 0 }
        val underWay = screen.main.lifecycleScope.coroutineContext.job.children.toList()
        assertTrue(underWay.isNotEmpty())

        screen.toTheBackAndToTheFront()

        assertEquals("cancelled", 0, underWay.count { it.isCancelled })
    }

    /** It is shown as the forecast of its first day, without a time. */
    @Test
    fun aForecastThatDoesNotSayWhenItIsFromNamesNoTime() {
        val fetched = minutesAgo(3 * 60)
        val json = forecastJson(edmontonZone, fetched, 5.5).replace(""""fetched_at_epoch_millis":${fetched.toEpochMilli()},""", "")
        screen.preferences.storeForecastFile(edmonton, json, fetchedMillis = 0)
        screen.open()
        screen.awaitFailedLoad()

        val date = fetched.atZone(edmontonZone).format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)).uppercase(Locale.US)
        assertEquals(date, screen.text(R.id.tvSelectedDateHeader))
    }

    @Test
    fun aFailedFirstLoadIsTriedAgain() {
        screen.open()
        screen.awaitFailedLoad()
        screen.network.hosts.clear()

        screen.toTheBackAndToTheFront()

        screen.await("a request") { screen.network.forecastRequests > 0 }
    }
}
