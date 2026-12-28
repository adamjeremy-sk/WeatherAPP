// The charts screen, on its side: the place of the open tab, its four views, and the words under them.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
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
    private lateinit var list: ChartListAdapter
    private lateinit var foot: ChartFoot
    private lateinit var pages: Map<Int, ChartsPage>

    private var measure = Measure.TEMPERATURE

    /** The button of the view that is shown. */
    private var shown = R.id.btnViewHours
    private val page: ChartsPage get() = pages.getValue(shown)
    private val monthPage: MonthPage get() = pages.getValue(R.id.btnViewMonth) as MonthPage
    private var isList = false
    private var writtenWith24Hours = false

    private var place: ChartPlace? = null
    private var model = ForecastModel.GEM
    private var loader: ChartsLoader? = null
    private var loadedAt: Instant = Instant.EPOCH
    private var drawing: Job? = null

    /** The view that is drawn, with what it was drawn from. Null while another one is worked out. */
    private var drawn: Pair<ChartsPage, ChartsState>? = null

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
        if (intent.getBooleanExtra(SHOWS_DAYS, false)) shown = R.id.btnViewDays
        setUp()
        savedInstanceState?.let(::restore)
        connect()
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
        foot = ChartFoot(binding, palette)

        val colours = ControlColours(palette, palette.background)
        colours.colourAll(binding.layoutChartButtons)
        colours.colourAll(binding.layoutChartList)
        for (id in VIEWS + MEASURES.keys) colours.choice(binding.root.findViewById(id))

        list = ChartListAdapter(palette)
        binding.rvChartHours.layoutManager = LinearLayoutManager(this)
        binding.rvChartHours.adapter = list
        setUpPages()
    }

    private fun setUpPages() {
        binding.chartHours.setColours(palette.chart)
        binding.chartDays.setColours(palette.chart, palette.background)
        val month = binding.pageMonth
        month.chartMonth.setColours(palette.chart)
        month.viewMonthColours.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(palette.chart.cold, palette.chart.even, palette.chart.warm))
        for (arrow in listOf(month.btnMonthBefore, month.btnMonthAfter)) arrow.setColorFilter(palette.textPrimary)
        binding.pageScores.chartScores.setColours(palette.chart)
        for (text in listOf(month.tvMonthName, month.tvMonthSum, binding.pageScores.tvScoresTitle, binding.pageScores.tvScoresNone)) text.setTextColor(palette.textPrimary)
        for (text in listOf(month.tvMonthDays, month.tvMonthColder, month.tvMonthWarmer)) text.setTextColor(palette.textSecondary)

        val units = preferences.getUnitSystem()
        pages = mapOf(
            R.id.btnViewHours to HoursPage(this, binding.chartHours, ::writeFoot),
            R.id.btnViewDays to DaysPage(this, binding.chartDays, units, ::writeFoot),
            R.id.btnViewMonth to MonthPage(this, month, units, ::writeFoot, ::ask),
            R.id.btnViewForecasts to ScoresPage(this, binding.pageScores, units)
        )
    }

    /** The buttons, once it is known which of them are chosen. */
    private fun connect() {
        binding.groupView.check(shown)
        binding.groupMeasure.check(MEASURES.entries.first { it.value == measure }.key)
        binding.groupView.addOnButtonCheckedListener { _, id, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            shown = id
            showPage()
            ask()
        }
        binding.groupMeasure.addOnButtonCheckedListener { _, id, isChecked ->
            if (isChecked) {
                measure = MEASURES.getValue(id)
                write()
            }
        }
        for (button in listOf(binding.btnChartList, binding.btnChartDrawn)) button.setOnClickListener {
            isList = !isList
            showListOrChart()
            if (isList) scrollListToFirst()
        }
        binding.btnChartTryAgain.setOnClickListener { loader?.tryAgain() }
        showPage()
        showListOrChart()
    }

    private fun showPage() {
        for (page in pages.values) page.view.visibility = if (page == this.page) View.VISIBLE else View.GONE
        binding.groupMeasure.visibility = if (page.hasMeasures) View.VISIBLE else View.GONE
    }

    private fun showListOrChart() {
        binding.scrollChart.visibility = if (isList) View.GONE else View.VISIBLE
        binding.layoutChartList.visibility = if (isList) View.VISIBLE else View.GONE
    }

    private fun scrollListToFirst() {
        val rows = drawn?.let { (page, state) -> page.rows(measure, wordsFor(state)) } ?: return
        (binding.rvChartHours.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(rows.first, 0)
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
        loader = ChartsLoader(lifecycleScope, charts, found, model) { draw() }
        loadedAt = clock()
        ask()
    }

    private fun state(): ChartsState? = place?.let { place -> loader?.let { ChartsState(place, clock(), model, it.parts) } }

    /** Asks for what the view needs and was not asked for yet. */
    private fun ask() {
        loader?.need(page.needs)
        val state = state() ?: return
        if (page == monthPage) loader?.need(monthPage.month(state))
        draw()
    }

    private fun reload() {
        loadedAt = clock()
        loader?.reload()
        ask()
    }

    /** The line of now goes on each minute; with a new hour there are new values. */
    private suspend fun keepTime() {
        while (true) {
            delay(MINUTE_MILLIS)
            if (clock().truncatedTo(ChronoUnit.HOURS) > loadedAt.truncatedTo(ChronoUnit.HOURS)) reload() else draw()
        }
    }

    /** Works the view out off the main thread and shows it; a newer call takes the place of an older one. */
    private fun draw() {
        val state = state() ?: return
        val page = page
        if (drawn?.first != page) drawn = null
        drawing?.cancel()
        drawing = lifecycleScope.launch {
            page.prepare(state)
            drawn = page to state
            write()
        }
    }

    private fun write() {
        val (page, state) = drawn ?: return
        val words = wordsFor(state)
        page.show(measure, words)
        list.show(page.rows(measure, words))
        writeFoot()
    }

    private fun wordsFor(state: ChartsState) = ChartWords(this, preferences.getUnitSystem(), state.place.zone, state.today)

    /** Under the chart: what is picked, else the key; where it is all from; and what is missing. */
    private fun writeFoot() {
        val (page, state) = drawn ?: return
        foot.write(page.foot(measure, wordsFor(state)))
    }

    // What stays when the screen is built again

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(MEASURE, measure.name)
        outState.putBoolean(IS_LIST, isList)
        outState.putInt(VIEW, VIEWS.indexOf(shown))
        for (page in pages.values) page.save(outState)
    }

    private fun restore(state: Bundle) {
        measure = Measure.entries.first { it.name == state.getString(MEASURE) }
        isList = state.getBoolean(IS_LIST)
        shown = VIEWS[state.getInt(VIEW)]
        for (page in pages.values) page.restore(state)
    }

    companion object {
        private const val SMALLEST_TABLET_DP = 600
        private const val MINUTE_MILLIS = 60_000L
        private const val MEASURE = "measure"
        private const val IS_LIST = "is_list"
        private const val VIEW = "view"
        private const val SHOWS_DAYS = "shows_days"

        private val MEASURES = mapOf(
            R.id.btnTemperature to Measure.TEMPERATURE,
            R.id.btnRain to Measure.PRECIPITATION,
            R.id.btnWind to Measure.WIND
        )

        private val VIEWS = listOf(R.id.btnViewHours, R.id.btnViewDays, R.id.btnViewMonth, R.id.btnViewForecasts)

        fun open(context: Context) = context.startActivity(Intent(context, ChartsActivity::class.java))

        fun openDays(context: Context) = context.startActivity(Intent(context, ChartsActivity::class.java).putExtra(SHOWS_DAYS, true))
    }
}
