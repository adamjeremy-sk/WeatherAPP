package com.weatherapp.libre

import com.weatherapp.libre.almanac.MoonTransits
import com.weatherapp.libre.lunar.LunarCalculator
import com.weatherapp.libre.lunar.MoonEventType
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarLightingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.min
import kotlin.math.roundToInt

class SolunarManager {

    suspend fun calculateSolunarForecast(
        dates: List<LocalDate>,
        zoneId: ZoneId,
        location: LocationItem
    ): List<SolunarDaySummary> = withContext(Dispatchers.Default) {
        val observer = Observer(
            latitudeDegrees = location.latitude,
            longitudeDegrees = location.longitude,
            elevationMeters = location.elevationMeters
        )

        dates.map { date ->
            calculateDaySolunar(date, zoneId, observer)
        }
    }

    private fun calculateDaySolunar(
        date: LocalDate,
        zoneId: ZoneId,
        observer: Observer
    ): SolunarDaySummary {
        val noonInstant = date.atTime(12, 0).atZone(zoneId).toInstant()
        val phaseInfo = LunarCalculator.phaseAt(noonInstant)
        val formattedPhase = LunarCalculator.formatPhaseDisplay(phaseInfo)

        // Moonrise / Moonset for date
        val moonEvents = LunarCalculator.moonEventsForLocalDate(date, zoneId, observer)
        val moonrise = moonEvents.find { it.type == MoonEventType.MOONRISE }?.instantUtc
        val moonset = moonEvents.find { it.type == MoonEventType.MOONSET }?.instantUtc

        // Lunar Transit & Nadir calculation for date
        val (transit, nadir) = MoonTransits.ofDate(date, zoneId, observer)

        val majorPeriods = mutableListOf<SolunarPeriod>()
        transit?.let {
            majorPeriods.add(
                SolunarPeriod(
                    startUtc = it.minusSeconds(3600),
                    endUtc = it.plusSeconds(3600),
                    type = "Major",
                    centerEvent = "Transit"
                )
            )
        }
        nadir?.let {
            majorPeriods.add(
                SolunarPeriod(
                    startUtc = it.minusSeconds(3600),
                    endUtc = it.plusSeconds(3600),
                    type = "Major",
                    centerEvent = "Nadir"
                )
            )
        }

        val minorPeriods = mutableListOf<SolunarPeriod>()
        moonrise?.let {
            minorPeriods.add(
                SolunarPeriod(
                    startUtc = it.minusSeconds(1800),
                    endUtc = it.plusSeconds(1800),
                    type = "Minor",
                    centerEvent = "Moonrise"
                )
            )
        }
        moonset?.let {
            minorPeriods.add(
                SolunarPeriod(
                    startUtc = it.minusSeconds(1800),
                    endUtc = it.plusSeconds(1800),
                    type = "Minor",
                    centerEvent = "Moonset"
                )
            )
        }

        // Solunar Rating Model: 80 at new and full moon, 35 at the quarters, a straight line between them
        val elongation = phaseInfo.phaseAngleDegrees
        val distFromPrimary = min(elongation % 180.0, 180.0 - (elongation % 180.0))
        val phaseScore = 80.0 - (45.0 * distFromPrimary / 90.0)

        val solarLighting = SolarLightingEngine.calculateSolarLightingPhases(date, zoneId, observer)
        val sunrise = solarLighting.sunrise?.instantUtc
        val sunset = solarLighting.sunset?.instantUtc

        val allPeriods = majorPeriods + minorPeriods
        var bonus = 0

        if (sunrise != null && allPeriods.any { p ->
                !p.startUtc.isAfter(sunrise.plusSeconds(1800)) && !p.endUtc.isBefore(sunrise.minusSeconds(1800))
            }) {
            bonus += 10
        }

        if (sunset != null && allPeriods.any { p ->
                !p.startUtc.isAfter(sunset.plusSeconds(1800)) && !p.endUtc.isBefore(sunset.minusSeconds(1800))
            }) {
            bonus += 10
        }

        val ratingScore = (phaseScore + bonus.coerceAtMost(20)).roundToInt().coerceIn(0, 100)

        val ratingLabel = when {
            ratingScore < 40 -> "Poor"
            ratingScore < 60 -> "Fair"
            ratingScore < 80 -> "Good"
            else -> "Excellent"
        }

        return SolunarDaySummary(
            date = date,
            phaseName = formattedPhase.phaseNameWithEmoji,
            phaseCategory = phaseInfo.phaseCategory,
            illumination = phaseInfo.illuminationFraction,
            moonrise = moonrise,
            moonset = moonset,
            transit = transit,
            nadir = nadir,
            majorPeriods = majorPeriods,
            minorPeriods = minorPeriods,
            rating = ratingScore,
            ratingLabel = ratingLabel
        )
    }
}
