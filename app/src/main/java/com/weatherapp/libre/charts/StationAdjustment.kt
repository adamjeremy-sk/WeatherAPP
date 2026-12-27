// Moves a Canadian place's normal range from the archive's model to its thermometer, month by month.
package com.weatherapp.libre.charts

import java.time.LocalDate
import java.time.Month
import java.time.MonthDay

internal object StationAdjustment {

    private const val YEARS_AT_LEAST = 3
    private const val DAY_OF_ANCHOR = 15

    class StationDay(val max: Double?, val min: Double?)

    /**
     * [range] with the mean difference (station minus archive) of each calendar month added, highs and lows apart, going
     * over smoothly from the middle of a month to that of the next. Null without three years of days for every month.
     */
    fun adjust(range: Map<MonthDay, NormalDay>, archive: List<NormalRanges.PastDay>, station: Map<LocalDate, StationDay>): Map<MonthDay, NormalDay>? {
        val highs = monthly(archive, station, { it.max }, { it.max }) ?: return null
        val lows = monthly(archive, station, { it.min }, { it.min }) ?: return null
        return range.mapValues { (day, normal) ->
            val high = between(highs, day)
            val low = between(lows, day)
            normal.copy(
                meanMax = normal.meanMax + high,
                meanMin = normal.meanMin + low,
                warmest = normal.warmest + high,
                coldest = normal.coldest + low
            )
        }
    }

    private fun monthly(
        archive: List<NormalRanges.PastDay>,
        station: Map<LocalDate, StationDay>,
        ofArchive: (NormalRanges.PastDay) -> Double?,
        ofStation: (StationDay) -> Double?
    ): Map<Month, Double>? {
        val differences = archive.mapNotNull { day ->
            val there = station[day.date]?.let(ofStation) ?: return@mapNotNull null
            val model = ofArchive(day) ?: return@mapNotNull null
            day.date.month to there - model
        }.groupBy({ it.first }, { it.second })
        val enough = Month.entries.all { (differences[it]?.size ?: 0) >= YEARS_AT_LEAST * it.minLength() }
        return if (enough) differences.mapValues { it.value.average() } else null
    }

    /** The difference of [day], on the line between the two middles of months around it. */
    private fun between(monthly: Map<Month, Double>, day: MonthDay): Double {
        // A leap year, so that every day has its place.
        val date = day.atYear(2000)
        val anchor = date.withDayOfMonth(DAY_OF_ANCHOR)
        val from = if (date < anchor) anchor.minusMonths(1) else anchor
        val to = from.plusMonths(1)
        val share = (date.toEpochDay() - from.toEpochDay()).toDouble() / (to.toEpochDay() - from.toEpochDay())
        return monthly.getValue(from.month) * (1 - share) + monthly.getValue(to.month) * share
    }
}
