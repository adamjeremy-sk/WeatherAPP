package com.weatherapp.libre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

class HourlyMapperTest {

    private val zoneId = ZoneId.of("America/New_York")
    private val summerOffset = ZoneOffset.ofHours(-4)

    /** [count] hours from [start], as the service writes them: local times with the one offset of the answer, "2023-10-02T10:00". */
    private fun localHours(start: String, count: Int, offset: ZoneOffset = summerOffset): List<String> =
        List(count) { LocalDateTime.ofInstant(Instant.parse(start).plus(it.toLong(), ChronoUnit.HOURS), offset).toString() }

    private fun rowsAt(now: String, times: List<String>, offset: ZoneOffset = summerOffset, temps: List<Double?>? = null): List<HourlyListItem> =
        HourlyMapper.build36HourList(
            HourlyMapper.mapRawHourly(HourlyData(time = times, temperature2m = temps), offset), Instant.parse(now), zoneId
        )

    @Test
    fun testWindowSlicingTo36Hours() {
        val times = localHours("2023-10-02T00:00:00Z", 50)
        assertEquals("2023-10-01T20:00", times.first())
        val items = rowsAt("2023-10-02T14:30:00Z", times, temps = List(50) { 20.0 + it })

        // Hour 14:00:00Z is index 14 in raw data. 36 hours sliced -> 36 HourRows + static day dividers
        val hourRows = items.filterIsInstance<HourlyListItem.HourRow>()
        assertEquals(36, hourRows.size)

        // First row is the current hour (14:00Z)
        val firstRow = hourRows.first()
        assertEquals(Instant.parse("2023-10-02T14:00:00Z"), firstRow.forecast.time)
        assertEquals(34.0, firstRow.forecast.temperature!!, 0.0001)
        assertTrue(firstRow.isCurrentHour)

        // Last row is 14:00 + 35 hours = Oct 4 01:00Z
        val lastRow = hourRows.last()
        assertEquals(Instant.parse("2023-10-04T01:00:00Z"), lastRow.forecast.time)
        assertFalse(lastRow.isCurrentHour)

        // HorizonFooter should NOT be appended because full 36 hours were available
        assertFalse(HourlyListItem.HorizonFooter in items)
    }

    /** The service does not send this form for the app's request; a time that has an offset of its own keeps it. */
    @Test
    fun testTimesWithTheirOwnOffsetKeepIt() {
        val times = listOf("2023-10-02T14:00:00Z", "2023-10-02T15:00Z", "2023-10-02T18:00+02:00", "2023-10-02T13:00:00-04:00")
        val mapped = HourlyMapper.mapRawHourly(HourlyData(time = times), ZoneOffset.ofHours(9))
        assertEquals(List(4) { Instant.parse("2023-10-02T14:00:00Z").plus(it.toLong(), ChronoUnit.HOURS) }, mapped.map { it.time })
    }

    @Test
    fun testATimeThatCannotBeReadIsLeftOut() {
        val mapped = HourlyMapper.mapRawHourly(
            HourlyData(time = listOf("", "tomorrow", "2023-10-02T10:00"), temperature2m = listOf(1.0, 2.0, 3.0)), summerOffset
        )
        assertEquals(3.0, mapped.single().temperature!!, 0.0001)
    }

    @Test
    fun testDstContinuitySpringForward() {
        // America/New_York spring forward transition date: 2023-03-12 (23 local hours)
        val winter = ZoneOffset.ofHours(-5)
        val hourRows = rowsAt("2023-03-11T12:00:00Z", localHours("2023-03-11T00:00:00Z", 48, winter), winter)
            .filterIsInstance<HourlyListItem.HourRow>()

        assertEquals(36, hourRows.size)
        // Verify all timestamps are strictly 1 hour apart (3600 seconds)
        for (i in 0 until hourRows.size - 1) {
            val t1 = hourRows[i].forecast.time
            val t2 = hourRows[i + 1].forecast.time
            assertEquals(3600L, ChronoUnit.SECONDS.between(t1, t2))
        }
    }

    @Test
    fun testNullHandling() {
        val rawData = HourlyData(
            time = listOf("2023-10-02T10:00"),
            temperature2m = listOf(null),
            precipitationProbability = listOf(null)
        )

        val mapped = HourlyMapper.mapRawHourly(rawData, summerOffset)
        assertEquals(1, mapped.size)
        assertNull(mapped.first().temperature)
        assertNull(mapped.first().precipitationProbability)
        assertNull(mapped.first().uvIndex)
    }

    @Test
    fun testTruncationAndHorizonFooter() {
        val items = rowsAt("2023-10-02T14:00:00Z", localHours("2023-10-02T14:00:00Z", 10))
        assertEquals(10, items.filterIsInstance<HourlyListItem.HourRow>().size)

        // HorizonFooter MUST be appended at the end because window < 36
        assertEquals(HourlyListItem.HorizonFooter, items.last())
    }

    @Test
    fun testContinuousListWithStaticDividers() {
        val items = rowsAt("2023-10-02T14:00:00Z", localHours("2023-10-02T00:00:00Z", 60))

        // All 36 hour rows rendered continuously in order: 10:00 on Oct 2 to 21:00 on Oct 3, New York time
        assertEquals(36, items.filterIsInstance<HourlyListItem.HourRow>().size)
        assertEquals(
            listOf(LocalDate.of(2023, 10, 2), LocalDate.of(2023, 10, 3)),
            items.filterIsInstance<HourlyListItem.DayDivider>().map { it.date }
        )
    }
}
