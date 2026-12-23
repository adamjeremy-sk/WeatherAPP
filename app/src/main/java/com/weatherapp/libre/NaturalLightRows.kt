// Chooses the rows of the Natural Light list of a date, so that today's list also shows an evening still running after midnight.
package com.weatherapp.libre

import com.weatherapp.libre.solar.Observer
import com.weatherapp.libre.solar.SolarLightingEngine
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The phases of [date]. An evening that runs past midnight is on the list of the day before, so until it ends today's
 * list has no current phase: then the phases of yesterday that are current at [nowInstant] come first.
 */
fun naturalLightRows(date: LocalDate, zoneId: ZoneId, observer: Observer, nowInstant: Instant): List<SolarPhaseDetail> {
    fun phasesOf(day: LocalDate) =
        SolarLightingEngine.calculateChronologicalSolarPhases(day, zoneId, observer, nowInstant = nowInstant)
            .map { SolarPhaseText.withShownMinutes(it, zoneId) }

    val phases = phasesOf(date)
    val isToday = date == nowInstant.atZone(zoneId).toLocalDate()
    if (!isToday || phases.any { it.isCurrentActivePhase }) return phases
    return phasesOf(date.minusDays(1)).filter { it.isCurrentActivePhase } + phases
}
