// Tests the bar of the charts without a screen (R9.2, part E): its steps in every order, and the countdown to the 30-year averages.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.Expected
import com.weatherapp.libre.charts.FakeServices
import com.weatherapp.libre.charts.ModelSeries
import com.weatherapp.libre.charts.NEVER
import com.weatherapp.libre.charts.VirtualTime
import com.weatherapp.libre.charts.berlin
import com.weatherapp.libre.charts.bismarck
import com.weatherapp.libre.charts.recordedAt
import com.weatherapp.libre.charts.regina
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.random.Random

private val HOURS = setOf<Any>(Part.SERIES, Part.HOURS, Part.BEFORE)
private val DAYS = setOf<Any>(Part.SERIES, Part.HOURS, Part.DAYS, Part.RECORDS, Part.RANGE)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LoadingStepsTest {

    private val app = RuntimeEnvironment.getApplication()

    /** A screen without its views: what its bar would have shown at each change, with the moment in milliseconds. */
    private inner class Visit(place: ChartPlace, val services: FakeServices = FakeServices()) {
        private val time = services.time as VirtualTime
        private val scope = CoroutineScope(time + SupervisorJob())
        private val progress = LoadingProgress(app)
        private val inHand = ChartPart.Stored(ModelSeries(ForecastModel.GEM, emptyList(), emptyList()), recordedAt)
        var view = HOURS
        val shown = mutableListOf<Pair<Long, BarState?>>()
        val views = mutableListOf<Set<Any>>()
        val loader: ChartsLoader = ChartsLoader(scope, services.repository(app), place, ForecastModel.GEM, inHand, {}, { look() })

        fun look(): BarState? = progress.state(view, loader.progress(view), loader.averages.takeIf { Part.RANGE in view }, services.now).also {
            shown += time.elapsedMillis to it
            views += view
        }

        fun open(new: Set<Any>) {
            view = new
            scope.launch {
                loader.need(new, setOf(Part.RANGE))
                look()
            }
        }

        fun goTo(millis: Long) = time.goTo(millis)
        fun leave() = scope.cancel()
        val counts get() = shown.mapNotNull { it.second }.filterNot { it.isCountdown }.map { it.words }.distinct()
    }

    /** E1, E2: all steps before the first answer, also those in the line for Open-Meteo; and no bar when the last is done. */
    @Test
    fun allStepsAreKnownBeforeTheFirstAnswer() {
        for ((place, steps) in listOf(regina to 4, bismarck to 5, berlin to 5)) {
            app.cacheDir.deleteRecursively()
            val visit = Visit(place, FakeServices().apply { takes = { 1000 } })
            visit.open(HOURS)
            visit.goTo(0)
            assertEquals("0 of $steps", visit.look()?.words)
            visit.goTo(20_000)
            assertEquals((0 until steps).map { "$it of $steps" }, visit.counts.sorted().filter { it != "$steps of $steps" })
            assertNull(visit.look())
            visit.leave()
        }
    }

    /** E3: by chance, many times: with failures, late answers and a change of the view it never goes back, and it ends. */
    @Test
    fun theBarNeverGoesBack() {
        val chance = Random(92)
        repeat(60) { round ->
            app.cacheDir.deleteRecursively()
            val services = FakeServices()
            services.takes = { if (chance.nextInt(10) == 0) NEVER else chance.nextLong(0, 9000) }
            if (round % 4 == 0) services.broken[listOf("climate-daily", "swob", "aviationweather", "previous")[round / 4 % 4]] = 503
            val visit = Visit(listOf(regina, bismarck, berlin)[round % 3], services)
            visit.open(HOURS)
            visit.goTo(chance.nextLong(0, 6000))
            if (round % 2 == 0) visit.open(DAYS)
            visit.goTo(600_000)
            // Within a view; another view, and the countdown after the requests, begin where they are
            var before: BarState? = null
            for ((i, bar) in visit.shown.map { it.second }.withIndex()) {
                val isNew = before == null || bar == null || before.isCountdown != bar.isCountdown || visit.views[i] != visit.views[i - 1]
                if (!isNew) assertTrue("$round: ${before!!.words}, ${bar!!.words}", bar.share >= before.share)
                before = bar
            }
            assertNull("$round", visit.look())
            visit.leave()
        }
    }

    /** E3: 3 of 5 are done when two more come: it stays where it is until it is beyond that. */
    @Test
    fun aStepThatIsAddedDoesNotMoveItBack() {
        val progress = LoadingProgress(app)
        fun share(done: Int, total: Int) = progress.state("view", StepCount(done, total), null, recordedAt)!!.share
        assertEquals(0.6f, share(3, 5), 1e-6f)
        assertEquals(0.6f, share(3, 7), 1e-6f)
        assertEquals(0.6f, share(4, 7), 1e-6f)
        assertEquals(5 / 7f, share(5, 7), 1e-6f)
        assertEquals(1f, share(7, 7), 1e-6f)
        assertNull(progress.state("view", null, null, recordedAt))
        assertEquals("Another loading begins anew", 0f, share(0, 2), 0f)
    }

    /** E2: a backup, a second try and the next station move nothing. The first request ends at 42 s, and with it the bar. */
    @Test
    fun aSecondTryAndABackupAreNoSteps() {
        val services = FakeServices()
        services.takes = { if ("climate-hourly" in it) NEVER else 100 }
        val visit = Visit(regina, services)
        visit.open(HOURS)
        visit.goTo(41_900)
        assertEquals("3 of 4", visit.look()?.words)
        assertTrue(services.askedFor("aviationweather") > 0 && services.askedFor("climate-hourly") == 2)
        visit.goTo(42_100)
        assertNull(visit.look())
        visit.leave()
    }

    /** E1: a second visit within the hour asks for nothing. */
    @Test
    fun whenEverythingIsStoredThereIsNoBar() {
        val services = FakeServices()
        val first = Visit(regina, services)
        first.open(HOURS)
        first.goTo(300_000)
        first.leave()
        val second = Visit(regina, services)
        second.open(HOURS)
        second.goTo(301_000)
        assertEquals(emptyList<String>(), second.counts)
        assertNull(second.look())
        second.leave()
    }

    /** A5, E4: from Hours on the averages are on their way, after the other requests to Open-Meteo; the days count their time down. */
    @Test
    fun theCountdownTellsTheTimeOfThreePieces() {
        val services = FakeServices()
        services.takes = { 1000 }
        val visit = Visit(regina, services)
        visit.open(HOURS)
        visit.goTo(30_000)
        assertNull("The hours do not show them", visit.look())
        val pieces = { services.asked.indices.filter { "archive-api" in services.asked[it] }.map { services.sentAt[it] } }
        // The forecast and that of the day before take a second each
        assertEquals(listOf(2000L), pieces())
        visit.open(DAYS)
        visit.goTo(42_000)
        // Asked for at 2, 72 and 142 s: 100 s are left
        assertEquals("30-year average: 1 min 40 s left", visit.look()?.words)
        visit.goTo(82_500)
        assertEquals("30-year average: 1 min 0 s left", visit.look()?.words)
        visit.goTo(141_500)
        assertEquals("30-year average: 1 s left", visit.look()?.words)
        val shares = visit.shown.mapNotNull { it.second }.filter { it.isCountdown }.map { it.share }
        assertEquals(shares.sorted(), shares)
        visit.goTo(142_100)
        assertEquals("30-year average: almost there", visit.look()?.words)
        visit.goTo(150_000)
        assertEquals(listOf(2000L, 72_000L, 142_000L), pieces())
        assertNull(visit.look())
        assertTrue(visit.loader.parts.range is ChartPart.Loaded)
        visit.leave()
    }

    /** E4: broken off after the first or the second piece; what is left and the pause count from what was really asked. */
    @Test
    fun afterABreakTheCountdownIsOfWhatIsLeft() {
        val services = FakeServices()
        services.takes = { 0 }
        fun expected(visit: Visit) = visit.loader.averages!!.let { Duration.between(services.now, it.at).seconds }
        val first = Visit(berlin, services)
        first.open(DAYS)
        first.goTo(10_000)
        assertEquals("Asked at 0, 70 and 140 s", 130L, expected(first))
        first.leave()
        first.goTo(30_000)
        val second = Visit(berlin, services)
        second.open(DAYS)
        second.goTo(30_000)
        assertEquals("Two pieces: 40 s, and 70 s", 110L, expected(second))
        second.goTo(75_000)
        second.leave()
        second.goTo(400_000)
        services.takes = { if ("archive-api" in it) 5000 else 0 }
        val third = Visit(berlin, services)
        third.open(DAYS)
        third.goTo(402_000)
        assertEquals("One piece, at once: no wrong zero", "30-year average: almost there", third.look()?.words)
        third.goTo(410_000)
        assertNull(third.look())
        assertEquals(3, services.askedFor("archive-api"))
        third.leave()
    }

    /** E4: never negative, never "0 s". */
    @Test
    fun theWordsOfTheTimeAreNeverWrong() {
        fun words(left: Long) = LoadingProgress(app).state("days", null, Expected(recordedAt.minusSeconds(140), recordedAt.plusMillis(left)), recordedAt)!!.words
        assertEquals("30-year average: 1 min 40 s left", words(100_000))
        assertEquals("30-year average: 1 s left", words(1))
        for (left in listOf(0L, -1L, -90_000L)) assertEquals("30-year average: almost there", words(left))
    }

    /** "Try again" ends what is still out and asks for what is missing, but not for what has come. */
    @Test
    fun tryAgainAsksForWhatIsMissing() {
        val services = FakeServices()
        services.takes = { if ("ids=EDDB" in it && "date=" !in it) NEVER else 0 }
        services.broken["previous"] = 404
        val visit = Visit(berlin, services)
        visit.open(HOURS)
        visit.goTo(5000)
        val asked = services.asked.size
        services.broken.clear()
        services.takes = { 1000 }
        visit.loader.tryAgain()
        visit.goTo(5500)
        assertEquals("0 of 2", visit.look()?.words)
        assertEquals("What stands in goes on to do so", 2, (visit.loader.parts.hours as ChartPart.Coming).value!!.missing.size)
        assertEquals(1, services.cancelled.size)
        visit.goTo(9000)
        assertEquals(asked + 2, services.asked.count { "archive-api" !in it } + services.asked.take(asked).count { "archive-api" in it })
        assertTrue(visit.loader.parts.hours is ChartPart.Loaded && visit.loader.parts.before is ChartPart.Loaded)
        visit.leave()
    }
}
