// Writes the one line under a chart: what is picked or the key, and in a few words what is missing.
package com.weatherapp.libre.charts.screen

import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.WholeWordsTextView
import com.weatherapp.libre.databinding.ActivityChartsBinding
import com.weatherapp.theme.ColorPalette

class ChartFoot(private val binding: ActivityChartsBinding, private val palette: ColorPalette) {

    private val flow = binding.flowChartWords
    private val density = binding.root.resources.displayMetrics.density

    init {
        ControlColours(palette, palette.background).colourAll(binding.layoutChartTroubles)
        binding.tvChartTroubles.setTextColor(palette.textPrimary)
        binding.btnChartAbout.setColorFilter(palette.textPrimary)
        binding.btnChartListAbout.setColorFilter(palette.textPrimary)
    }

    private var written: Any? = null

    /**
     * The hint how a chart is used is left out where [isHintNeeded] is false. The same words again are not written again: a screen
     * reader would say them with every answer that comes.
     */
    fun write(foot: Foot, isHintNeeded: Boolean) {
        val new = listOf(foot.words.filter { isHintNeeded || !it.isHint }.map { listOf(it.text, it.sample, it.isStrong, it.isExtra) }, foot.troubles.lines, foot.troubles.canTryAgain, foot.about.isEmpty(), flow.width)
        if (new == written) return
        written = new
        // What is missing stands after the words, and stays there
        flow.removeViews(0, flow.childCount - 1)
        val troubles = foot.troubles
        binding.tvChartTroubles.text = troubles.lines.joinToString("\n")
        binding.tvChartTroubles.visibility = if (troubles.lines.isEmpty()) View.GONE else View.VISIBLE
        binding.btnChartTryAgain.visibility = if (troubles.canTryAgain) View.VISIBLE else View.GONE
        binding.layoutChartTroubles.visibility = binding.tvChartTroubles.visibility

        val words = foot.words.filter { isHintNeeded || !it.isHint }
        val (extra, needed) = words.filterNot { it.isSpoken }.partition { it.isExtra }
        // In the middle of the line beside a button, which is higher than they are
        val leastHeight = if (troubles.canTryAgain) binding.btnChartTryAgain.minHeight else 0
        for (word in needed) add(word, leastHeight)
        val height = heightOfTheWords()
        for (word in extra) {
            add(word, leastHeight)
            if (heightOfTheWords() > height) flow.removeViewAt(flow.childCount - 2)
        }
        flow.contentDescription = words.joinToString(", ") { it.text }.takeIf { words.size > flow.childCount - 1 }
        binding.btnChartAbout.visibility = if (foot.about.isEmpty()) View.INVISIBLE else View.VISIBLE
        binding.btnChartListAbout.visibility = binding.btnChartAbout.visibility
    }

    private fun heightOfTheWords(): Int = flow.run {
        measure(View.MeasureSpec.makeMeasureSpec(width, if (width > 0) View.MeasureSpec.EXACTLY else View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.UNSPECIFIED)
        measuredHeight
    }

    private fun add(word: FootWord, leastHeight: Int) {
        val view = WholeWordsTextView(binding.root.context)
        view.text = word.text
        view.textSize = WORD_SP
        view.minHeight = leastHeight
        view.gravity = Gravity.CENTER_VERTICAL
        view.setTextColor(if (word.isStrong) palette.textPrimary else palette.textSecondary)
        if (word.isStrong) view.typeface = Typeface.DEFAULT_BOLD
        view.compoundDrawablePadding = (KEY_GAP_DP * density).toInt()
        word.sample?.let { view.setCompoundDrawablesRelativeWithIntrinsicBounds(KeySample(it, palette.chart, density), null, null, null) }
        flow.addView(view, flow.childCount - 1)
    }

    private companion object {
        const val WORD_SP = 14f
        const val KEY_GAP_DP = 6
    }
}
