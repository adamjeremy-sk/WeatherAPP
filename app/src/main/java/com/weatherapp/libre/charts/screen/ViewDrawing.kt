// Draws the open view of the charts: works it out off the main thread, shows it, and writes its list, its words and its panel.
package com.weatherapp.libre.charts.screen

import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.charts.ChartStore
import com.weatherapp.libre.databinding.ActivityChartsBinding
import com.weatherapp.theme.ColorPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [measure]: what is chosen at the moment of a drawing. */
class ViewDrawing(
    private val activity: ChartsActivity,
    private val binding: ActivityChartsBinding,
    palette: ColorPalette,
    private val units: UnitSystem,
    private val measure: () -> Measure
) {
    private val list = ChartListAdapter(palette)
    private val foot = ChartFoot(binding, palette)
    private val about = ChartAboutDialog(activity, palette)
    private val hint by lazy { ChartHint(ChartStore(activity.applicationContext)) }
    private var isHintNeeded = false
    private var drawing: Job? = null

    /** The view that is drawn, with what it was drawn from. Null while another one is worked out. */
    private var drawn: Pair<ChartsPage, ChartsState>? = null

    /** The panel is to be opened with the first drawing: it was open when the screen was built again. */
    var opensAbout = false
    val isAboutOpen: Boolean get() = about.isOpen

    init {
        binding.rvChartHours.layoutManager = LinearLayoutManager(activity)
        binding.rvChartHours.adapter = list
    }

    suspend fun readTheHint() {
        isHintNeeded = withContext(Dispatchers.IO) { !hint.wasFollowed() }
    }

    /** A newer call takes the place of an older one. */
    fun draw(page: ChartsPage, state: ChartsState) {
        if (drawn?.first != page) drawn = null
        drawing?.cancel()
        drawing = activity.lifecycleScope.launch {
            page.prepare(state)
            drawn = page to state
            write()
        }
    }

    /** Shows what was worked out, also when only the measure is another one. */
    fun write() {
        val (page, state) = drawn ?: return
        val words = wordsFor(state)
        page.show(measure(), words)
        list.show(page.rows(measure(), words))
        writeFoot()
    }

    private fun wordsFor(state: ChartsState) = ChartWords(activity, units, state.place.zone, state.today)

    /** Under the chart: what is picked, else the key; where it is all from; and what is missing. */
    private fun writeFoot() {
        val (page, state) = drawn ?: return
        val said = page.foot(measure(), wordsFor(state))
        foot.write(said, isHintNeeded)
        about.update(said.about)
        if (opensAbout) openAbout()
    }

    fun openAbout() {
        opensAbout = false
        val (page, state) = drawn ?: return
        about.open(page.foot(measure(), wordsFor(state)).about)
    }

    fun closeAbout() = about.close()

    /** A chart was tapped: from now on it is known how that is done. */
    fun followed() {
        if (isHintNeeded && drawn != null) {
            isHintNeeded = false
            activity.lifecycleScope.launch(Dispatchers.IO) { hint.follow() }
        }
        writeFoot()
    }

    fun scrollListToFirst() {
        val rows = drawn?.let { (page, state) -> page.rows(measure(), wordsFor(state)) } ?: return
        (binding.rvChartHours.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(rows.first, 0)
    }
}
