// Chooses the rows of the Natural Light list of a date, so that today's list also shows an evening still running after midnight.
package com.weatherapp.libre

import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarLightingEngine
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The phases of [date]. An evening that runs past midnight is on the list of the day before, so on today's list the phases
 * of yesterday that are current at [nowInstant] come first. In a bright night that can be the blue or golden hour, while
 * today's list already has a current twilight. In a zone about 12 hours off the place's own, both lists can have the same
 * noon: a row that is on both is shown once.
 */
fun naturalLightRows(
    date: LocalDate,
    zoneId: ZoneId,
    observer: Observer,
    nowInstant: Instant,
    is24Hour: Boolean
): List<SolarPhaseDetail> {
    fun phasesOf(day: LocalDate) =
        SolarLightingEngine.solarPhasesOfDate(day, zoneId, observer, nowInstant)
            .map { SolarPhaseText.withShownMinutes(it, zoneId, is24Hour) }

    val phases = phasesOf(date)
    val isToday = date == nowInstant.atZone(zoneId).toLocalDate()
    if (!isToday) return phases
    val rowsOfToday = phases.map { it.kind to it.startInstant }.toSet()
    return phasesOf(date.minusDays(1)).filter { it.isCurrentActivePhase && (it.kind to it.startInstant) !in rowsOfToday } + phases
}
