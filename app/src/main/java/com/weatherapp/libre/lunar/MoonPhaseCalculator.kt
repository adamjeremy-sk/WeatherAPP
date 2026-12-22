package com.weatherapp.libre.lunar

import java.time.Instant
import kotlin.math.*

object MoonPhaseCalculator {

    fun phaseAt(instant: Instant): MoonPhaseInfo {
        val jdUtc = AstroTime.instantToJdUtc(instant)
        val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)

        val sun = SolarPosition.compute(jdeTT)
        val moon = LunarPosition.compute(jdeTT)

        val elongationDeg = AstronomyMath.normalizeDegrees(moon.apparentLongitudeDeg - sun.apparentLongitudeDeg)

        val rAu = sun.distanceAu
        val DeltaKm = moon.distanceKm
        val DeltaAu = DeltaKm / 149597870.7

        val psiRad = AstronomyMath.degToRad(elongationDeg)
        val iRad = atan2(rAu * sin(psiRad), DeltaAu - rAu * cos(psiRad))

        val k = (1.0 + cos(iRad)) / 2.0

        val prevNewMoonInstant = findPrecedingNewMoonInstant(instant)
        val ageSeconds = (instant.epochSecond - prevNewMoonInstant.epochSecond).toDouble() +
                (instant.nano - prevNewMoonInstant.nano).toDouble() / 1e9
        val ageDays = (ageSeconds / 86400.0).coerceAtLeast(0.0)

        val phaseCategory = determinePhaseCategory(elongationDeg)

