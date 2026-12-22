package com.weatherapp.libre.solar

import com.weatherapp.libre.SolarPhaseDetail
import com.weatherapp.libre.SolarPhaseKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object SolarLightingEngine {

    /**
     * Main entry point: calculates all exact solar lighting phases and events
     * for a given LocalDate, ZoneId, and Observer.
     */
    fun calculateSolarLightingPhases(
        localDate: LocalDate,
        zoneId: ZoneId,
        observer: Observer,
        lightingDefinitions: LightingDefinitions = LightingDefinitions.DEFAULT
    ): SolarLightingResult {
        return SolarRiseSetSolver.solve(localDate, zoneId, observer, lightingDefinitions)
    }

    fun calculateChronologicalSolarPhases(
        date: LocalDate,
        zoneId: ZoneId,
        observer: Observer,
        is24Hour: Boolean = true,
        nowInstant: Instant = Instant.now()
    ): List<SolarPhaseDetail> {
        val lighting = calculateSolarLightingPhases(date, zoneId, observer)

        val isToday = date.isEqual(nowInstant.atZone(zoneId).toLocalDate())

        fun fmt(instant: Instant?): String {
            if (instant == null) return "——"
            val lt = instant.atZone(zoneId).toLocalTime()
            val pattern = if (is24Hour) "HH:mm" else "h:mm a"
            return lt.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
        }

        fun dur(instantStart: Instant?, instantEnd: Instant?): String {
            if (instantStart == null || instantEnd == null) return "——"
            val mins = ChronoUnit.MINUTES.between(instantStart, instantEnd)
            val positiveMins = if (mins < 0) mins + 1440 else mins
            val h = positiveMins / 60
            val m = positiveMins % 60
            return if (h > 0) "${h}h ${m}m" else "${m}m"
        }

        val srInstant = lighting.sunrise?.instantUtc
        val ssInstant = lighting.sunset?.instantUtc

        if (srInstant == null && ssInstant == null) {
            val isMidnightSun = (lighting.solarNoon?.apparentAltitudeDegrees ?: 0.0) > 0.0
            val emoji = if (isMidnightSun) "☀️" else "🌌"

            return listOf(
                SolarPhaseDetail(
                    stepIndex = 1,
                    name = if (isMidnightSun) "Midnight Sun" else "Polar Night",
                    kind = if (isMidnightSun) SolarPhaseKind.MIDNIGHT_SUN else SolarPhaseKind.POLAR_NIGHT,
                    iconEmoji = emoji,
                    timeRangeText = "",
                    durationText = "24h 00m",
                    isCurrentActivePhase = isToday,
                    startInstant = date.atStartOfDay(zoneId).toInstant(),
                    endInstant = date.plusDays(1).atStartOfDay(zoneId).toInstant()
                )
            )
        }

        val mgStart = lighting.morningGoldenHour?.startInstantUtc
        val mgEnd = lighting.morningGoldenHour?.endInstantUtc

        val egStart = lighting.eveningGoldenHour?.startInstantUtc
        val egEnd = lighting.eveningGoldenHour?.endInstantUtc

        val mbStart = lighting.morningBlueHour?.startInstantUtc
        val mbEnd = lighting.morningBlueHour?.endInstantUtc

        val ebStart = lighting.eveningBlueHour?.startInstantUtc
        val ebEnd = lighting.eveningBlueHour?.endInstantUtc

        val civilStart = lighting.morningCivilTwilight?.startInstantUtc
        val nautStart = lighting.morningNauticalTwilight?.startInstantUtc
        val astroStart = lighting.morningAstronomicalTwilight?.startInstantUtc

        val ecEnd = lighting.eveningCivilTwilight?.endInstantUtc
        val enEnd = lighting.eveningNauticalTwilight?.endInstantUtc
        val eaEnd = lighting.eveningAstronomicalTwilight?.endInstantUtc

        val dayStartInstant = date.atStartOfDay(zoneId).toInstant()
        val dayEndInstant = date.plusDays(1).atStartOfDay(zoneId).toInstant()

        val firstMorningEvent = astroStart ?: nautStart ?: civilStart ?: srInstant
        val lastEveningEvent = eaEnd ?: enEnd ?: ecEnd ?: ssInstant

        val rawPhases = mutableListOf<SolarPhaseDetail>()
        var stepIndex = 1

        if (firstMorningEvent != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Night",
                    kind = SolarPhaseKind.NIGHT_MORNING,
                    iconEmoji = "🌌",
                    timeRangeText = "${fmt(dayStartInstant)} – ${fmt(firstMorningEvent)}",
                    durationText = dur(dayStartInstant, firstMorningEvent),
                    isCurrentActivePhase = false,
                    startInstant = dayStartInstant,
                    endInstant = firstMorningEvent
                )
            )
        }

        if (astroStart != null && nautStart != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Astronomical Twilight",
                    kind = SolarPhaseKind.ASTRONOMICAL_TWILIGHT_MORNING,
                    iconEmoji = "🌌",
                    timeRangeText = "${fmt(astroStart)} – ${fmt(nautStart)}",
                    durationText = dur(astroStart, nautStart),
                    isCurrentActivePhase = false,
                    startInstant = astroStart,
                    endInstant = nautStart
                )
            )
        }

        if (nautStart != null && civilStart != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Nautical Twilight",
                    kind = SolarPhaseKind.NAUTICAL_TWILIGHT_MORNING,
                    iconEmoji = "⛵",
                    timeRangeText = "${fmt(nautStart)} – ${fmt(civilStart)}",
                    durationText = dur(nautStart, civilStart),
                    isCurrentActivePhase = false,
                    startInstant = nautStart,
                    endInstant = civilStart
                )
            )
        }

        if (mbStart != null && mbEnd != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Blue Hour",
                    kind = SolarPhaseKind.BLUE_HOUR_MORNING,
                    iconEmoji = "🟦",
                    timeRangeText = "${fmt(mbStart)} – ${fmt(mbEnd)}",
                    durationText = dur(mbStart, mbEnd),
                    isCurrentActivePhase = false,
                    startInstant = mbStart,
                    endInstant = mbEnd
                )
            )
        }

        if (civilStart != null && srInstant != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Civil Twilight",
                    kind = SolarPhaseKind.CIVIL_TWILIGHT_MORNING,
                    iconEmoji = "🌅",
                    timeRangeText = "${fmt(civilStart)} – ${fmt(srInstant)}",
                    durationText = dur(civilStart, srInstant),
                    isCurrentActivePhase = false,
                    startInstant = civilStart,
                    endInstant = srInstant
                )
            )
        }

        if (srInstant != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Sunrise",
                    kind = SolarPhaseKind.SUNRISE,
                    iconEmoji = "☀️",
                    timeRangeText = fmt(srInstant),
                    durationText = "",
                    isCurrentActivePhase = false,
                    startInstant = srInstant,
                    endInstant = srInstant
                )
            )
        }

        if (mgStart != null && mgEnd != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Golden Hour",
                    kind = SolarPhaseKind.GOLDEN_HOUR_MORNING,
                    iconEmoji = "🟧",
                    timeRangeText = "${fmt(mgStart)} – ${fmt(mgEnd)}",
                    durationText = dur(mgStart, mgEnd),
                    isCurrentActivePhase = false,
                    startInstant = mgStart,
                    endInstant = mgEnd
                )
            )
        }

        if (srInstant != null && ssInstant != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Daytime",
                    kind = SolarPhaseKind.DAYTIME,
                    iconEmoji = "☀️",
                    timeRangeText = "${fmt(srInstant)} – ${fmt(ssInstant)}",
                    durationText = dur(srInstant, ssInstant),
                    isCurrentActivePhase = false,
                    startInstant = srInstant,
                    endInstant = ssInstant
                )
            )
        }

        if (egStart != null && egEnd != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Golden Hour",
                    kind = SolarPhaseKind.GOLDEN_HOUR_EVENING,
                    iconEmoji = "🟧",
                    timeRangeText = "${fmt(egStart)} – ${fmt(egEnd)}",
                    durationText = dur(egStart, egEnd),
                    isCurrentActivePhase = false,
                    startInstant = egStart,
                    endInstant = egEnd
                )
            )
        }

        if (ssInstant != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Sunset",
                    kind = SolarPhaseKind.SUNSET,
                    iconEmoji = "🌇",
                    timeRangeText = fmt(ssInstant),
                    durationText = "",
                    isCurrentActivePhase = false,
                    startInstant = ssInstant,
                    endInstant = ssInstant
                )
            )
        }

        if (ssInstant != null && ecEnd != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Civil Twilight",
                    kind = SolarPhaseKind.CIVIL_TWILIGHT_EVENING,
                    iconEmoji = "🌆",
                    timeRangeText = "${fmt(ssInstant)} – ${fmt(ecEnd)}",
                    durationText = dur(ssInstant, ecEnd),
                    isCurrentActivePhase = false,
                    startInstant = ssInstant,
                    endInstant = ecEnd
                )
            )
        }

        if (ebStart != null && ebEnd != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Blue Hour",
                    kind = SolarPhaseKind.BLUE_HOUR_EVENING,
                    iconEmoji = "🟦",
                    timeRangeText = "${fmt(ebStart)} – ${fmt(ebEnd)}",
                    durationText = dur(ebStart, ebEnd),
                    isCurrentActivePhase = false,
                    startInstant = ebStart,
                    endInstant = ebEnd
                )
            )
        }

        if (ecEnd != null && enEnd != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Nautical Twilight",
                    kind = SolarPhaseKind.NAUTICAL_TWILIGHT_EVENING,
                    iconEmoji = "⛵",
                    timeRangeText = "${fmt(ecEnd)} – ${fmt(enEnd)}",
                    durationText = dur(ecEnd, enEnd),
                    isCurrentActivePhase = false,
                    startInstant = ecEnd,
                    endInstant = enEnd
                )
            )
        }

        if (enEnd != null && eaEnd != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Astronomical Twilight",
                    kind = SolarPhaseKind.ASTRONOMICAL_TWILIGHT_EVENING,
                    iconEmoji = "🌌",
                    timeRangeText = "${fmt(enEnd)} – ${fmt(eaEnd)}",
                    durationText = dur(enEnd, eaEnd),
                    isCurrentActivePhase = false,
                    startInstant = enEnd,
                    endInstant = eaEnd
                )
            )
        }

        if (lastEveningEvent != null) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Night",
                    kind = SolarPhaseKind.NIGHT_EVENING,
                    iconEmoji = "🌌",
                    timeRangeText = "${fmt(lastEveningEvent)} – ${fmt(dayEndInstant)}",
                    durationText = dur(lastEveningEvent, dayEndInstant),
                    isCurrentActivePhase = false,
                    startInstant = lastEveningEvent,
                    endInstant = dayEndInstant
                )
            )
        }

        if (!isToday) {
            return rawPhases
        }

        // Evaluate interval-containment test per phase for today
        return rawPhases.map { item ->
            val s = item.startInstant
            val e = item.endInstant
            val isActive = if (s == null || e == null) {
                false
            } else if (item.name == "Sunrise" || item.name == "Sunset") {
                !nowInstant.isBefore(s.minusSeconds(180)) && nowInstant.isBefore(s.plusSeconds(180))
            } else {
                s.isBefore(e) && !nowInstant.isBefore(s) && nowInstant.isBefore(e)
            }
            item.copy(isCurrentActivePhase = isActive)
        }
    }
}
