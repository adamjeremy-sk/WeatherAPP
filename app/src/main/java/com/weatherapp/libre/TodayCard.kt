// Fills the card at the top of the main screen, and its row, with the values of one day, or with dashes when there is no forecast.
package com.weatherapp.libre

import android.text.format.DateFormat
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.lunar.LunarCalculator
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.theme.ColorPalette
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class TodayCard(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val locationPreferences: LocationPreferences,
    private val astronomyManager: AstronomyDisplayManager
) {

    private val is24Hour: Boolean get() = DateFormat.is24HourFormat(activity)

    private fun view(id: Int): TextView? = binding.root.findViewById(id)

    /** The weather code of the icon and its place, to draw it again when the Sun has set or risen. */
    private var iconOf: Pair<Int?, LocationItem>? = null

    private fun drawIcon(moment: Instant) {
        val (code, place) = iconOf ?: return
        binding.root.findViewById<ImageView>(R.id.ivMainConditionIcon)?.setImageResource(
            WeatherCodeUtils.conditionIconRes(code, isNightAt(place, moment))
        )
    }

    /**
     * Shows [day] of [location]. [current] are the values measured at [moment]: now, or when an old forecast was fetched.
     * [isPresent]: they count as the present weather. [saysItsAge]: the header names only when the forecast is from.
     */
    fun show(
        day: DayForecast,
        current: CurrentData?,
        location: LocationItem,
        timezone: String?,
        moment: Instant,
        isPresent: Boolean,
        saysItsAge: Boolean
    ) {
        val unitSystem = locationPreferences.getUnitSystem()

        val currentTemp = current?.temperature
        // The code of a day is its worst weather: it belongs to the maximum of the day, not to the temperature of now
        val weatherCode: Int?
        if (currentTemp != null && day.isToday) {
            binding.tvCurrentTemp.text = UnitUtils.formatTempPrecise(activity, currentTemp, unitSystem)
            weatherCode = current.weatherCode ?: day.weatherCode
        } else {
            binding.tvCurrentTemp.text = UnitUtils.formatTemp(activity, day.tempMax, unitSystem)
            weatherCode = day.weatherCode
        }
        iconOf = weatherCode to location
        drawIcon(moment)
        binding.root.findViewById<ImageView>(R.id.ivMainConditionIcon)?.apply {
            setColorFilter(ColorPalette.forMode(locationPreferences.getThemeMode(), activity).iconOnCard)
        }
        binding.tvMainCondition.text = WeatherCodeUtils.getWeatherDescription(activity, weatherCode)
        showRow(if (saysItsAge) ageHeader(timezone, moment) else header(day, timezone, moment), isOfNow = isPresent && day.isToday)

        val apparentTemp = current?.apparentTemperature
        if (apparentTemp != null && WeatherDisplayManager.shouldShowFeelsLike(day.isToday, apparentTemp)) {
            binding.tvFeelsLike.text = activity.getString(R.string.feels_like_format, UnitUtils.formatTempPrecise(activity, apparentTemp, unitSystem))
            binding.tvFeelsLike.visibility = View.VISIBLE
        } else {
            binding.tvFeelsLike.visibility = View.GONE
        }

        view(R.id.tvDailyHigh)?.text = UnitUtils.formatTemp(activity, day.tempMax, unitSystem)
        view(R.id.tvDailyLow)?.text = UnitUtils.formatTemp(activity, day.tempMin, unitSystem)
        showDetails(day, current, unitSystem)

        val zoneId = astronomyManager.resolveZoneId(timezone)
        showSun(day.solarSummary, zoneId)
        // Noon, as on every page that shows the Moon of a date; today's is the Moon as it is now, however old the forecast is
        val now = Instant.now()
        val isDateToday = day.date == now.atZone(zoneId).toLocalDate()
        showMoon(if (isDateToday) now else day.date.atTime(12, 0).atZone(zoneId).toInstant(), location, zoneId)
    }

    /**
     * The row above the card: open it says [header], closed the temperature and the words of the card. When they are not
     * those of now, the header stands before them, so that an old forecast never looks like the present weather.
     */
    private fun showRow(header: String, isOfNow: Boolean) {
        val weather = listOf(binding.tvCurrentTemp.text, binding.tvMainCondition.text).filter { it.toString() != NO_VALUE }.joinToString(SEPARATOR).ifEmpty { NO_VALUE }
        val whenClosed = if (isOfNow) weather else header + SEPARATOR + weather
        astronomyManager.sections?.setCurrentFacts(factOf(whenClosed), factOf(header))
    }

    /** A screen reader does not hear the dashes. */
    private fun factOf(text: String) = SectionFact(text, spoken = text.split(SEPARATOR).filter { it != NO_VALUE }.joinToString(", "))

    private fun ageHeader(timezone: String?, moment: Instant): String {
        val time = moment.atZone(astronomyManager.resolveZoneId(timezone)).format(dateAndTimeFormatter(activity))
        return activity.getString(R.string.header_forecast_from, time)
    }

    /** Another minute of the present weather, or another date. */
    fun showTime(day: DayForecast, timezone: String?, moment: Instant) {
        drawIcon(moment)
        showRow(header(day, timezone, moment), isOfNow = day.isToday)
    }

    /** The date of [day] and, for the day it was at [moment], that time. */
    private fun header(day: DayForecast, timezone: String?, moment: Instant): String {
        val date = day.formattedDate.uppercase(Locale.getDefault())
        return if (day.isToday) {
            "$date • ${UnitUtils.formatLocationTime(timezone, is24Hour, moment)} • ${activity.getString(R.string.label_local_time)}"
        } else {
            date
        }
    }

    /** No value of any place: there is no forecast to show. */
    fun clear() {
        factOf(NO_VALUE).let { astronomyManager.sections?.setCurrentFacts(it, it) }
        binding.tvCurrentTemp.text = NO_VALUE
        binding.tvMainCondition.text = NO_VALUE
        binding.tvFeelsLike.visibility = View.GONE
        iconOf = null
        binding.root.findViewById<ImageView>(R.id.ivMainConditionIcon)?.setImageDrawable(null)
        for (id in VALUE_VIEWS) view(id)?.text = NO_VALUE
        for (id in NOTE_VIEWS) view(id)?.text = null
        binding.root.findViewById<View>(R.id.layoutMetricMoon)?.apply {
            setOnClickListener(null)
            isClickable = false
        }
    }

    private fun showDetails(day: DayForecast, current: CurrentData?, unitSystem: UnitSystem) {
        val windSpeed = current?.windSpeed ?: day.windSpeedMaxKmH
        val windGust = current?.windGusts ?: day.windGustsMaxKmH
        val gustVal = UnitUtils.formatWindGusts(activity, windSpeed, windGust, unitSystem)
        val humidity = current?.relativeHumidity?.toInt() ?: day.humidityPct

        view(R.id.tvWindSpeed)?.text = UnitUtils.formatWindSpeed(activity, windSpeed, unitSystem, current?.windDirection)
        view(R.id.tvWindGusts)?.text = gustVal?.let { activity.getString(R.string.gusts_secondary_format, it) }
        view(R.id.tvAqi)?.text = UnitUtils.formatAqi(activity, current?.airQualityIndex ?: day.airQualityIndex)
        view(R.id.tvHumidity)?.text =
            humidity?.let { activity.getString(R.string.humidity_label_format, it) } ?: UnitUtils.formatHumidity(activity, null)
        view(R.id.tvUvIndex)?.text = UnitUtils.formatUvIndex(activity, current?.uvIndex ?: day.uvIndexMax)
        view(R.id.tvVisibility)?.text = UnitUtils.formatVisibility(activity, current?.visibilityMeters ?: day.visibilityMeters, unitSystem)
    }

    private fun showSun(solar: SolarDaySummary?, zoneId: ZoneId) {
        fun time(instant: Instant?, noneRes: Int): String =
            if (instant != null) timeOfDay(activity, instant, zoneId) else activity.getString(noneRes)

        fun azimuth(degrees: Int?): String = degrees?.let { "$it° (${UnitUtils.getDegreesToCompass(activity, it.toDouble())})" } ?: "—"

        view(R.id.tvSunrise)?.text = time(solar?.sunrise, R.string.label_no_sunrise)
        view(R.id.tvSunset)?.text = time(solar?.sunset, R.string.label_no_sunset)
        view(R.id.tvSunriseAzimuth)?.text = activity.getString(R.string.label_rising_at, azimuth(solar?.sunriseAzimuthDegrees))
        view(R.id.tvSunsetAzimuth)?.text = activity.getString(R.string.label_setting_at, azimuth(solar?.sunsetAzimuthDegrees))
        view(R.id.tvTotalDaylight)?.text = solar?.daylightDurationMinutes?.let { daylightDuration(activity, it) } ?: NO_VALUE
    }

    private fun showMoon(moment: Instant, location: LocationItem, zoneId: ZoneId) {
        val formattedPhase = LunarCalculator.formatPhaseDisplay(LunarCalculator.phaseAt(moment), activity)
        view(R.id.tvMoonPhase)?.text = formattedPhase.phaseNameWithEmoji
        view(R.id.tvMoonCyclePercentage)?.text = formattedPhase.illuminationText

        val observer = Observer(location.latitude, location.longitude)
        binding.root.findViewById<View>(R.id.layoutMetricMoon)?.setOnClickListener {
            MoonPhaseDialog(activity, locationPreferences).show(moment, location, observer, zoneId, astronomyManager.currentHourlyCloudCoverMap)
        }
    }

    private companion object {
        const val NO_VALUE = "——"
        const val SEPARATOR = " • "

        val VALUE_VIEWS = listOf(
            R.id.tvDailyHigh, R.id.tvDailyLow, R.id.tvWindSpeed, R.id.tvAqi, R.id.tvHumidity, R.id.tvUvIndex, R.id.tvVisibility,
            R.id.tvSunrise, R.id.tvSunset, R.id.tvTotalDaylight, R.id.tvMoonPhase
        )

        /** The small lines under a value. */
        val NOTE_VIEWS = listOf(R.id.tvWindGusts, R.id.tvSunriseAzimuth, R.id.tvSunsetAzimuth, R.id.tvMoonCyclePercentage)
    }
}
