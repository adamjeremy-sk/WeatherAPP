package com.weatherapp.libre.solar

import com.weatherapp.libre.SolarPhaseDetail
import com.weatherapp.libre.SolarPhaseKind
import com.weatherapp.libre.lunar.Observer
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

    /**
     * The phases of a date, from its first midnight on. The dawn, day and dusk around the date's solar noon are on its
     * list whole, also where they end after the second midnight or begin before the first one. Only the night is cut, at
     * midnight, or where the twilight of the neighbouring date still runs then or already began. So the lists of
     * successive dates join without a gap, and no phase is on two of them.
     *
     * Here "Night" is all the time between a last evening event and a first morning event, however bright it is. To show
     * the phases of a date use [solarPhasesOfDate], which names a bright night after its twilight.
     */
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

        val srInstant = lighting.sunriseBeforeNoon?.instantUtc
        val ssInstant = lighting.sunsetAfterNoon?.instantUtc

        // These rows run from midnight to midnight, which assumes the place's own time zone. In a zone far from it (a
        // forecast without a zone falls back to the phone's) they can overlap the neighbouring dates or leave a gap.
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

        val firstMorningEvent = lighting.firstMorningEvent()
        val lastEveningEvent = lighting.lastEveningEvent()

        val previousEveningEnd = calculateSolarLightingPhases(date.minusDays(1), zoneId, observer).lastEveningEvent()
        val nightBeforeStart = if (previousEveningEnd?.isAfter(dayStartInstant) == true) previousEveningEnd else dayStartInstant
        val nextMorningStart = calculateSolarLightingPhases(date.plusDays(1), zoneId, observer).firstMorningEvent()
        val nightAfterEnd = if (nextMorningStart?.isBefore(dayEndInstant) == true) nextMorningStart else dayEndInstant

        val rawPhases = mutableListOf<SolarPhaseDetail>()
        var stepIndex = 1

        if (firstMorningEvent != null && nightBeforeStart.isBefore(firstMorningEvent)) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Night",
                    kind = SolarPhaseKind.NIGHT_MORNING,
                    iconEmoji = "🌌",
                    timeRangeText = "${fmt(nightBeforeStart)} – ${fmt(firstMorningEvent)}",
                    durationText = dur(nightBeforeStart, firstMorningEvent),
                    isCurrentActivePhase = false,
                    startInstant = nightBeforeStart,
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

        // Before and after the midnight sun one of the two is missing: the day then runs from or to midnight
        val daytimeStart = srInstant ?: dayStartInstant
        val daytimeEnd = ssInstant ?: dayEndInstant
        rawPhases.add(
            SolarPhaseDetail(
                stepIndex = stepIndex++,
                name = "Daytime",
                kind = SolarPhaseKind.DAYTIME,
                iconEmoji = "☀️",
                timeRangeText = "${fmt(daytimeStart)} – ${fmt(daytimeEnd)}",
                durationText = dur(daytimeStart, daytimeEnd),
                isCurrentActivePhase = false,
                startInstant = daytimeStart,
                endInstant = daytimeEnd
            )
        )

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

        if (lastEveningEvent != null && lastEveningEvent.isBefore(nightAfterEnd)) {
            rawPhases.add(
                SolarPhaseDetail(
                    stepIndex = stepIndex++,
                    name = "Night",
                    kind = SolarPhaseKind.NIGHT_EVENING,
                    iconEmoji = "🌌",
                    timeRangeText = "${fmt(lastEveningEvent)} – ${fmt(nightAfterEnd)}",
                    durationText = dur(lastEveningEvent, nightAfterEnd),
                    isCurrentActivePhase = false,
                    startInstant = lastEveningEvent,
                    endInstant = nightAfterEnd
                )
            )
        }

        // Evaluate interval-containment test per phase; just after midnight the current one can be on yesterday's list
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

    /**
     * The phases of a date as they are shown: [calculateChronologicalSolarPhases], but "Night" only where the Sun sinks
     * below -18°. A night without that is the twilight in which the Sun stays, from the last evening event on or until
     * the first morning event. The morning and the evening of the date are decided each for itself. A list never gets
     * two rows of one twilight in a row: the night takes the name of a twilight that has no row of its own.
     */
    fun solarPhasesOfDate(date: LocalDate, zoneId: ZoneId, observer: Observer, nowInstant: Instant): List<SolarPhaseDetail> {
        val phases = calculateChronologicalSolarPhases(date, zoneId, observer, nowInstant = nowInstant)
        val kinds = phases.map { it.kind }.toSet()
        val rows = phases.map { phase ->
            when (phase.kind) {
                SolarPhaseKind.NIGHT_MORNING -> when {
                    SolarPhaseKind.ASTRONOMICAL_TWILIGHT_MORNING in kinds -> phase
                    SolarPhaseKind.NAUTICAL_TWILIGHT_MORNING in kinds ->
                        phase.copy(name = "Astronomical Twilight", kind = SolarPhaseKind.ASTRONOMICAL_TWILIGHT_MORNING, iconEmoji = "🌌")
                    SolarPhaseKind.CIVIL_TWILIGHT_MORNING in kinds ->
                        phase.copy(name = "Nautical Twilight", kind = SolarPhaseKind.NAUTICAL_TWILIGHT_MORNING, iconEmoji = "⛵")
                    else -> phase.copy(name = "Civil Twilight", kind = SolarPhaseKind.CIVIL_TWILIGHT_MORNING, iconEmoji = "🌅")
                }
                SolarPhaseKind.NIGHT_EVENING -> when {
                    SolarPhaseKind.ASTRONOMICAL_TWILIGHT_EVENING in kinds -> phase
                    SolarPhaseKind.NAUTICAL_TWILIGHT_EVENING in kinds ->
                        phase.copy(name = "Astronomical Twilight", kind = SolarPhaseKind.ASTRONOMICAL_TWILIGHT_EVENING, iconEmoji = "🌌")
                    SolarPhaseKind.CIVIL_TWILIGHT_EVENING in kinds ->
                        phase.copy(name = "Nautical Twilight", kind = SolarPhaseKind.NAUTICAL_TWILIGHT_EVENING, iconEmoji = "⛵")
                    else -> phase.copy(name = "Civil Twilight", kind = SolarPhaseKind.CIVIL_TWILIGHT_EVENING, iconEmoji = "🌆")
                }
                else -> phase
            }
        }

        // Where the Sun turns between -4° and -6°, the night row became the civil twilight, in which the blue hour begins
        val blueHour = rows.indexOfFirst { it.kind == SolarPhaseKind.BLUE_HOUR_EVENING }
        val civilTwilight = rows.indexOfFirst { it.kind == SolarPhaseKind.CIVIL_TWILIGHT_EVENING }
        if (blueHour < 0 || civilTwilight < blueHour) return rows
        return rows.toMutableList().apply { add(blueHour, removeAt(civilTwilight)) }.mapIndexed { index, row -> row.copy(stepIndex = index + 1) }
    }

    /**
     * The phase at [nowInstant]: where phases overlap the narrowest one, in the morning as in the evening. Sunrise and
     * sunset count from their moment on, not in the minutes before it. Around midnight the phase can belong to the noon
     * of the day before or after, also when the date itself has a phase then.
     */
    fun currentSolarPhase(zoneId: ZoneId, observer: Observer, nowInstant: Instant): SolarPhaseDetail? {
        val today = nowInstant.atZone(zoneId).toLocalDate()
        return listOf(today, today.minusDays(1), today.plusDays(1))
            .flatMap { solarPhasesOfDate(it, zoneId, observer, nowInstant) }
            .filter { it.isCurrentActivePhase && !nowInstant.isBefore(it.startInstant) }
            .minByOrNull { widthRank(it.kind) }
    }

    /**
     * The order of the phases by the degrees of altitude they span in [LightingDefinitions], the narrowest first. Not by
     * their minutes: those change with the date and the latitude, and the night is cut at midnight.
     */
    private fun widthRank(kind: SolarPhaseKind): Int = when (kind) {
        SolarPhaseKind.SUNRISE, SolarPhaseKind.SUNSET -> 0
        SolarPhaseKind.BLUE_HOUR_MORNING, SolarPhaseKind.BLUE_HOUR_EVENING -> 1
        SolarPhaseKind.CIVIL_TWILIGHT_MORNING, SolarPhaseKind.CIVIL_TWILIGHT_EVENING -> 2
        SolarPhaseKind.NAUTICAL_TWILIGHT_MORNING, SolarPhaseKind.NAUTICAL_TWILIGHT_EVENING,
        SolarPhaseKind.ASTRONOMICAL_TWILIGHT_MORNING, SolarPhaseKind.ASTRONOMICAL_TWILIGHT_EVENING -> 3
        SolarPhaseKind.GOLDEN_HOUR_MORNING, SolarPhaseKind.GOLDEN_HOUR_EVENING -> 4
        SolarPhaseKind.DAYTIME, SolarPhaseKind.NIGHT_MORNING, SolarPhaseKind.NIGHT_EVENING,
        SolarPhaseKind.MIDNIGHT_SUN, SolarPhaseKind.POLAR_NIGHT -> 5
    }

    private fun SolarLightingResult.firstMorningEvent(): Instant? =
        (morningAstronomicalTwilight ?: morningNauticalTwilight ?: morningCivilTwilight)?.startInstantUtc ?: sunriseBeforeNoon?.instantUtc

    private fun SolarLightingResult.lastEveningEvent(): Instant? =
        (eveningAstronomicalTwilight ?: eveningNauticalTwilight ?: eveningCivilTwilight)?.endInstantUtc ?: sunsetAfterNoon?.instantUtc
}
