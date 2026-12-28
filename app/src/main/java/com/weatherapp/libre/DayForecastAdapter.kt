package com.weatherapp.libre

import com.weatherapp.theme.ColorPalette
import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.databinding.ItemDayForecastBinding
import com.weatherapp.libre.lunar.MoonEvent
import com.weatherapp.libre.lunar.getEmoji
import com.weatherapp.libre.lunar.getNameRes
import java.time.ZoneId
import kotlin.math.roundToInt

class DayForecastAdapter(
    private var unitSystem: UnitSystem = UnitSystem.METRIC
) : RecyclerView.Adapter<DayForecastAdapter.ViewHolder>() {

    private val items = mutableListOf<DayForecast>()
    private var palette: ColorPalette? = null
    private var currentLocation: LocationItem? = null
    private var locationTimezone: String? = null

    /** With a payload, so that a row that is already shown keeps its place and only its Moon lines change. */
    private val moons = DayMoons { notifyItemRangeChanged(0, itemCount, MOON_IS_THERE) }

    fun submitList(newList: List<DayForecast>) {
        items.clear()
        items.addAll(newList)
        loadMoons()
        notifyDataSetChanged()
    }

    fun setLocation(location: LocationItem, timezone: String? = null) {
        currentLocation = location
        locationTimezone = timezone
        loadMoons()
        notifyDataSetChanged()
    }

    /** When the screen closes. */
    fun stop() = moons.stop()

    private fun loadMoons() {
        val location = currentLocation ?: return
        moons.load(items.map { it.date }, location, placeZone())
    }

    private fun placeZone(): ZoneId = try {
        if (!locationTimezone.isNullOrEmpty()) ZoneId.of(locationTimezone) else ZoneId.systemDefault()
    } catch (e: Exception) {
        ZoneId.systemDefault()
    }

    fun setUnitSystem(newUnitSystem: UnitSystem) {
        if (unitSystem != newUnitSystem) {
            unitSystem = newUnitSystem
            notifyDataSetChanged()
        }
    }

    fun setPalette(newPalette: ColorPalette) {
        palette = newPalette
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemDayForecastBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        if (parent.context.hasLargerLetters) stackDay(binding)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int, payloads: List<Any>) {
        if (payloads.isEmpty()) onBindViewHolder(holder, position) else holder.bindMoon(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(
        private val binding: ItemDayForecastBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: DayForecast) {
            val label = dayLabel(binding.root.context, item)
            binding.tvDayName.text = label
            binding.tvDayDate.text = item.formattedDate
            val iconRes = WeatherCodeUtils.conditionIconRes(item.weatherCode)
            binding.ivWeatherIcon.setImageResource(iconRes)
            val localizedDesc = WeatherCodeUtils.getWeatherDescription(binding.root.context, item.weatherCode)
            binding.tvWeatherDesc.text = localizedDesc

            binding.tvTempHigh.text = UnitUtils.formatTemp(binding.root.context, item.tempMax, unitSystem)
            binding.tvTempMin.text = UnitUtils.formatTemp(binding.root.context, item.tempMin, unitSystem)

            val p = palette
            if (p != null) {
                binding.cardDay.setCardBackgroundColor(p.surfaceCard)
                binding.cardDay.strokeColor = p.dividerColor
                binding.tvDayName.setTextColor(p.textPrimary)
                binding.tvDayDate.setTextColor(p.textSecondary)
                binding.ivWeatherIcon.setColorFilter(p.iconOnCard)
                binding.tvWeatherDesc.setTextColor(p.textSecondary)
                binding.tvTempHigh.setTextColor(p.tempHigh)
                binding.tvTempMin.setTextColor(p.tempLow)
                binding.tvTempHigh.backgroundTintList = android.content.res.ColorStateList.valueOf(p.tempHighBg)
                binding.tvTempMin.backgroundTintList = android.content.res.ColorStateList.valueOf(p.tempLowBg)
                binding.layoutExpandedDetails.setBackgroundColor(p.surfaceCardSecondary)
                ControlColours(p, p.surfaceCardSecondary).colourLabels(binding.layoutExpandedDetails)
                binding.tvExpandedMoonPhase.setTextColor(p.textPrimary)
                binding.tvExpandedDaylight.setTextColor(p.textPrimary)
                binding.tvExpandedSunriseSunset.setTextColor(p.textPrimary)
                binding.tvExpandedWindUv.setTextColor(p.textPrimary)
                binding.tvExpandedPrecipSum.setTextColor(p.textPrimary)
                binding.tvExpandedPrecipProb.setTextColor(p.textPrimary)
                binding.tvExpandedSunAzimuth.setTextColor(p.textPrimary)
                binding.tvExpandedMoonAzimuth.setTextColor(p.textPrimary)
            }

            val zoneId = placeZone()
            val context = binding.root.context

            // Populate Expanded Section Data via SolarDaySummary
            val solar = item.solarSummary

            val durationMins = solar?.daylightDurationMinutes
            binding.tvExpandedDaylight.text = if (durationMins != null) daylightDuration(context, durationMins) else "——"

            fun formatInst(inst: java.time.Instant?): String {
                if (inst == null) return "——"
                return timeOfDay(context, inst, zoneId)
            }

            val srStr = formatInst(solar?.sunrise)
            val ssStr = formatInst(solar?.sunset)
            binding.tvExpandedSunriseSunset.text = "$srStr / $ssStr"

            val windVal = UnitUtils.formatWindSpeed(context, item.windSpeedMaxKmH, unitSystem, item.windDirectionDominant)
            val windLine = context.getString(R.string.wind_line_format, windVal)
            val gustVal = UnitUtils.formatWindGusts(context, item.windSpeedMaxKmH, item.windGustsMaxKmH, unitSystem)
            if (gustVal != null) {
                val gustsLine = context.getString(R.string.gusts_line_format, gustVal)
                binding.tvExpandedWindUv.text = joinTwoLines(windLine, gustsLine)
            } else {
                binding.tvExpandedWindUv.text = windLine
            }

            binding.tvExpandedPrecipSum.text = UnitUtils.formatPrecipitation(context, item.precipitationSumMm, unitSystem)
            binding.tvExpandedPrecipProb.text = UnitUtils.formatProbability(context, item.precipitationProbabilityMax)

            val srAz = solar?.sunriseAzimuthDegrees
            val ssAz = solar?.sunsetAzimuthDegrees
            val srAzText = if (srAz != null) "$srAz° (${UnitUtils.getDegreesToCompass(context, srAz.toDouble())})" else context.getString(R.string.azimuth_unavailable)
            val ssAzText = if (ssAz != null) "$ssAz° (${UnitUtils.getDegreesToCompass(context, ssAz.toDouble())})" else context.getString(R.string.azimuth_unavailable)
            val sunRiseLine = context.getString(R.string.position_rise_format, srAzText)
            val sunSetLine = context.getString(R.string.position_set_format, ssAzText)
            binding.tvExpandedSunAzimuth.text = joinTwoLines(sunRiseLine, sunSetLine)

            bindMoon(item)

            ExpandCollapseHelper.togglePanel(binding.layoutExpandedDetails, item.isExpanded, binding.cardDay)
            ExpandCollapseHelper.setupExpandableAccessibility(
                binding.cardDay,
                "$label, ${item.formattedDate}, $localizedDesc",
                item.isExpanded
            )

            binding.cardDay.setOnClickListener {
                val pos = adapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    item.isExpanded = !item.isExpanded
                    ExpandCollapseHelper.togglePanel(binding.layoutExpandedDetails, item.isExpanded, binding.cardDay)
                    ExpandCollapseHelper.setupExpandableAccessibility(
                        binding.cardDay,
                        "$label, ${item.formattedDate}, $localizedDesc",
                        item.isExpanded
                    )
                    notifyItemChanged(pos)
                }
            }
        }

        /** Phase, moonrise and moonset of the day; dashes until they are calculated. */
        fun bindMoon(item: DayForecast) {
            val context = binding.root.context
            val moon = moons[item.date]
            if (moon == null) {
                binding.tvExpandedMoonPhase.text = context.getString(R.string.position_unavailable)
                binding.tvExpandedMoonAzimuth.text = context.getString(R.string.position_unavailable)
                return
            }
            val category = moon.phase.phaseCategory
            val percent = (moon.phase.illuminationFraction * 100).roundToInt()
            binding.tvExpandedMoonPhase.text = "${context.getString(category.getNameRes())} ${category.getEmoji()} (${context.getString(R.string.value_percent, percent)})"

            val riseLine = moon.rise?.let { context.getString(R.string.position_rise_format, timeAndDirection(context, it)) }
                ?: context.getString(R.string.position_no_rise)
            val setLine = moon.set?.let { context.getString(R.string.position_set_format, timeAndDirection(context, it)) }
                ?: context.getString(R.string.position_no_set)
            binding.tvExpandedMoonAzimuth.text = joinTwoLines(riseLine, setLine)
        }

        private fun timeAndDirection(context: Context, event: MoonEvent): String {
            val time = timeOfDay(context, event.instantUtc, placeZone())
            return "$time (${event.azimuthDegrees.toInt()}° ${UnitUtils.getDegreesToCompass(context, event.azimuthDegrees)})"
        }
    }

    companion object {
        private const val MOON_IS_THERE = "moon"

        fun joinTwoLines(line1: String, line2: String): String {
            return "$line1\n$line2"
        }
    }
}
