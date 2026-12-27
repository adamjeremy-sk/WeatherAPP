// Says the key fact of each section of the main page, from the same calculations that fill its page.
package com.weatherapp.libre

import android.content.Context
import com.weatherapp.libre.almanac.MoonAlmanacManager
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.lunar.getNameRes
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * [text] is for the eye, [spoken] for a screen reader. From [changesAt] on it may be another one; null: only with other
 * [FactInputs]. [category] is the rating alone, for where there is no room for [text]; only Night Visibility has one.
 */
data class SectionFact(val text: String, val spoken: String, val changesAt: Instant? = null, val category: String? = null)

/** What the facts are made of. [moment] is that of [AstroDisplayTime.momentOfTheMinute], as for the pages. */
class FactInputs(
    val place: LocationItem,
    val zoneId: ZoneId,
    val forecast: WeatherResponse,
    val unitSystem: UnitSystem,
    val is24Hour: Boolean,
    now: Instant
) {
    val moment: Instant = AstroDisplayTime.momentOfTheMinute(now)
    val today: LocalDate = moment.atZone(zoneId).toLocalDate()
}

/** Every fact is null when what it says is not known. Not for the main thread. */
class SectionFactSource(
    private val context: Context,
    private val repository: WeatherRepository,
    private val darkSky: DarkSkyManager,
    private val nightVisibility: NightVisibilityManager,
    private val solunar: SolunarManager
) {

    /** What the fact of [section] depends on, apart from the time in the day: while this stays the same, the fact does. */
    fun keyOf(section: InlineSubTab, inputs: FactInputs): List<Any?> = listOf(inputs.place, inputs.zoneId, inputs.today) + when (section) {
        InlineSubTab.HOURLY -> listOf(inputs.forecast, inputs.unitSystem, inputs.is24Hour)
        InlineSubTab.SEVEN_DAY -> listOf(inputs.forecast, inputs.unitSystem)
        InlineSubTab.NIGHT_VISIBILITY -> listOf(inputs.forecast, inputs.is24Hour) // its clouds
        InlineSubTab.NATURAL_LIGHT, InlineSubTab.DARK_SKY, InlineSubTab.LUNAR_CALENDAR -> listOf(inputs.is24Hour)
        InlineSubTab.SOLUNAR, InlineSubTab.CURRENT -> emptyList()
    }

    suspend fun factOf(section: InlineSubTab, inputs: FactInputs): SectionFact? = when (section) {
        InlineSubTab.CURRENT -> null
        InlineSubTab.HOURLY -> nextHour(inputs)
        InlineSubTab.SEVEN_DAY -> tomorrow(inputs)
        InlineSubTab.NATURAL_LIGHT -> light(inputs)
        InlineSubTab.DARK_SKY -> darkWindow(inputs)
        InlineSubTab.NIGHT_VISIBILITY -> nightVisibilityFact(context, nightVisibility, inputs)
        InlineSubTab.SOLUNAR -> solunarRating(inputs)
        InlineSubTab.LUNAR_CALENDAR -> nextPhase(inputs)
    }

    private fun time(instant: Instant, inputs: FactInputs): String = timeOfDay(context, instant, inputs.zoneId)

    /** The first row of the hourly page after "Now" that has a temperature. */
    private fun nextHour(inputs: FactInputs): SectionFact? {
        val hour = HourlyMapper.build36HourList(HourlyMapper.mapHourly(inputs.forecast), inputs.moment, inputs.zoneId)
            .filterIsInstance<HourlyListItem.HourRow>().firstOrNull { !it.isCurrentHour && it.forecast.temperature != null }?.forecast ?: return null
        val time = time(hour.time, inputs)
        val temperature = UnitUtils.formatTemp(context, hour.temperature ?: return null, inputs.unitSystem)
        val chance = hour.precipitationProbability?.takeIf { it > 0 } ?: return SectionFact(
            context.getString(R.string.fact_next_hour, time, temperature), context.getString(R.string.cd_fact_next_hour, time, temperature), hour.time
        )
        return SectionFact(
            context.getString(R.string.fact_next_hour_precipitation, time, temperature, chance),
            context.getString(R.string.cd_fact_next_hour_precipitation, time, temperature, chance),
            hour.time
        )
    }

    private fun tomorrow(inputs: FactInputs): SectionFact? {
        val day = repository.processDailyForecast(
            inputs.forecast, inputs.place.latitude, inputs.place.longitude, context.getString(R.string.date_pattern_short),
            Clock.fixed(inputs.moment, ZoneOffset.UTC), withSun = false
        ).find { it.dayOffset == 1 } ?: return null
        val high = UnitUtils.formatTemp(context, day.tempMax ?: return null, inputs.unitSystem)
        val low = UnitUtils.formatTemp(context, day.tempMin ?: return null, inputs.unitSystem)
        return SectionFact(context.getString(R.string.fact_tomorrow, high, low), context.getString(R.string.cd_fact_tomorrow, high, low))
    }

    private fun light(inputs: FactInputs): SectionFact? {
        val observer = Observer(inputs.place.latitude, inputs.place.longitude, inputs.place.elevationMeters)
        val light = lightNow(inputs.zoneId, observer, inputs.moment) ?: return null
        val name = light.phase.getDisplayName(context)
        val start = light.phase.startInstant
        val isEvent = light.phase.kind == SolarPhaseKind.SUNRISE || light.phase.kind == SolarPhaseKind.SUNSET
        val text = when {
            light.until != null -> context.getString(R.string.fact_light_until, name, time(light.until, inputs))
            isEvent && start != null -> context.getString(R.string.fact_light_event, name, time(start, inputs))
            else -> name
        }
        return SectionFact(text, text, light.changesAt)
    }

    /** The first window of tonight that is not over. The page has the windows of the other nights below it. */
    private suspend fun darkWindow(inputs: FactInputs): SectionFact? {
        val night = darkSky.nightsFrom(inputs.moment, 1, inputs.zoneId, inputs.place).firstOrNull() ?: return null
        val window = night.windows.firstOrNull { it.endUtc.isAfter(inputs.moment) }
        if (window == null) {
            val isPolarNight = night.note == SkyNote.DARK_POLAR_NIGHT.name
            val none = context.getString(if (isPolarNight) R.string.phase_polar_night else R.string.widget_no_dark_sky)
            return SectionFact(none, none)
        }
        val (from, to) = unbroken(time(window.startUtc, inputs)) to unbroken(time(window.endUtc, inputs))
        val quality = window.getLocalizedQualityLabel(context)
        return SectionFact(
            context.getString(R.string.fact_hours, from, to, quality), context.getString(R.string.cd_fact_dark_sky, from, to, quality), window.endUtc
        )
    }

    /** The first row of the solunar page. */
    private suspend fun solunarRating(inputs: FactInputs): SectionFact? {
        val day = solunar.calculateSolunarForecast(listOf(inputs.today), inputs.zoneId, inputs.place).firstOrNull() ?: return null
        val label = day.getLocalizedRatingLabel(context)
        return SectionFact(context.getString(R.string.fact_solunar, day.rating, label), context.getString(R.string.cd_fact_solunar, day.rating, label))
    }

    /** The next main phase, as the lunar calendar counts to it: its date, and on that day its time until it has passed. */
    private fun nextPhase(inputs: FactInputs): SectionFact? {
        val phase = MoonAlmanacManager.nextMainPhase(inputs.moment) ?: return null
        val name = context.getString(phase.type.getNameRes())
        val date = AstroDisplayTime.nearestMinute(phase.instantUtc).atZone(inputs.zoneId).toLocalDate()
        val isToday = date == inputs.today
        val time = if (isToday) time(phase.instantUtc, inputs) else {
            date.format(DateTimeFormatter.ofPattern(context.getString(R.string.date_pattern_day), Locale.getDefault()))
        }
        return SectionFact(
            context.getString(if (isToday) R.string.fact_moon_today else R.string.fact_moon, name, time),
            context.getString(if (isToday) R.string.cd_fact_moon_today else R.string.cd_fact_moon, name, time),
            phase.instantUtc
        )
    }
}

