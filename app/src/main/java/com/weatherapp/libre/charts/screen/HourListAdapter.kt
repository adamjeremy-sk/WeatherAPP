// The hours chart as a list: a row for each hour with the words that a touch of the chart gives.
package com.weatherapp.libre.charts.screen

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.databinding.ItemChartHourBinding
import com.weatherapp.theme.ColorPalette

class HourListAdapter(private val palette: ColorPalette) : RecyclerView.Adapter<HourListAdapter.Row>() {

    private var hours: List<ChartHour> = emptyList()
    private var measure = Measure.TEMPERATURE
    private var words: ChartWords? = null

    fun show(table: HoursTable, measure: Measure, words: ChartWords) {
        hours = table.hours
        this.measure = measure
        this.words = words
        notifyDataSetChanged()
    }

    class Row(val binding: ItemChartHourBinding) : RecyclerView.ViewHolder(binding.root)

    override fun getItemCount(): Int = if (words == null) 0 else hours.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Row {
        val binding = ItemChartHourBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        binding.tvChartHour.setTextColor(palette.textPrimary)
        binding.tvChartHourWords.setTextColor(palette.textPrimary)
        return Row(binding)
    }

    override fun onBindViewHolder(holder: Row, position: Int) {
        val words = words ?: return
        val hour = hours[position]
        holder.binding.tvChartHour.text = words.dayAndTime(hour.time)
        holder.binding.tvChartHourWords.text = words.about(hour, measure).joinToString(" • ") { it.text }
    }
}
