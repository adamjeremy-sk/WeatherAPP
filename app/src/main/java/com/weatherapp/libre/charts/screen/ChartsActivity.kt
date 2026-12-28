// The charts screen, on its side: the place of the open tab, what is drawn, and the words under it. For now with the hours alone.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.SystemBarContrastHelper
import com.weatherapp.libre.ThemeManager
import com.weatherapp.libre.WeatherRepository
import com.weatherapp.libre.WholeWordsTextView
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.ChartsRepository
import com.weatherapp.libre.databinding.ActivityChartsBinding
import com.weatherapp.theme.ColorPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.temporal.ChronoUnit

class ChartsActivity : AppCompatActivity() {

    /** A test puts its own here before onCreate. */
    internal var clock: () -> Instant = Instant::now
    internal var charts: ChartsRepository? = null

    private lateinit var binding: ActivityChartsBinding
    private lateinit var preferences: LocationPreferences
    private lateinit var palette: ColorPalette
    private lateinit var list: HourListAdapter

    private var measure = Measure.TEMPERATURE
    private var isList = false
    private var writtenWith24Hours = false

    private var place: ChartPlace? = null
    private var model = ForecastModel.GEM
    private var loader: HoursLoader? = null
    private var bands: List<LightBand> = emptyList()
    private var table: HoursTable? = null
    private var loadedAt: Instant = Instant.EPOCH
    private var drawing: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        preferences = LocationPreferences(this)
        AppCompatDelegate.setDefaultNightMode(ThemeManager.nightModeFor(preferences.getThemeMode()))
        super.onCreate(savedInstanceState)
        turnToItsSide()
        writtenWith24Hours = DateFormat.is24HourFormat(this)
        enableEdgeToEdge()
        binding = ActivityChartsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            val taken = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.setPadding(taken.left, taken.top, taken.right, taken.bottom)
            insets
        }
        savedInstanceState?.let(::restore)
        setUp()
        lifecycleScope.launch { findThePlace() }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { keepTime() } }
    }

    /** A phone lies on its side; a tablet or an unfolded phone stays as it is held. */
    private fun turnToItsSide() {
        val isPhone = resources.configuration.smallestScreenWidthDp < SMALLEST_TABLET_DP
        requestedOrientation = if (isPhone) ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        turnToItsSide()
    }

    override fun onResume() {
        super.onResume()
        // As on the main page: Android does not build a screen again for this setting
        if (DateFormat.is24HourFormat(this) != writtenWith24Hours) recreate()
    }

    // The screen

    private fun setUp() {
        palette = ColorPalette.forMode(preferences.getThemeMode(), this)
        binding.root.setBackgroundColor(palette.background)
        SystemBarContrastHelper.updateSystemBarContrast(this, palette.background)
        binding.btnChartsBack.setColorFilter(palette.textPrimary)
        binding.btnChartsBack.setOnClickListener { finish() }
        binding.tvChartsPlace.setTextColor(palette.textPrimary)
        binding.tvChartNotes.setTextColor(palette.textSecondary)
        binding.tvChartTroubles.setTextColor(palette.textPrimary)

        val colours = ControlColours(palette, palette.background)
        colours.colourAll(binding.layoutChartButtons)
        colours.colourAll(binding.layoutChartList)
        for (button in listOf(binding.btnTemperature, binding.btnRain, binding.btnWind)) colours.choice(button)
        binding.groupMeasure.check(BUTTONS.entries.first { it.value == measure }.key)
        binding.groupMeasure.addOnButtonCheckedListener { _, id, isChecked ->
            if (isChecked) {
                measure = BUTTONS.getValue(id)
                write()
            }
        }

        list = HourListAdapter(palette)
        binding.rvChartHours.layoutManager = LinearLayoutManager(this)
        binding.rvChartHours.adapter = list
        binding.chartHours.setColours(palette.chart)
        binding.chartHours.onPick = { writeWords() }
        for (button in listOf(binding.btnChartList, binding.btnChartDrawn)) button.setOnClickListener {
            isList = !isList
            showListOrChart()
            if (isList) scrollListToNow()
        }
        binding.btnChartTryAgain.setOnClickListener { loader?.tryAgain() }
        showListOrChart()
    }

    private fun showListOrChart() {
        binding.scrollChart.visibility = if (isList) View.GONE else View.VISIBLE
        binding.layoutChartList.visibility = if (isList) View.VISIBLE else View.GONE
    }

    private fun scrollListToNow() {
        val table = table ?: return
        (binding.rvChartHours.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(table.positionOf(table.now).toInt(), 0)
    }

    // The data

    /** The place of the open tab with the time zone and height of the forecast that the app holds for it. */
    private suspend fun findThePlace() {
        val location = preferences.getTabLocation(preferences.getActiveTabIndex())
        binding.tvChartsPlace.text = location.name
        model = preferences.getActiveModelForLocation(location)
        val found = withContext(Dispatchers.IO) { WeatherRepository().getLastForecast(location, model, preferences) }?.let { ChartPlace.of(location, it) }
        if (found == null) return finish() // the way in is beside the forecast, so there is one
        place = found
        val charts = charts ?: ChartsRepository(this)
        loader = HoursLoader(lifecycleScope, charts, found, model) { draw() }
        load()
    }

    private fun load() {
        loadedAt = clock()
        loader?.load()
        draw()
    }

    /** The line of now goes on each minute; with a new hour there are new values. */
    private suspend fun keepTime() {
        while (true) {
            delay(MINUTE_MILLIS)
            if (clock().truncatedTo(ChronoUnit.HOURS) > loadedAt.truncatedTo(ChronoUnit.HOURS)) load() else draw()
        }
    }

    /** Works the table and the light out off the main thread and shows them; a newer call takes the place of an older one. */
    private fun draw() {
        val place = place ?: return
        val parts = loader?.parts ?: return
        drawing?.cancel()
        drawing = lifecycleScope.launch {
            val now = clock()
            val known = bands
            val (newTable, newBands) = withContext(Dispatchers.Default) {
                val table = HoursTable.of(
                    place, now, parts.happened.valueOrNull(), parts.before.valueOrNull(), parts.series.valueOrNull(), isComplete = null !in parts.all
                )
                val end = table.hours.last().time.plus(1, ChronoUnit.HOURS)
                val isCovered = known.isNotEmpty() && known.first().start == table.start && known.last().end == end
                table to if (isCovered) known else LightBands.between(place, table.start, end)
            }
            table = newTable
            bands = newBands
            write()
        }
    }

    private fun write() {
        val table = table ?: return
        val words = wordsFor(table)
        binding.chartHours.show(table, bands, measure, words)
        binding.chartHours.contentDescription = listOf(binding.groupMeasure.findViewById<TextView>(binding.groupMeasure.checkedButtonId).text, words.summary(table, measure)).joinToString(". ")
        list.show(table, measure, words)
        writeWords()
    }

    private fun wordsFor(table: HoursTable) = ChartWords(this, preferences.getUnitSystem(), table.place.zone, table.today)

    /** Under the chart: the hour that is picked, else the key; and always where it is all from. */
    private fun writeWords() {
        val table = table ?: return
        val words = wordsFor(table)
        val parts = loader?.parts ?: return
        val notes = HoursNotes(this, parts, table, words, model)
        val picked = binding.chartHours.pickedHour()
        binding.flowChartWords.removeAllViews()
        if (picked == null) {
            val key = notes.key(measure)
            for (entry in key) addWord(entry.text).setCompoundDrawablesRelativeWithIntrinsicBounds(
                KeySample(entry.sample, palette.chart, resources.displayMetrics.density), null, null, null
            )
            if (key.isNotEmpty()) addWord(getString(R.string.chart_tap_hint))
        } else {
            addWord(words.dayAndTime(picked.time), isStrong = true)
            for (word in words.about(picked, measure)) addWord(word.text, word.isStrong)
        }
        binding.tvChartNotes.text = notes.sources(measure).joinToString(" ")
        val troubles = notes.troubles()
        binding.tvChartTroubles.text = troubles.joinToString("\n")
        binding.tvChartTroubles.visibility = if (troubles.isEmpty()) View.GONE else View.VISIBLE
        binding.btnChartTryAgain.visibility = if (parts.all.any { it.hasFailed }) View.VISIBLE else View.GONE
    }

    private fun addWord(text: String, isStrong: Boolean = false): TextView = WholeWordsTextView(this).apply {
        this.text = text
        textSize = WORD_SP
        setTextColor(if (isStrong) palette.textPrimary else palette.textSecondary)
        if (isStrong) typeface = android.graphics.Typeface.DEFAULT_BOLD
        compoundDrawablePadding = (KEY_GAP_DP * resources.displayMetrics.density).toInt()
        binding.flowChartWords.addView(this)
    }

    // What stays when the screen is built again

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(MEASURE, measure.name)
        outState.putBoolean(IS_LIST, isList)
        binding.chartHours.firstInSight?.let { outState.putLong(FIRST, it.toEpochMilli()) }
        binding.chartHours.picked?.let { outState.putLong(PICKED, it.toEpochMilli()) }
    }

    private fun restore(state: Bundle) {
        measure = Measure.entries.first { it.name == state.getString(MEASURE) }
        isList = state.getBoolean(IS_LIST)
        fun moment(key: String) = if (state.containsKey(key)) Instant.ofEpochMilli(state.getLong(key)) else null
        binding.chartHours.firstInSight = moment(FIRST)
        binding.chartHours.pick(moment(PICKED))
    }

    companion object {
        private const val SMALLEST_TABLET_DP = 600
        private const val MINUTE_MILLIS = 60_000L
        private const val WORD_SP = 14f
        private const val KEY_GAP_DP = 6
        private const val MEASURE = "measure"
        private const val IS_LIST = "is_list"
        private const val FIRST = "first_in_sight"
        private const val PICKED = "picked"

        private val BUTTONS = mapOf(
            R.id.btnTemperature to Measure.TEMPERATURE,
            R.id.btnRain to Measure.PRECIPITATION,
            R.id.btnWind to Measure.WIND
        )

        fun open(context: Context) = context.startActivity(Intent(context, ChartsActivity::class.java))
    }
}
