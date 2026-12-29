// A month as a calendar: the days in their weeks, and how warm those that have passed were against normal.
package com.weatherapp.libre.charts.screen

import java.time.DayOfWeek
import java.time.YearMonth

class MonthTable(val month: YearMonth, val table: DaysTable, val firstDayOfWeek: DayOfWeek) {

    val days: List<ChartDay> get() = table.days
    val weekdays: List<DayOfWeek> = List(DAYS_A_WEEK) { firstDayOfWeek.plus(it.toLong()) }

    /** Empty places before the first day. */
    private val before = (month.atDay(1).dayOfWeek.value - firstDayOfWeek.value).mod(DAYS_A_WEEK)

    val weeks: Int = (before + days.size + DAYS_A_WEEK - 1) / DAYS_A_WEEK

    fun weekOf(index: Int): Int = (before + index) / DAYS_A_WEEK
    fun columnOf(index: Int): Int = (before + index) % DAYS_A_WEEK

    /** The day at a place of the calendar, null where there is none. */
    fun indexAt(week: Int, column: Int): Int? = (week * DAYS_A_WEEK + column - before).takeIf { it in days.indices }

    /** The days that have passed; those of them that have a high and a low. In a station's month the model's days do not count. */
    val passed: Int = days.count { !it.isForecast }
    private val isOfAStation = days.any { (it.origin == Origin.MEASURED || it.origin == Origin.FROM_HOURS) && it.high != null }
    private val known = days.filter { !it.isForecast && it.high != null && it.low != null && !(isOfAStation && it.origin == Origin.OF_MODEL) }
    val knownDays: Int = known.size
    val meanHigh: Double? = known.mapNotNull { it.high }.takeIf { it.isNotEmpty() }?.average()
    val meanLow: Double? = known.mapNotNull { it.low }.takeIf { it.isNotEmpty() }?.average()

    /** The mean over the days that can be held against normal; null where none can, or where too few are known to speak of the month. */
    val fromNormal: Double? = known.mapNotNull { it.fromNormal }
        .takeIf { it.isNotEmpty() && it.size >= passed * LEAST_SHARE }?.average()

    companion object {
        const val DAYS_A_WEEK = 7

        /** As for the hours of a score. */
        const val LEAST_SHARE = 0.75
    }
}
