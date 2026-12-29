// Tests who stands in for whom while readings are late, and what happens when they come after all (R9.2, parts A, C and D), in virtual time.
package com.weatherapp.libre.charts

import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.charts.screen.HoursTable
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupTest {

    private val app = RuntimeEnvironment.getApplication()
    private val services = FakeServices()
    private val charts = services.repository(app)
    private val today = LocalDate.of(2026, 12, 27)

    /** Midnight of the 27th: the real-time service has no message of it, the airport service has one. */
    private val midnight = Instant.parse("2026-12-27T06:00:00Z")

    /** What the hours were at each moment at which they were told, in milliseconds. */
    private fun hoursOf(place: ChartPlace): List<Pair<Long, ChartPart<PastHours>>> {
        val told = mutableListOf<Pair<Long, ChartPart<PastHours>>>()
        services.run { charts.pastHours(place).collect { told += services.time.elapsedMillis to it } }
        return told
    }

    private fun List<Pair<Long, ChartPart<PastHours>>>.at(millis: Long): PastHours = last { it.first <= millis }.second.valueOrNull()!!

    private fun takes(eccc: Long, airports: Long) {
        services.takes = { if ("aviationweather" in it) airports else eccc }
    }

    private fun airportFile(id: String) = ChartStore(app).files().single { it.name.endsWith("airport-$id") }.readText()

    @Test
    fun a2TheAirportServiceIsAskedAfterThreeSecondsAndNotBefore() {
        takes(eccc = 2900, airports = 100)
        hoursOf(regina)
        assertEquals("Only for the midnight that is missing", 1, services.askedFor("aviationweather"))
        assertEquals("After all is there", 2900L, services.sentAt[services.asked.indexOfFirst { "aviationweather" in it }])
        app.cacheDir.deleteRecursively()
        takes(eccc = 3100, airports = 100)
        val start = services.time.elapsedMillis
        hoursOf(regina)
        // The eight days, three at a time, all at once
        assertEquals(1 + 3, services.askedFor("ids=CYQR"))
        val sent = services.asked.indices.filter { "ids=CYQR" in services.asked[it] }.drop(1).map { services.sentAt[it] - start }
        assertTrue("$sent", sent.all { it in 3000L..3100L })
    }

    /** Environment Canada has no midnight of today: the airport service fills it when all is drawn, and nobody waits for that. */
    @Test
    fun theMissingMidnightIsFilledAfterwards() {
        takes(eccc = 200, airports = 9000)
        val told = hoursOf(regina)
        val drawn = told.first { it.second is ChartPart.Loaded }
        assertEquals(200L, drawn.first)
        assertEquals(184, drawn.second.valueOrNull()!!.hours.size)
        val filled = told.last().second as ChartPart.Loaded
        assertFalse(filled.isIncomplete)
        assertEquals(185, filled.value.hours.size)
        assertEquals("That hour alone", setOf(midnight), filled.value.fromAirports)
        assertEquals(1, services.askedFor("aviationweather"))
    }

    @Test
    fun aMidnightThatNobodyHasIsNoFailure() {
        services.broken["aviationweather"] = 503
        val end = hoursOf(regina).last().second as ChartPart.Loaded
        assertFalse(end.isIncomplete)
        assertEquals(184, end.value.hours.size)
        assertFalse(midnight in end.value.hours.map { it.time })
    }

    /** D1: the backup comes at 4 s and Environment Canada at 10 s: it takes the hours that it has, and only those. */
    @Test
    fun d1TheBetterAnswerReplacesTheBackupForItsHours() {
        takes(eccc = 10_000, airports = 1000)
        val told = hoursOf(regina)
        val before = told.at(5000)
        assertEquals(185, before.hours.size)
        assertEquals(185, before.fromAirports.size)
        val after = told.last().second as ChartPart.Loaded
        assertFalse(after.isIncomplete)
        assertEquals(185, after.value.hours.size)
        assertEquals("The hour that the better one lacks stays", setOf(midnight), after.value.fromAirports)
        assertTrue(after.value.hours.filter { it.time != midnight }.none { it.isWholeDegrees })
        assertEquals(emptyList<String>(), services.cancelled)
    }

    /** D1, D2, D3: the backup comes after it: nothing changes on the screen, nothing was cancelled, and it is stored. */
    @Test
    fun d2ABackupThatComesTooLateIsStoredAndIgnored() {
        takes(eccc = 5000, airports = 4000)
        val told = hoursOf(regina)
        val after = told.at(5000)
        assertEquals(emptySet<Instant>(), after.fromAirports)
        assertEquals(after, told.last().second.valueOrNull())
        assertTrue(told.last().second is ChartPart.Loaded)
        assertEquals(emptyList<String>(), services.cancelled)
        assertTrue("H\t2026-12-27\t${midnight.epochSecond}" in airportFile("CYQR"))
    }

    @Test
    fun d1BothAtOnceIsTheBetterOne() {
        services.takes = { if ("aviationweather" in it) 2000 else 5050 }
        val last = hoursOf(regina).last().second as ChartPart.Loaded
        assertTrue("${last.value.fromAirports}", last.value.fromAirports.size <= 1)
        assertTrue(last.value.hours.size >= 184)
    }

    /** B2: a failure after a second calls the backup then, and the request is sent again at 3 s. */
    @Test
    fun b2AFailureCallsTheBackupAtOnce() {
        takes(eccc = 1000, airports = 500)
        services.broken["weather.gc.ca"] = 500
        val told = hoursOf(regina)
        assertEquals(185, told.at(1600).fromAirports.size)
        val sent = services.asked.indices.filter { "climate-hourly" in services.asked[it] }.map { services.sentAt[it] }
        assertEquals(listOf(0L, 3000L), sent)
        assertTrue((told.last().second as ChartPart.Loaded).isIncomplete)
    }

    /** C: while the airport service has nothing either, the days are missing, and the model stands in for them; never as measured. */
    @Test
    fun cTheModelStandsInForWhatIsMissingAndIsNamedAsThat() {
        services.takes = { url -> if ("ids=EDDB" in url && "date=" !in url) 8000 else 100 }
        val told = hoursOf(berlin)
        assertEquals("Nothing stands in before 3 s", emptySet<LocalDate>(), told.at(2900).missing)
        val late = told.at(3500)
        assertEquals(setOf(today.minusDays(1), today), late.missing)
        val series = services.run { charts.model(berlin, ForecastModel.GEM).value() }
        val table = HoursTable.of(berlin, services.now, ChartPart.Coming(late), null, series)
        val hour = table.hours.first { table.dateOf(it) == today.minusDays(1) }
        assertTrue(hour.happened!!.temperature != null && !hour.isMeasured)
        val measured = table.hours.first()
        assertTrue("The 25th was answered", measured.isMeasured && measured.happened!!.isWholeDegrees)
        assertEquals(emptySet<LocalDate>(), told.last().second.valueOrNull()!!.missing)
    }

    /** C2 and D3: without readings there is no score, though the model's past is on the phone, and nothing of it is stored as measured. */
    @Test
    fun c2AModelIsNeverHeldAgainstItself() {
        services.broken["aviationweather"] = 503
        services.run { charts.model(berlin, ForecastModel.GEM).value() }
        assertEquals(ChartPart.Failed, services.run { charts.scores(berlin).end() })
        assertEquals(ChartPart.Failed, hoursOf(berlin).last().second)
        assertTrue(ChartStore(app).files().filter { "airport" in it.name }.none { "H\t" in it.readText() })
    }

    /** B4: a refusal is final at once; the hours of the other service stand. */
    @Test
    fun b4ARefusedRequestIsNotSentAgain() {
        services.broken["climate-hourly"] = 404
        val last = hoursOf(regina).last().second as ChartPart.Loaded
        assertEquals(1, services.askedFor("climate-hourly"))
        assertTrue(last.isIncomplete && last.value.hours.size > 180)
    }

    /** D3: whoever leaves after 2 s keeps what came in the first, and the rest is asked for again. */
    @Test
    fun d3LeavingInTheMiddleKeepsWhatHasCome() {
        services.takes = { url -> if ("ids=EDDB" in url && "date=" in url) 1000 else 5000 }
        services.run {
            val open = launch { charts.pastHours(berlin).collect { } }
            kotlinx.coroutines.delay(2000)
            open.cancel()
            open.join()
        }
        assertEquals("What was on its way is ended", 1, services.cancelled.size)
        assertTrue("P\t2026-12-25" in airportFile("EDDB") && "P\t2026-12-26" !in airportFile("EDDB"))
        services.asked.clear()
        services.takes = { 0 }
        hoursOf(berlin)
        assertEquals(1, services.asked.size)
    }

    /** A second visit with nothing new to ask makes no request, and what a backup had left is there. */
    @Test
    fun whatIsStoredIsDrawnFirst() {
        takes(eccc = 10_000, airports = 1000)
        hoursOf(regina)
        services.asked.clear()
        services.now += java.time.Duration.ofMinutes(5)
        val again = hoursOf(regina)
        assertEquals(1, again.size)
        assertEquals(185, again.single().second.valueOrNull()!!.hours.size)
        assertEquals(emptyList<String>(), services.asked)
    }

    /** The hours and the scores want the same days at the same time: they are asked for once. */
    @Test
    fun twoPartsShareARequest() {
        services.takes = { 1000 }
        services.run {
            launch { charts.pastHours(berlin).end() }
            launch { charts.scores(berlin).end() }
        }
        val asked = services.asked.filter { "ids=EDDB" in it }
        // Eight days of the first, and the older seven of the two weeks that the service keeps
        assertEquals("$asked", asked.distinct().size, asked.size)
        assertEquals(3 + 3, asked.size)
    }
}
