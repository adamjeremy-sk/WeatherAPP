// The charts screen, on its side: the place of the open tab, its four views, and the words under them.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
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
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.SystemBarContrastHelper
import com.weatherapp.libre.ThemeManager
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.ChartsRepository
import com.weatherapp.libre.databinding.ActivityChartsBinding
import com.weatherapp.theme.ColorPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit

class ChartsActivity : AppCompatActivity() {

    /** A test puts its own here before onCreate. */
    internal var clock: () -> Instant = Instant::now
    internal var charts: ChartsRepository? = null

    private lateinit var binding: ActivityChartsBinding
    private lateinit var preferences: LocationPreferences
    private lateinit var palette: ColorPalette
    private lateinit var drawing: ViewDrawing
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
    private val redraws = Redraws(lifecycleScope, ::draw)
    private var counting: Job? = null
    private val progress by lazy { LoadingProgress(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        preferences = LocationPreferences(this)
        AppCompatDelegate.setDefaultNightMode(ThemeManager.nightModeFor(preferences.getThemeMode()))
        super.onCreate(savedInstanceState)
        // Before the first drawing and while the phone turns: the colour of the page, not black or white
        palette = ColorPalette.forMode(preferences.getThemeMode(), this)
        window.setBackgroundDrawable(ColorDrawable(palette.background))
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
        shown = lastShown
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

    override fun onDestroy() {
        drawing.closeAbout()
        super.onDestroy()
    }

    // The screen

    private fun setUp() {
        binding.root.setBackgroundColor(palette.background)
        SystemBarContrastHelper.updateSystemBarContrast(this, palette.background)
        binding.btnChartsBack.setColorFilter(palette.textPrimary)
        binding.btnChartsBack.setOnClickListener { finish() }
        binding.tvChartsPlace.setTextColor(palette.textPrimary)
        drawing = ViewDrawing(this, binding, palette, preferences.getUnitSystem()) { measure }
        binding.barChartsLoading.setColours(palette)

        val colours = ControlColours(palette, palette.background)
        colours.colourAll(binding.btnChartList)
        colours.colourAll(binding.layoutChartList)
        for (id in VIEWS + MEASURES.keys) colours.choice(binding.root.findViewById(id))

        pages = chartsPages(this, binding, palette, preferences.getUnitSystem(), drawing::followed, ::ask)
    }

    /** The buttons, once it is known which of them are chosen. */
    private fun connect() {
        binding.groupView.check(shown)
        binding.groupMeasure.check(MEASURES.entries.first { it.value == measure }.key)
        binding.groupView.addOnButtonCheckedListener { _, id, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            shown = id
            lastShown = id
            showPage()
            ask()
        }
        binding.groupMeasure.addOnButtonCheckedListener { _, id, isChecked ->
            if (isChecked) {
                measure = MEASURES.getValue(id)
                drawing.write()
            }
        }
        for (button in listOf(binding.btnChartList, binding.btnChartDrawn)) button.setOnClickListener {
            isList = !isList
            showListOrChart()
            if (isList) drawing.scrollListToFirst()
        }
        for (button in listOf(binding.btnChartAbout, binding.btnChartListAbout)) button.setOnClickListener { drawing.openAbout() }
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

    // The data

    /** The place of the open tab with the time zone and height of the forecast that the app holds for it. */
    private suspend fun findThePlace() {
        val location = preferences.getTabLocation(preferences.getActiveTabIndex())
        binding.tvChartsPlace.text = location.name
        val found = OpenPlace.find(location, preferences) ?: return finish()
        drawing.readTheHint()
        place = found.place
        model = found.model
        loader = ChartsLoader(lifecycleScope, charts ?: ChartsRepository(this), found.place, model, found.inHand, redraws::request, ::showProgress)
        loadedAt = clock()
        ask()
    }

    private fun state(): ChartsState? = place?.let { place -> loader?.let { ChartsState(place, clock(), model, it.parts) } }

    /** What the view waits for: its parts, and the month that it shows. */
    private fun needs(state: ChartsState): Set<Any> = if (page == monthPage) page.needs + monthPage.month(state) else page.needs

    /** Asks for what the view needs and was not asked for yet. It is drawn, and has its bar, as soon as it is known what the phone has. */
    private fun ask() {
        val loader = loader ?: return
        val needs = needs(state() ?: return)
        lifecycleScope.launch {
            // The 30-year averages take minutes, so they begin with whichever view is open first
            loader.need(needs, others = setOf(Part.RANGE))
            showProgress()
            redraws.now()
        }
    }

    private fun reload() {
        loadedAt = clock()
        loader?.reload()
        redraws.now()
    }

    /** The bar: the requests of the view that is open, or the time that the 30-year averages still take where they are shown. */
    private fun showProgress() {
        counting?.cancel()
        val state = state() ?: return
        val loader = loader ?: return
        val bar = progress.state(page, loader.progress(needs(state)), loader.averages.takeIf { Part.RANGE in page.needs }, clock())
        binding.barChartsLoading.show(bar)
        if (bar?.isCountdown == true) counting = lifecycleScope.launch {
            delay(SECOND_MILLIS)
            showProgress()
        }
    }

    /** The line of now goes on each minute, and at once when the screen is back in sight; with a new hour there are new values. */
    private suspend fun keepTime() {
        while (true) {
            if (loader != null) {
                if (clock().truncatedTo(ChronoUnit.HOURS) > loadedAt.truncatedTo(ChronoUnit.HOURS)) reload() else redraws.now()
            }
            delay(MINUTE_MILLIS)
        }
    }

    private fun draw() {
        val state = state() ?: return
        showProgress()
        drawing.draw(page, state)
    }

    // What stays when the screen is built again

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(MEASURE, measure.name)
        outState.putBoolean(IS_LIST, isList)
        outState.putBoolean(IS_ABOUT_OPEN, drawing.isAboutOpen)
        outState.putInt(VIEW, VIEWS.indexOf(shown))
        for (page in pages.values) page.save(outState)
    }

    private fun restore(state: Bundle) {
        measure = Measure.entries.first { it.name == state.getString(MEASURE) }
        isList = state.getBoolean(IS_LIST)
        drawing.opensAbout = state.getBoolean(IS_ABOUT_OPEN)
        shown = VIEWS[state.getInt(VIEW)]
        for (page in pages.values) page.restore(state)
    }

    companion object {
        private const val SMALLEST_TABLET_DP = 600
        private const val MINUTE_MILLIS = 60_000L
        private const val SECOND_MILLIS = 1000L
        private const val MEASURE = "measure"
        private const val IS_LIST = "is_list"
        private const val IS_ABOUT_OPEN = "is_about_open"
        private const val VIEW = "view"

        private val MEASURES = mapOf(
            R.id.btnTemperature to Measure.TEMPERATURE,
            R.id.btnRain to Measure.PRECIPITATION,
            R.id.btnWind to Measure.WIND
        )

        private val VIEWS = listOf(R.id.btnViewHours, R.id.btnViewDays, R.id.btnViewMonth, R.id.btnViewForecasts)

        /** The view that was seen last, as long as the app runs. */
        internal var lastShown = R.id.btnViewHours

        fun open(context: Context) = context.startActivity(Intent(context, ChartsActivity::class.java))
    }
}
