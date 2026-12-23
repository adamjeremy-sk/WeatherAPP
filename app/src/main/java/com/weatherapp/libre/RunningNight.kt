// Chooses the nights of the Dark Sky and Night Visibility lists, so that after midnight the night still running comes first.
package com.weatherapp.libre

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The nights of [count] dates from today's at the place on. A night belongs to the date of its evening, so from midnight
 * on it is yesterday's: until its last period of darkness ends, what is left of it comes first.
 */
suspend fun DarkSkyManager.nightsFrom(now: Instant, count: Int, zoneId: ZoneId, location: LocationItem): List<DarkSkyDaySummary> {
    val nights = calculateDarkSkyWindows(datesFromYesterday(now, count, zoneId), zoneId, location)
    val running = nights.first().let { night -> night.copy(windows = night.windows.filter { it.endUtc.isAfter(now) }) }
    return if (running.windows.isEmpty()) nights.drop(1) else listOf(running) + nights.drop(1)
}

/** The same for the periods from sunset to sunrise: what is left of yesterday's night comes first until its sunrise. */
suspend fun NightVisibilityManager.nightsFrom(
    now: Instant,
    count: Int,
    zoneId: ZoneId,
    location: LocationItem,
    hourlyCloudCoverMap: Map<Instant, Double>? = null
): List<NightVisibilityDaySummary> {
    val nights = calculateVisibilityPeriods(datesFromYesterday(now, count, zoneId), zoneId, location, hourlyCloudCoverMap)
    val running = nights.first().let { night -> night.copy(periods = night.periods.filter { it.endUtc.isAfter(now) }) }
    return if (running.periods.isEmpty()) nights.drop(1) else listOf(running) + nights.drop(1)
}

private fun datesFromYesterday(now: Instant, count: Int, zoneId: ZoneId): List<LocalDate> {
    val today = now.atZone(zoneId).toLocalDate()
    return (-1L until count).map { today.plusDays(it) }
}
