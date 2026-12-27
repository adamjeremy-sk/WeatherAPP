// Finds the natural light of a moment, until when it lasts, also past midnight, and when to look again.
package com.weatherapp.libre

import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarLightingEngine
import java.time.Instant
import java.time.ZoneId

/** [until] is null for sunrise and sunset, which are moments, and for a day or night without an end in sight. */
class LightNow(val phase: SolarPhaseDetail, val until: Instant?, val changesAt: Instant)

/** From the lists of Natural Light. They cut the night at midnight; here it goes on with the list of the next day. */
fun lightNow(zoneId: ZoneId, observer: Observer, moment: Instant): LightNow? {
    val phase = SolarLightingEngine.currentSolarPhase(zoneId, observer, moment) ?: return null
    val today = moment.atZone(zoneId).toLocalDate()
    val phases = (-1L..1L).flatMap { SolarLightingEngine.solarPhasesOfDate(today.plusDays(it), zoneId, observer, moment) }
    val nextBoundary = phases.flatMap { listOfNotNull(it.startInstant, it.endInstant) }.filter { it.isAfter(moment) }.min()

    return when (phase.kind) {
        // The engine keeps them for some minutes
        SolarPhaseKind.SUNRISE, SolarPhaseKind.SUNSET -> LightNow(phase, until = null, changesAt = moment.plusSeconds(1))
        SolarPhaseKind.MIDNIGHT_SUN, SolarPhaseKind.POLAR_NIGHT -> LightNow(phase, until = null, changesAt = nextBoundary)
        else -> {
            var end = phase.endInstant
            // The name is the same for the evening and the morning
            while (true) end = phases.find { it.name == phase.name && it.startInstant == end && it.endInstant != end }?.endInstant ?: break
            LightNow(phase, until = end, changesAt = nextBoundary)
        }
    }
}