/**
 * The darkest hours that are left of tonight, for the main page and the widget; the first row of the page is mostly the
 * bright dusk. When a row is over, the hours can begin later.
 */
suspend fun nightVisibilityFact(context: Context, nightVisibility: NightVisibilityManager, inputs: FactInputs): SectionFact? {
    val clouds = HourlyMapper.hourlyCloudCover(inputs.forecast)
    val night = nightVisibility.nightsFrom(inputs.moment, 1, inputs.zoneId, inputs.place, clouds).firstOrNull() ?: return null
    val left = night.periods.filter { it.endUtc.isAfter(inputs.moment) }
    val darkest = darkestOf(left)
    if (darkest == null) {
        val name = when (night.note) {
            SkyNote.NIGHT_MIDNIGHT_SUN.name -> R.string.phase_midnight_sun
            SkyNote.NIGHT_POLAR_NIGHT.name -> R.string.phase_polar_night
            else -> return null
        }
        return SectionFact(context.getString(name), context.getString(name), category = context.getString(name))
    }
    val (from, to) = unbroken(timeOfDay(context, darkest.startUtc, inputs.zoneId)) to
        unbroken(timeOfDay(context, darkest.endUtc, inputs.zoneId))
    val category = darkest.getLocalizedCategory(context)
    return SectionFact(
        context.getString(R.string.fact_hours, from, to, category), context.getString(R.string.cd_fact_night, from, to, category), left.first().endUtc,
        category
    )
}

/** The categories of [VisibilityPeriod], from dark to bright. */
private val FROM_DARK_TO_BRIGHT = listOf("No Natural Light", "Minimal Light", "Low Light", "Moderate Light", "Bright Night")

/** The longest stretch of the darkest category in [periods]; rows of one category that follow each other are one stretch. */
fun darkestOf(periods: List<VisibilityPeriod>): VisibilityPeriod? {
    val category = FROM_DARK_TO_BRIGHT.find { name -> periods.any { it.category == name } } ?: return null
    val stretches = mutableListOf<VisibilityPeriod>()
    for (period in periods.filter { it.category == category }) {
        val last = stretches.lastOrNull()
        if (last?.endUtc == period.startUtc) stretches[stretches.lastIndex] = last!!.copy(endUtc = period.endUtc) else stretches.add(period)
    }
    return stretches.maxBy { it.endUtc.epochSecond - it.startUtc.epochSecond }
}
