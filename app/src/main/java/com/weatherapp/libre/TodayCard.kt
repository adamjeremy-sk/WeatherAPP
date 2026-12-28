// Fills the current weather of the main page with the values of one day, or with dashes when there is no forecast.
package com.weatherapp.libre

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

/** Stands where there is no value. */
internal const val NO_VALUE = "——"

class TodayCard(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val locationPreferences: LocationPreferences,
    private val astronomyManager: AstronomyDisplayManager
) {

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
     * [isPresent]: they count as the present weather; if not, it says when the forecast is from.
     */
    fun show(
        day: DayForecast,
        current: CurrentData?,
        location: LocationItem,
        timezone: String?,
        moment: Instant,
        isPresent: Boolean
    ) {
        val unitSystem = locationPreferences.getUnitSystem()

        val currentTemp = current?.temperature
        // The code of a day is its worst weather: it belongs to the maximum of the day, not to the temperature of now
        val weatherCode: Int?
        if (currentTemp != null && day.isToday) {
            binding.tvCurrentTemp.write(UnitUtils.formatTempPrecise(activity, currentTemp, unitSystem))
            weatherCode = current.weatherCode ?: day.weatherCode
        } else {
            binding.tvCurrentTemp.write(UnitUtils.formatTemp(activity, day.tempMax, unitSystem))
            weatherCode = day.weatherCode
        }
        iconOf = weatherCode to location
        drawIcon(moment)
        binding.root.findViewById<ImageView>(R.id.ivMainConditionIcon)?.apply {
            setColorFilter(ColorPalette.forMode(locationPreferences.getThemeMode(), activity).iconOnCard)
        }
        binding.tvMainCondition.write(WeatherCodeUtils.getWeatherDescription(activity, weatherCode))
        showAge(if (isPresent) null else ageOf(day, timezone, moment))

        val apparentTemp = current?.apparentTemperature
        if (apparentTemp != null && WeatherDisplayManager.shouldShowFeelsLike(day.isToday, apparentTemp)) {
            binding.tvFeelsLike.write(activity.getString(R.string.feels_like_format, UnitUtils.formatTempPrecise(activity, apparentTemp, unitSystem)))
            binding.tvFeelsLike.visibility = View.VISIBLE
        } else {
            binding.tvFeelsLike.visibility = View.GONE
        }

        letAirQualityStepBack(false)
        view(R.id.tvDailyHigh)?.write(UnitUtils.formatTemp(activity, day.tempMax, unitSystem))
        view(R.id.tvDailyLow)?.write(UnitUtils.formatTemp(activity, day.tempMin, unitSystem))
        showDetails(day, current, unitSystem)

        val zoneId = astronomyManager.resolveZoneId(timezone)
        showSun(day.solarSummary, zoneId)
        // Noon, as on every page that shows the Moon of a date; today's is the Moon as it is now, however old the forecast is
        val now = Instant.now()
        val isDateToday = day.date == now.atZone(zoneId).toLocalDate()
        showMoon(if (isDateToday) now else day.date.atTime(12, 0).atZone(zoneId).toInstant(), location, zoneId)
    }

    /**
     * Shows [hour] of the forecast, at [moment] of [day], as if it were now; [PlaceClock] says that it is a forecast. Null, where the forecast
     * has no such hour: dashes. The air quality is known for now alone, so it steps back.
     */
    fun showHour(hour: HourlyForecast?, day: DayForecast?, location: LocationItem, zoneId: ZoneId?, moment: Instant) {
        val unitSystem = locationPreferences.getUnitSystem()
        fun degrees(celsius: Double?) = celsius?.let { UnitUtils.formatTempPrecise(activity, it, unitSystem) }
        // The clock says for when this is. The line of an old forecast keeps its room, so that nothing moves when it goes and comes
        if (binding.tvForecastAge.visibility == View.VISIBLE) binding.tvForecastAge.visibility = View.INVISIBLE
        binding.tvCurrentTemp.write(degrees(hour?.temperature) ?: NO_VALUE)
        binding.tvMainCondition.write(hour?.weatherCode?.let { WeatherCodeUtils.getWeatherDescription(activity, it) } ?: NO_VALUE)
        iconOf = hour?.weatherCode?.let { it to location }
        if (iconOf == null) binding.ivMainConditionIcon.setImageDrawable(null) else drawIcon(moment)
        binding.tvFeelsLike.write(degrees(hour?.apparentTemperature)?.let { activity.getString(R.string.feels_like_format, it) })
        binding.tvFeelsLike.visibility = if (hour?.apparentTemperature != null) View.VISIBLE else View.GONE

        view(R.id.tvWindSpeed)?.write(UnitUtils.formatWindSpeed(activity, hour?.windSpeed, unitSystem, hour?.windDirection))
        view(R.id.tvWindGusts)?.write(
            UnitUtils.formatWindGusts(activity, hour?.windSpeed, hour?.windGusts, unitSystem)?.let { activity.getString(R.string.gusts_secondary_format, it) }
        )
        view(R.id.tvHumidity)?.write(
            hour?.humidity?.let { activity.getString(R.string.humidity_label_format, it) } ?: UnitUtils.formatHumidity(activity, null)
        )
        view(R.id.tvUvIndex)?.write(UnitUtils.formatUvIndex(activity, hour?.uvIndex))
        view(R.id.tvVisibility)?.write(UnitUtils.formatVisibility(activity, hour?.visibility, unitSystem))
        view(R.id.tvAqi)?.write(NO_VALUE)
        letAirQualityStepBack(true)

        if (day == null || zoneId == null) return
        view(R.id.tvDailyHigh)?.write(UnitUtils.formatTemp(activity, day.tempMax, unitSystem))
        view(R.id.tvDailyLow)?.write(UnitUtils.formatTemp(activity, day.tempMin, unitSystem))
        showSun(day.solarSummary, zoneId)
        showMoon(moment, location, zoneId)
    }

    /** The humidity in the same place stays: the forecast has it. */
    private fun letAirQualityStepBack(isBack: Boolean) {
        for (id in listOf(R.id.ivAqiIcon, R.id.tvAqiName, R.id.tvAqi)) binding.root.findViewById<View>(id).alpha = if (isBack) STEPPED_BACK else 1f
    }

    /** The clock and the globe show the present, so an old forecast says above its temperature when it is from. */
    private fun showAge(text: String?) {
        binding.tvForecastAge.write(text)
        binding.tvForecastAge.visibility = if (text != null) View.VISIBLE else View.GONE
    }

    /** Without a time where the forecast does not tell when it was fetched: then [day] is its first day. */
    private fun ageOf(day: DayForecast, timezone: String?, moment: Instant): String {
        val time = moment.atZone(astronomyManager.resolveZoneId(timezone)).format(dateAndTimeFormatter(activity))
        return activity.getString(R.string.header_forecast_from, if (day.isToday) time else day.formattedDate)
    }

    /** Another minute of the present weather: the Sun may have set. */
    fun showMinute(moment: Instant) = drawIcon(moment)

    /** No value of any place: there is no forecast to show. */
    fun clear() {
        showAge(null)
        letAirQualityStepBack(false)
        binding.tvCurrentTemp.write(NO_VALUE)
        binding.tvMainCondition.write(NO_VALUE)
        binding.tvFeelsLike.visibility = View.GONE
        iconOf = null
        binding.root.findViewById<ImageView>(R.id.ivMainConditionIcon)?.setImageDrawable(null)
        for (id in VALUE_VIEWS) view(id)?.write(NO_VALUE)
        for (id in NOTE_VIEWS) view(id)?.write(null)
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

        view(R.id.tvWindSpeed)?.write(UnitUtils.formatWindSpeed(activity, windSpeed, unitSystem, current?.windDirection))
        view(R.id.tvWindGusts)?.write(gustVal?.let { activity.getString(R.string.gusts_secondary_format, it) })
        view(R.id.tvAqi)?.write(UnitUtils.formatAqi(activity, current?.airQualityIndex ?: day.airQualityIndex))
        view(R.id.tvHumidity)?.write(
            humidity?.let { activity.getString(R.string.humidity_label_format, it) } ?: UnitUtils.formatHumidity(activity, null)
        )
        view(R.id.tvUvIndex)?.write(UnitUtils.formatUvIndex(activity, current?.uvIndex ?: day.uvIndexMax))
        view(R.id.tvVisibility)?.write(UnitUtils.formatVisibility(activity, current?.visibilityMeters ?: day.visibilityMeters, unitSystem))
    }

    private fun showSun(solar: SolarDaySummary?, zoneId: ZoneId) {
        fun time(instant: Instant?, noneRes: Int): String =
            if (instant != null) timeOfDay(activity, instant, zoneId) else activity.getString(noneRes)

        fun azimuth(degrees: Int?): String = degrees?.let { "$it° (${UnitUtils.getDegreesToCompass(activity, it.toDouble())})" } ?: "—"

        view(R.id.tvSunrise)?.write(time(solar?.sunrise, R.string.label_no_sunrise))
        view(R.id.tvSunset)?.write(time(solar?.sunset, R.string.label_no_sunset))
        view(R.id.tvSunriseAzimuth)?.write(activity.getString(R.string.label_rising_at, azimuth(solar?.sunriseAzimuthDegrees)))
        view(R.id.tvSunsetAzimuth)?.write(activity.getString(R.string.label_setting_at, azimuth(solar?.sunsetAzimuthDegrees)))
        view(R.id.tvTotalDaylight)?.write(solar?.daylightDurationMinutes?.let { daylightDuration(activity, it) } ?: NO_VALUE)
    }

    private fun showMoon(moment: Instant, location: LocationItem, zoneId: ZoneId) {
        val formattedPhase = LunarCalculator.formatPhaseDisplay(LunarCalculator.phaseAt(moment), activity)
        view(R.id.tvMoonPhase)?.write(formattedPhase.phaseNameWithEmoji)
        view(R.id.tvMoonCyclePercentage)?.write(formattedPhase.illuminationText)

        val observer = Observer(location.latitude, location.longitude)
        binding.root.findViewById<View>(R.id.layoutMetricMoon)?.setOnClickListener {
            MoonPhaseDialog(activity, locationPreferences).show(moment, location, observer, zoneId, astronomyManager.currentHourlyCloudCoverMap)
        }
    }

    private companion object {
        const val STEPPED_BACK = 0.4f

        val VALUE_VIEWS = listOf(
            R.id.tvDailyHigh, R.id.tvDailyLow, R.id.tvWindSpeed, R.id.tvAqi, R.id.tvHumidity, R.id.tvUvIndex, R.id.tvVisibility,
            R.id.tvSunrise, R.id.tvSunset, R.id.tvTotalDaylight, R.id.tvMoonPhase
        )

        /** The small lines under a value. */
        val NOTE_VIEWS = listOf(R.id.tvWindGusts, R.id.tvSunriseAzimuth, R.id.tvSunsetAzimuth, R.id.tvMoonCyclePercentage)
    }
}
