package com.weatherapp.libre

import com.weatherapp.theme.ColorPalette
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.databinding.ItemHourlyDividerBinding
import com.weatherapp.libre.databinding.ItemHourlyFooterBinding
import com.weatherapp.libre.databinding.ItemHourlyRowBinding
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class HourlyForecastAdapter(
    private var unitSystem: UnitSystem = UnitSystem.METRIC
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_ROW = 0
        private const val TYPE_DIVIDER = 1
        private const val TYPE_FOOTER = 2
    }

    private val items = mutableListOf<HourlyListItem>()
    private var allForecasts = listOf<HourlyForecast>()
    private var palette: ColorPalette? = null
    private var locationTimezone: String? = null
    private var expandedInstant: Instant? = null

    fun submitForecastData(
        forecasts: List<HourlyForecast>,
        timezone: String?,
        place: LocationItem? = null
    ) {
        allForecasts = forecasts
        locationTimezone = timezone

        val zoneId = try {
            if (!timezone.isNullOrEmpty()) ZoneId.of(timezone) else ZoneId.systemDefault()
        } catch (e: Exception) {
            ZoneId.systemDefault()
        }

        val now = Instant.now()
        val newItems = HourlyMapper.build36HourList(
            forecasts = allForecasts,
            now = now,
            zoneId = zoneId
        ).map {
            // The row "Now" stands for this moment, every other one for its hour
            if (place == null || it !is HourlyListItem.HourRow) {
                it
            } else {
                it.copy(isNight = isNightAt(place, if (it.isCurrentHour) now else it.forecast.time))
            }
        }

        val oldItems = ArrayList(items)
        items.clear()
        items.addAll(newItems)

        if (oldItems.isEmpty()) {
            notifyDataSetChanged()
        } else {
            dispatchDiff(oldItems, newItems)
        }
    }

    private fun dispatchDiff(oldItems: List<HourlyListItem>, newItems: List<HourlyListItem>) {
        val diffResult = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldItems.size
            override fun getNewListSize(): Int = newItems.size

            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                val oldItem = oldItems[oldItemPosition]
                val newItem = newItems[newItemPosition]
                return when {
                    oldItem is HourlyListItem.DayDivider && newItem is HourlyListItem.DayDivider -> oldItem.date == newItem.date
                    oldItem is HourlyListItem.HourRow && newItem is HourlyListItem.HourRow -> oldItem.forecast.time == newItem.forecast.time
                    oldItem is HourlyListItem.HorizonFooter && newItem is HourlyListItem.HorizonFooter -> true
                    else -> false
                }
            }

            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                val oldItem = oldItems[oldItemPosition]
                val newItem = newItems[newItemPosition]
                return oldItem == newItem
            }
        })
        diffResult.dispatchUpdatesTo(this)
    }

    fun setLocationTimezone(timezone: String?) {
        locationTimezone = timezone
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

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is HourlyListItem.HourRow -> TYPE_ROW
            is HourlyListItem.DayDivider -> TYPE_DIVIDER
            is HourlyListItem.HorizonFooter -> TYPE_FOOTER
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_ROW -> RowViewHolder(ItemHourlyRowBinding.inflate(inflater, parent, false).also { if (parent.context.hasMoreThanUsualLetters) stackHour(it) })
            TYPE_DIVIDER -> DividerViewHolder(ItemHourlyDividerBinding.inflate(inflater, parent, false))
            TYPE_FOOTER -> FooterViewHolder(ItemHourlyFooterBinding.inflate(inflater, parent, false))
            else -> throw IllegalArgumentException("Unknown viewType: $viewType")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is HourlyListItem.HourRow -> (holder as RowViewHolder).bind(item)
            is HourlyListItem.DayDivider -> (holder as DividerViewHolder).bind(item)
            is HourlyListItem.HorizonFooter -> (holder as FooterViewHolder).bind()
        }
    }

    override fun getItemCount(): Int = items.size

    inner class RowViewHolder(
        val binding: ItemHourlyRowBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: HourlyListItem.HourRow) {
            val forecast = item.forecast
            val context = binding.root.context

            val zoneId = try {
                if (!locationTimezone.isNullOrEmpty()) ZoneId.of(locationTimezone) else ZoneId.systemDefault()
            } catch (e: Exception) {
                ZoneId.systemDefault()
            }

            val timeText = if (item.isCurrentHour) {
                context.getString(R.string.label_now)
            } else {
                forecast.time.atZone(zoneId).format(timeFormatter(context))
            }
            binding.tvHourlyTime.text = timeText

            val code = forecast.weatherCode
            val iconRes = WeatherCodeUtils.conditionIconRes(code, item.isNight)
            binding.ivHourlyConditionIcon.setImageResource(iconRes)
            val conditionText = WeatherCodeUtils.getWeatherDescription(binding.root.context, code)
            binding.tvHourlyConditionText.text = conditionText

            val tempText = forecast.temperature?.let { UnitUtils.formatTemp(context, it, unitSystem) } ?: "——"
            binding.tvHourlyTemp.text = tempText

            val precipProb = forecast.precipitationProbability
            if (precipProb != null && precipProb > 0) {
                binding.layoutPrecip.visibility = View.VISIBLE
                binding.tvPrecipProb.text = UnitUtils.formatProbability(context, precipProb)
            } else {
                binding.layoutPrecip.visibility = View.GONE
            }

            val precipAmt = forecast.precipitation
            if (precipAmt != null && precipAmt > 0.0) {
                binding.tvHourlyPrecipPill.visibility = View.VISIBLE
                binding.tvHourlyPrecipPill.text = UnitUtils.formatPrecipitation(context, precipAmt, unitSystem)
            } else {
                binding.tvHourlyPrecipPill.visibility = View.GONE
            }

            val isExpanded = (expandedInstant == forecast.time)
            ExpandCollapseHelper.togglePanel(binding.layoutExpandedPanel, isExpanded, binding.cardHourlyRow)

            bindStatGrid(forecast)

            val p = palette
            if (p != null) {
                val isHighlighted = item.isCurrentHour
                binding.cardHourlyRow.setCardBackgroundColor(
                    if (isHighlighted) p.surfaceCardSecondary else p.surfaceCard
                )
                binding.cardHourlyRow.strokeColor = if (isHighlighted) p.brandPrimary else p.dividerColor
                val strokeWidthDp = if (isHighlighted) 2.5f else 1.0f
                binding.cardHourlyRow.strokeWidth = (strokeWidthDp * context.resources.displayMetrics.density).toInt()

                binding.tvHourlyTime.setTextColor(if (isHighlighted) p.brandPrimary else p.textPrimary)
                binding.tvHourlyConditionText.setTextColor(p.textSecondary)
                binding.tvHourlyTemp.setTextColor(p.textPrimary)
                binding.ivHourlyConditionIcon.setColorFilter(p.iconOnCard)
                binding.tvDroplet.setTextColor(p.brandPrimary)
                binding.tvPrecipProb.setTextColor(p.brandPrimary)
                binding.tvHourlyPrecipPill.setTextColor(p.precipitation)
                binding.tvHourlyPrecipPill.backgroundTintList = android.content.res.ColorStateList.valueOf(p.precipitationBg)

                binding.layoutExpandedPanel.setBackgroundColor(p.surfaceCardSecondary)
                ControlColours(p, p.surfaceCardSecondary).colourLabels(binding.layoutExpandedPanel)
                binding.tvStatFeelsLike.setTextColor(p.textPrimary)
                binding.tvStatWind.setTextColor(p.textPrimary)
                binding.tvStatHumidity.setTextColor(p.textPrimary)
                binding.tvStatDewPoint.setTextColor(p.textPrimary)
                binding.tvStatCloudCover.setTextColor(p.textPrimary)
                binding.tvStatVisibility.setTextColor(p.textPrimary)
                binding.tvStatUvIndex.setTextColor(p.textPrimary)
            }

            val precipSummary = precipProb?.takeIf { it > 0 }
                ?.let { context.resources.getQuantityString(R.plurals.hourly_precip_chance_description, it, it) }
            val spoken = listOfNotNull(timeText, conditionText, tempText, precipSummary).joinToString(", ")
            ExpandCollapseHelper.setupExpandableAccessibility(
                binding.cardHourlyRow,
                spoken,
                isExpanded
            )

            binding.cardHourlyRow.setOnClickListener {
                val pos = adapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    val newExpanded = if (expandedInstant == forecast.time) null else forecast.time
                    expandedInstant = newExpanded

                    ExpandCollapseHelper.togglePanel(binding.layoutExpandedPanel, newExpanded == forecast.time, binding.cardHourlyRow)
                    ExpandCollapseHelper.setupExpandableAccessibility(
                        binding.cardHourlyRow,
                        spoken,
                        newExpanded == forecast.time
                    )
                    notifyItemChanged(pos)
                }
            }
        }

        private fun bindStatGrid(forecast: HourlyForecast) {
            val context = binding.root.context
            val feelsLike = forecast.apparentTemperature
            if (feelsLike != null) {
                binding.boxFeelsLike.visibility = View.VISIBLE
                binding.tvStatFeelsLike.text = UnitUtils.formatTemp(context, feelsLike, unitSystem)
            } else {
                binding.boxFeelsLike.visibility = View.GONE
            }

            binding.boxWind.visibility = View.VISIBLE
            val baseWind = UnitUtils.formatWindSpeed(binding.root.context, forecast.windSpeed, unitSystem, forecast.windDirection)
            val gustVal = UnitUtils.formatWindGusts(context, forecast.windSpeed, forecast.windGusts, unitSystem)
            if (gustVal != null) {
                val gustInline = binding.root.context.getString(R.string.gusts_inline_format, gustVal)
                binding.tvStatWind.text = "$baseWind $gustInline"
            } else {
                binding.tvStatWind.text = baseWind
            }

            binding.boxHumidity.visibility = View.VISIBLE
            binding.tvStatHumidity.text = UnitUtils.formatHumidity(context, forecast.humidity)

            val dew = forecast.dewPoint
            if (dew != null) {
                binding.boxDewPoint.visibility = View.VISIBLE
                binding.tvStatDewPoint.text = UnitUtils.formatTemp(context, dew, unitSystem)
            } else {
                binding.boxDewPoint.visibility = View.GONE
            }

            binding.boxCloudCover.visibility = View.VISIBLE
            binding.tvStatCloudCover.text = UnitUtils.formatCloudCover(context, forecast.cloudCover)

            binding.boxVisibility.visibility = View.VISIBLE
            binding.tvStatVisibility.text = UnitUtils.formatVisibility(context, forecast.visibility, unitSystem)

            // A missing UV index shows as such; a real zero (night) keeps the box hidden.
            val uv = forecast.uvIndex
            if (uv == null || uv > 0.0) {
                binding.boxUvIndex.visibility = View.VISIBLE
                binding.tvStatUvIndex.text = UnitUtils.formatUvIndex(binding.root.context, uv)
            } else {
                binding.boxUvIndex.visibility = View.GONE
            }
        }
    }

    inner class DividerViewHolder(
        val binding: ItemHourlyDividerBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: HourlyListItem.DayDivider) {
            val pattern = binding.root.context.getString(R.string.date_pattern_short)
            binding.tvDividerLabel.text = item.date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
            val p = palette
            if (p != null) {
                binding.tvDividerLabel.setTextColor(p.textSecondary)
            }
        }
    }

    inner class FooterViewHolder(
        val binding: ItemHourlyFooterBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind() {
            binding.tvFooterMessage.setText(R.string.hourly_data_ends)
            val p = palette
            if (p != null) {
                binding.tvFooterMessage.setTextColor(p.textSecondary)
            }
        }
    }
}
