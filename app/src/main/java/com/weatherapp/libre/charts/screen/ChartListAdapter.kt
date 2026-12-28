// A chart as a list: a row for each hour, day or model with the words that a touch of the chart gives.
package com.weatherapp.libre.charts.screen

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.databinding.ItemChartHourBinding
import com.weatherapp.theme.ColorPalette

class ChartListAdapter(private val palette: ColorPalette) : RecyclerView.Adapter<ChartListAdapter.Row>() {

    private var rows: ChartRows? = null

    fun show(rows: ChartRows) {
        this.rows = rows
        notifyDataSetChanged()
    }

    class Row(val binding: ItemChartHourBinding) : RecyclerView.ViewHolder(binding.root)

    override fun getItemCount(): Int = rows?.count ?: 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Row {
        val binding = ItemChartHourBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        binding.tvChartHour.setTextColor(palette.textPrimary)
        binding.tvChartHourWords.setTextColor(palette.textPrimary)
        return Row(binding)
    }

    override fun onBindViewHolder(holder: Row, position: Int) {
        val rows = rows ?: return
        holder.binding.tvChartHour.text = rows.title(position)
        holder.binding.tvChartHourWords.text = rows.text(position)
    }
}
