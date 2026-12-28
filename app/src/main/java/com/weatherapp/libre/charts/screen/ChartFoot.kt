// Writes under a chart what is picked or the key, where it is all from, and what is missing.
package com.weatherapp.libre.charts.screen

import android.graphics.Typeface
import android.view.View
import com.weatherapp.libre.WholeWordsTextView
import com.weatherapp.libre.databinding.ActivityChartsBinding
import com.weatherapp.theme.ColorPalette

class ChartFoot(private val binding: ActivityChartsBinding, private val palette: ColorPalette) {

    private val density = binding.root.resources.displayMetrics.density

    init {
        binding.tvChartNotes.setTextColor(palette.textSecondary)
        binding.tvChartTroubles.setTextColor(palette.textPrimary)
    }

    fun write(foot: Foot) {
        binding.flowChartWords.removeAllViews()
        foot.words.forEach(::add)
        binding.tvChartNotes.text = foot.notes.joinToString(" ")
        binding.tvChartTroubles.text = foot.troubles.joinToString("\n")
        binding.tvChartTroubles.visibility = if (foot.troubles.isEmpty()) View.GONE else View.VISIBLE
        binding.btnChartTryAgain.visibility = if (foot.canTryAgain) View.VISIBLE else View.GONE
    }

    private fun add(word: FootWord) {
        val view = WholeWordsTextView(binding.root.context)
        view.text = word.text
        view.textSize = WORD_SP
        view.setTextColor(if (word.isStrong) palette.textPrimary else palette.textSecondary)
        if (word.isStrong) view.typeface = Typeface.DEFAULT_BOLD
        view.compoundDrawablePadding = (KEY_GAP_DP * density).toInt()
        word.sample?.let { view.setCompoundDrawablesRelativeWithIntrinsicBounds(KeySample(it, palette.chart, density), null, null, null) }
        binding.flowChartWords.addView(view)
    }

    private companion object {
        const val WORD_SP = 14f
        const val KEY_GAP_DP = 6
    }
}