        return MoonPhaseInfo(
            instantUtc = instant,
            phaseAngleDegrees = elongationDeg,
            illuminationFraction = k.coerceIn(0.0, 1.0),
            ageDays = ageDays,
            phaseCategory = phaseCategory,
            geocentricDistanceKm = moon.distanceKm
        )
    }

    private fun determinePhaseCategory(elongationDeg: Double): LunarPhaseCategory {
        return when {
            elongationDeg < 22.5 || elongationDeg >= 337.5 -> LunarPhaseCategory.NEW
            elongationDeg < 67.5 -> LunarPhaseCategory.WAXING_CRESCENT
            elongationDeg < 112.5 -> LunarPhaseCategory.FIRST_QUARTER
            elongationDeg < 157.5 -> LunarPhaseCategory.WAXING_GIBBOUS
            elongationDeg < 202.5 -> LunarPhaseCategory.FULL
            elongationDeg < 247.5 -> LunarPhaseCategory.WANING_GIBBOUS
            elongationDeg < 292.5 -> LunarPhaseCategory.LAST_QUARTER
            else -> LunarPhaseCategory.WANING_CRESCENT
        }
    }

    /**
     * Time (JDE, in TT) of a phase of the Moon: Meeus Ch. 49, the published formula alone.
     * k is a whole number for a new moon, plus 0.25, 0.5 or 0.75 for the first quarter, full moon or last quarter;
     * k = 0 is the new moon of Jan 6, 2000. The numbers come from the source file named in [MoonPhaseTerms].
     */
    fun computeMeeusPhaseJde(k: Double): Double {
        val T = k / 1236.85
        val phaseFrac = k - floor(k)
        val phaseIndex = (round(phaseFrac * 4.0).toInt() % 4 + 4) % 4

        val arguments = phaseArguments(k, T)
        val corr = when (phaseIndex) {
            0 -> sumOfTerms(MoonPhaseTerms.NEW_MOON, arguments)
            1 -> sumOfTerms(MoonPhaseTerms.QUARTER, arguments) + quarterCorrection(arguments)
            2 -> sumOfTerms(MoonPhaseTerms.FULL_MOON, arguments)
            else -> sumOfTerms(MoonPhaseTerms.QUARTER, arguments) - quarterCorrection(arguments)
        }

        return meanPhaseJde(k, T) + corr + additionalCorrection(k, T)
    }

    private fun meanPhaseJde(k: Double, T: Double): Double {
        val T2 = T * T
        val T3 = T2 * T
        val T4 = T3 * T
        return 2451550.09766 + 29.530588861 * k + 0.00015437 * T2 - 0.00000015 * T3 + 0.00000000073 * T4
    }

    /** E, and the angles M (Sun), M' (Moon), F and Omega in radians. */
    private class PhaseArguments(val E: Double, val M: Double, val Mdash: Double, val F: Double, val Omega: Double)

    private fun phaseArguments(k: Double, T: Double): PhaseArguments {
        val T2 = T * T
        val T3 = T2 * T
        val T4 = T3 * T
        return PhaseArguments(
            E = 1.0 - 0.002516 * T - 0.0000074 * T2,
            M = AstronomyMath.degToRad(2.5534 + 29.1053567 * k - 0.0000014 * T2 - 0.00000011 * T3),
            Mdash = AstronomyMath.degToRad(201.5643 + 385.81693528 * k + 0.0107582 * T2 + 0.00001238 * T3 - 0.000000058 * T4),
            F = AstronomyMath.degToRad(160.7108 + 390.67050284 * k - 0.0016118 * T2 - 0.00000227 * T3 + 0.000000011 * T4),
            Omega = AstronomyMath.degToRad(124.7746 - 1.56375588 * k + 0.0020672 * T2 + 0.00000215 * T3)
        )
    }

    private fun sumOfTerms(terms: List<MoonPhaseTerms.PhaseTerm>, a: PhaseArguments): Double = terms.sumOf { term ->
        val argument = term.mDash * a.Mdash + term.m * a.M + term.f * a.F + term.omega * a.Omega
        term.days * a.E.pow(term.ePower) * sin(argument)
    }

    /** W, in days: added for the first quarter, subtracted for the last quarter. */
    private fun quarterCorrection(a: PhaseArguments): Double =
        0.00306 - 0.00038 * a.E * cos(a.M) + 0.00026 * cos(a.Mdash) -
                0.00002 * (cos(a.Mdash - a.M) - cos(a.Mdash + a.M) - cos(2.0 * a.F))

    private fun additionalCorrection(k: Double, T: Double): Double =
        MoonPhaseTerms.ADDITIONAL.withIndex().sumOf { (index, term) ->
            val T2Term = if (index == 0) -0.009173 * T * T else 0.0
            term.days * sin(AstronomyMath.degToRad(term.constantDeg + term.degPerLunation * k + T2Term))
        }

    private fun findPrecedingNewMoonInstant(instant: Instant): Instant {
        val jdUtc = AstroTime.instantToJdUtc(instant)
        val kEstimate = floor((jdUtc - 2451550.09766) / 29.53058867)
        val candidates = listOf(kEstimate - 1.0, kEstimate, kEstimate + 1.0)
            .map { AstroTime.jdeTTToInstant(computeMeeusPhaseJde(it)) }
            .filter { !it.isAfter(instant) }

        return candidates.maxBy { it.epochSecond }
    }

    fun phaseEventsBetween(startUtc: Instant, endUtc: Instant): List<MoonPhaseEvent> {
        if (!startUtc.isBefore(endUtc)) return emptyList()

        val startJdUtc = AstroTime.instantToJdUtc(startUtc)
        val endJdUtc = AstroTime.instantToJdUtc(endUtc)

        val kStart = floor((startJdUtc - 2451550.09766) / 29.53058867) - 1.0
        val kEnd = ceil((endJdUtc - 2451550.09766) / 29.53058867) + 1.0

        val results = mutableListOf<MoonPhaseEvent>()

        var k = kStart
        while (k <= kEnd) {
            for (phaseQuarter in 0..3) {
                val kPhase = k + phaseQuarter * 0.25
                val jdeTT = computeMeeusPhaseJde(kPhase)
                val eventInstant = AstroTime.jdeTTToInstant(jdeTT)

                if (!eventInstant.isBefore(startUtc) && eventInstant.isBefore(endUtc)) {
                    val eventType = when (phaseQuarter) {
                        0 -> MoonPhaseName.NEW_MOON
                        1 -> MoonPhaseName.FIRST_QUARTER
                        2 -> MoonPhaseName.FULL_MOON
                        3 -> MoonPhaseName.LAST_QUARTER
                        else -> MoonPhaseName.NEW_MOON
                    }
                    results.add(MoonPhaseEvent(eventType, eventInstant))
                }
            }
            k += 1.0
        }

        return results.distinctBy { Pair(it.type, it.instantUtc.toEpochMilli()) }.sortedBy { it.instantUtc }
    }
}
