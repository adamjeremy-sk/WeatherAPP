// Tests the clock of the requests (R9.2, part B) in virtual time: when a backup is called, when a try is given up, and whether there is another.
package com.weatherapp.libre.charts

import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.alerts.HttpStatusException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WaitingTest {

    /** What became of a request: when each try went out, when it was late, and when and how it ended, in milliseconds. */
    private class Course(val tries: List<Long>, val lateAt: List<Long>, val end: Long, val result: String)

    /** Each try takes so long and ends with a status, 0 for no network; the last one counts for all that follow. */
    private fun ask(vararg answers: Pair<Long, Int>, patience: Patience = Patience.EVERYDAY): Course {
        val time = VirtualTime()
        val tries = mutableListOf<Long>()
        val late = mutableListOf<Long>()
        val result = time.run {
            try {
                patiently(patience, onLate = { late += time.elapsedMillis }) {
                    val (takes, status) = answers.getOrElse(tries.size) { answers.last() }
                    tries += time.elapsedMillis
                    delay(takes)
                    if (status == 0) throw IOException("no network")
                    if (status != 200) throw HttpStatusException(status)
                    "answered"
                }
            } catch (e: IOException) {
                "failed"
            }
        }
        return Course(tries, late, time.elapsedMillis, result)
    }

    private fun check(course: Course, tries: List<Long>, lateAt: List<Long>, end: Long, result: String) {
        assertEquals(result, course.result)
        assertEquals("tries", tries, course.tries)
        assertEquals("late", lateAt, course.lateAt)
        assertEquals("end", end, course.end)
    }

    @Test
    fun b2ABackupIsCalledAfterThreeSeconds() {
        check(ask(2900L to 200), listOf(0), emptyList(), 2900, "answered")
        check(ask(3100L to 200), listOf(0), listOf(3000), 3100, "answered")
    }

    @Test
    fun b2AFailureBeforeThatCallsItAtOnceAndOnlyOnce() =
        check(ask(1000L to 500, 5000L to 200), listOf(0, 3000), listOf(1000), 8000, "answered")

    @Test
    fun b3ATryIsGivenUpAfterTwentySecondsAndSentOnceMoreTwoLater() {
        check(ask(19_900L to 200), listOf(0), listOf(3000), 19_900, "answered")
        check(ask(20_100L to 200, 500L to 200), listOf(0, 22_000), listOf(3000), 22_500, "answered")
        check(ask(NEVER to 200), listOf(0, 22_000), listOf(3000), 42_000, "failed")
    }

    @Test
    fun b3AStatus504AfterTwentySecondsHasASecondTry() =
        check(ask(19_999L to 504, 400L to 200), listOf(0, 21_999), listOf(3000), 22_399, "answered")

    @Test
    fun b4ARefusalIsNotAskedAgainButATimeoutOfTheServiceIs() {
        for (status in listOf(404, 429, 400)) check(ask(400L to status), listOf(0), listOf(400), 400, "failed")
        check(ask(400L to 408, 100L to 200), listOf(0, 2400), listOf(400), 2500, "answered")
    }

    @Test
    fun b3TheArchiveHasAMinuteAndNoSecondTry() {
        check(ask(59_900L to 200, patience = Patience.ARCHIVE), listOf(0), listOf(3000), 59_900, "answered")
        check(ask(NEVER to 200, patience = Patience.ARCHIVE), listOf(0), listOf(3000), 60_000, "failed")
    }

    /** A1: each takes 15 s, so the third is sent after 30 s, and is not given up for that. */
    @Test
    fun a1TheClockDoesNotRunInTheLineForOpenMeteo() {
        val services = FakeServices()
        services.takes = { 15_000 }
        val charts = services.repository(RuntimeEnvironment.getApplication())
        val parts = mutableListOf<ChartPart<*>>()
        services.run {
            for (model in listOf(ForecastModel.GEM, ForecastModel.GFS, ForecastModel.ECMWF)) launch { parts += charts.forecastBefore(regina, model).end() }
        }
        assertEquals(listOf(0L, 15_000L, 30_000L), services.sentAt)
        assertTrue(parts.size == 3 && parts.all { it is ChartPart.Loaded })
    }

    /** B5: after 42 s what was stored stays, with its age. */
    @Test
    fun b5WhatFailedHasWhatWasStored() {
        val services = FakeServices()
        val charts = services.repository(RuntimeEnvironment.getApplication())
        services.run { charts.model(regina, ForecastModel.GEM).value() }
        services.now += java.time.Duration.ofHours(2)
        services.takes = { NEVER }
        val before = services.time.elapsedMillis
        val part = services.run { charts.model(regina, ForecastModel.GEM).end() }
        assertEquals(42_000, services.time.elapsedMillis - before)
        assertEquals(recordedAt, (part as ChartPart.Stored).asOf)
        assertEquals("Only the time limit ends a request", 2, services.cancelled.size)
    }
}
