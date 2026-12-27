package com.weatherapp.libre

import com.weatherapp.theme.ColorPalette
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.databinding.ItemDarkSkyWindowBinding
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class DarkSkyWindowAdapter : RecyclerView.Adapter<DarkSkyWindowAdapter.ViewHolder>() {

    private val items = mutableListOf<DarkSkyWindow>()
    private var isMultiNight: Boolean = false
    private var zoneId: ZoneId = ZoneId.systemDefault()
    private var palette: ColorPalette? = null

    fun submitList(newItems: List<DarkSkyWindow>, isMultiNight: Boolean, zoneId: ZoneId) {
        items.clear()
        items.addAll(newItems)
        this.isMultiNight = isMultiNight
        this.zoneId = zoneId
        notifyDataSetChanged()
    }

    fun setPalette(newPalette: ColorPalette) {
        palette = newPalette
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemDarkSkyWindowBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        if (parent.context.hasLargeLetters) {
            stackUnder(binding.tvWindowQuality.parent as LinearLayout, binding.tvWindowTimeRange.parent as LinearLayout)
        }
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(
        private val binding: ItemDarkSkyWindowBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: DarkSkyWindow) {
            val context = binding.root.context
            val shownStart = AstroDisplayTime.nearestMinute(item.startUtc).atZone(zoneId)
            val startLocal = unbroken(timeOfDay(context, item.startUtc, zoneId))
            val endLocal = unbroken(timeOfDay(context, item.endUtc, zoneId))

            binding.tvWindowTimeRange.text = "$startLocal – $endLocal"
            binding.tvWindowMoonStatus.text = item.getLocalizedMoonStatus(context)
            binding.tvWindowQuality.text = item.getLocalizedQualityLabel(context)

            val durationText = shortDuration(context, item.durationMinutes)
            val indexText = context.getString(R.string.dark_sky_interference_index, item.interferenceIndex)
            binding.tvWindowDuration.text = "$durationText • $indexText"

            if (isMultiNight) {
                val dateFmt = DateTimeFormatter.ofPattern(binding.root.context.getString(R.string.date_pattern_short), Locale.getDefault())
                binding.tvWindowDateHeader.text = shownStart.format(dateFmt).uppercase(Locale.getDefault())
                binding.tvWindowDateHeader.visibility = View.VISIBLE
            } else {
                binding.tvWindowDateHeader.visibility = View.GONE
            }

            val p = palette
            if (p != null) {
                binding.root.setCardBackgroundColor(p.surfaceCard)
                binding.root.strokeColor = p.dividerColor

                binding.tvWindowTimeRange.setTextColor(p.textPrimary)
                binding.tvWindowMoonStatus.setTextColor(p.textSecondary)
                binding.tvWindowDuration.setTextColor(p.textSecondary)
                binding.tvWindowDateHeader.setTextColor(p.brandPrimary)
                binding.ivWindowIcon.setColorFilter(p.iconOnCard)

                val qualityColor = when (item.qualityLabel) {
                    "Excellent" -> p.brandPrimary
                    "Good" -> p.brandPrimary
                    "Moderate" -> p.alertModerate
                    else -> p.alertSevere
                }
                binding.tvWindowQuality.setTextColor(readableOn(p.surfaceCardSecondary, qualityColor, p.textPrimary))
                binding.tvWindowQuality.colourGround(p.surfaceCardSecondary, p)
            }
        }
    }
}
