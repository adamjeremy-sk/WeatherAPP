// Tests the charts screen with recorded answers: its words, what it says of its sources, what fails, and what stays when it is built again.
package com.weatherapp.libre.charts.screen

import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.R
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.ChartStore
import com.weatherapp.libre.charts.FakeServices
import com.weatherapp.libre.charts.berlin
import com.weatherapp.libre.charts.lhasa
import com.weatherapp.libre.charts.regina
import com.weatherapp.libre.cutTexts
import com.weatherapp.libre.initializeWorkManagerWithoutWidgetSync
import com.weatherapp.theme.BoutiqueThemeEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowSettings
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChartsActivityTest {

    private val services = FakeServices()
    private var screen: ChartsScreen? = null

    @Before
    fun setUp() {
        initializeWorkManagerWithoutWidgetSync(RuntimeEnvironment.getApplication())
        ShadowSettings.set24HourTimeFormat(false)
    }

    @After
    fun tearDown() {
        screen?.close()
    }

    private fun open(place: ChartPlace = regina, model: ForecastModel = ForecastModel.GEM, state: Bundle? = null) =
        ChartsScreen(services, model).also { screen = it }.open(place, "Here", state)

    private fun ChartsScreen.touch(x: Float) {
        val time = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            chart().dispatchTouchEvent(MotionEvent.obtain(time, time + 20, action, x, chart().height / 2f, 0))
        }
        idle()
    }

    /** Where an hour of the window that begins with yesterday is; the drawing ends 4 dp before the view does. */
    private fun ChartsScreen.xOf(hour: Int, measure: Measure = Measure.TEMPERATURE): Float {
        val painter = HoursPainter(activity.resources)
        val area = painter.area(chart().width, chart().height, ChartWords(activity, UnitSystem.METRIC, regina.zone, java.time.LocalDate.of(2026, 12, 27)), measure)
        return area.left + hour * area.hourWidth
    }

    /** The numbers are those of the sketch. */
    @Test
    fun aTapSaysWhatTheHourWasAndHowFarOffTheForecast() {
        val screen = open().awaitAll()
        assertEquals(listOf("Actual", "Forecast (Historical)", "Forecast", "Tap the chart for any hour."), screen.words())
        screen.touch(screen.xOf(15))
        assertEquals(listOf("Yesterday, 3:00 PM", "Actual: -7.4°C", "Forecast (Historical): -2.4°C", "5.0° colder than forecast"), screen.words())
        screen.tap(R.id.btnWind)
        assertEquals(listOf("Yesterday, 3:00 PM", "Actual: 5 km/h", "Forecast (Historical): 11 km/h", "6 km/h less wind than forecast"), screen.words().map { it.replace(Regex(" (N|S|E|W|NE|NW|SE|SW)$"), "") })
        screen.tap(R.id.btnTemperature)
        screen.touch(screen.xOf(63))
        assertEquals(listOf("Tomorrow, 3:00 PM", "Forecast: -5.0°C"), screen.words())
        // Again on the same hour: none
        screen.touch(screen.xOf(63))
        assertEquals("Actual", screen.words().first())
    }

    /** The airport reads whole degrees: today's readings, and what is said of them, have no decimals. */
    @Test
    fun wholeDegreesStayWhole() {
        val screen = open().awaitAll()
        screen.touch(screen.xOf(24 + 9))
        assertEquals(listOf("Today, 9:00 AM", "Actual: -8°C"), screen.words().take(2))
        assertTrue("${screen.words()}", screen.words()[screen.words().size - 2].matches(Regex("""\d+° (warmer|colder) than forecast|As forecast""")))
        // The Sun rose at 8:58
        assertEquals("Golden Hour", screen.words().last())
    }

    @Test
    fun theSourcesAreNamed() {
        val screen = open().awaitAll()
        assertEquals(
            """
            About this data
            Where the values are from
            Measured at Regina International Airport, 4.4 km away.
            Services
            NOAA Aviation Weather Center, Environment and Climate Change Canada
            Forecast: GEM, by Open-Meteo.com.
            Close
            """.trimIndent(), screen.about()
        )
        screen.tap(R.id.btnRain)
        assertTrue("The station doesn't report all rain and snow: the paler bars of past hours are by the model GEM." in screen.about())
        assertEquals(listOf("Past hours by the model (GEM)", "Forecast (Historical)", "Forecast"), screen.words().take(3))
        assertEquals("Rain and snow. Yesterday: no rain or snow. Today: no rain or snow. Tomorrow: no rain or snow", screen.chart().contentDescription)
    }

    @Test
    fun withoutAThermometerItIsTheModelAndIsHeldAgainstNothing() {
        val screen = open(lhasa).awaitAll()
        assertTrue("No weather station near: past hours are by the model CMA-GFS." in screen.about())
        assertEquals("Past hours by the model (CMA-GFS)", screen.words().first())
        screen.touch(screen.xOf(15))
        assertTrue("${screen.words()}", screen.words()[1].startsWith("By the model: "))
        assertFalse("${screen.words()}", screen.words().any { it.startsWith("Actual") || "than forecast" in it || it == "As forecast" })
        screen.tap(R.id.btnRain)
        assertFalse("${screen.words()}", "Actual" in screen.words())
    }

    @Test
    fun anEnsembleSaysThatItHasNoRecord() {
        val screen = open(berlin, ForecastModel.GEFS).awaitAll()
        assertTrue("GEFS has no record of what it forecast." in screen.about())
        assertEquals(listOf("Actual", "Forecast"), screen.words().take(2))
        assertEquals(View.GONE, screen.activity.findViewById<View>(R.id.btnChartTryAgain).visibility)
    }

    @Test
    fun aPartThatFailsLeavesTheOthersAndCanBeTriedAgain() {
        services.broken["//api.open-meteo.com"] = 500
        val screen = open().awaitAll()
        assertEquals("Not up to date: Forecast, as of Today, 4:01 PM", screen.text(R.id.tvChartTroubles))
        assertTrue("Actual" in screen.words())
        services.broken.clear()
        screen.tap(R.id.btnChartTryAgain)
        screen.await("the forecast") { screen.activity.findViewById<View>(R.id.tvChartTroubles).visibility == View.GONE }
        assertEquals(View.GONE, screen.activity.findViewById<View>(R.id.btnChartTryAgain).visibility)
    }

    @Test
    fun withoutANetworkWhatIsStoredIsShownWithItsAge() {
        open().awaitAll()
        screen!!.close()
        services.now += Duration.ofHours(3)
        services.broken["http"] = 0
        val screen = open().awaitAll()
        assertEquals("Not up to date: Actual, Forecast (Historical), Forecast, as of Today, 4:01 PM", screen.text(R.id.tvChartTroubles))
        screen.touch(screen.xOf(15))
        assertEquals("Actual: -7.4°C", screen.words()[1])
    }

    @Test
    fun withoutANetworkAndWithNothingStoredItSaysSo() {
        services.broken["http"] = 0
        val screen = open().awaitAll()
        assertEquals("Could not be loaded: Past hours, Forecast (Historical)\nNot up to date: Forecast, as of Today, 4:01 PM", screen.text(R.id.tvChartTroubles))
        // The forecast of the main page is there all the same
        assertEquals(listOf("Forecast", "Tap the chart for any hour."), screen.words())
    }

    @Test
    fun theListHasTheSameValues() {
        val screen = open().awaitAll()
        screen.tap(R.id.btnChartList)
        assertFalse(screen.chart().isShown)
        val list = screen.activity.findViewById<RecyclerView>(R.id.rvChartHours)
        // It begins with the hour that it is now, and the way back is in sight under it
        assertEquals(48 + 16, (list.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition())
        val back = screen.activity.findViewById<View>(R.id.btnChartDrawn)
        val bar = back.parent as View
        assertTrue("${list.height}", list.height > 0 && back.isShown && list.bottom <= bar.top && bar.bottom <= (bar.parent as View).height)
        assertEquals(18 * 24, list.adapter!!.itemCount)

        @Suppress("UNCHECKED_CAST")
        val adapter = list.adapter as RecyclerView.Adapter<ChartListAdapter.Row>
        val row = adapter.createViewHolder(list, 0).also { adapter.bindViewHolder(it, 24 + 15) }
        assertEquals("Yesterday, 3:00 PM", row.binding.tvChartHour.text.toString())
        assertEquals("Actual: -7.4°C • Forecast (Historical): -2.4°C • 5.0° colder than forecast • Daytime", row.binding.tvChartHourWords.text.toString())
        screen.tap(R.id.btnChartDrawn)
        assertTrue(screen.chart().isShown)
    }

    @Test
    fun aDragMovesTheHoursAndTheScreenKeepsItsPlaceWhenItIsBuiltAgain() {
        val screen = open().awaitAll()
        assertEquals(null, screen.chart().firstInSight)
        val time = SystemClock.uptimeMillis()
        fun move(action: Int, x: Float, after: Long) = screen.chart().dispatchTouchEvent(MotionEvent.obtain(time, time + after, action, x, 200f, 0))
        move(MotionEvent.ACTION_DOWN, 1500f, 0)
        for (step in 1..10) move(MotionEvent.ACTION_MOVE, 1500f - step * 100, step * 100L)
        move(MotionEvent.ACTION_CANCEL, 500f, 1100)
        screen.idle()
        val first = screen.chart().firstInSight!!
        val yesterday = ZonedDateTime.of(2026, 12, 26, 0, 0, 0, 0, regina.zone).toInstant()
        assertTrue("$first", Duration.between(yesterday, first).toHours() in 35..50)
        assertEquals("A drag picks nothing", "Actual", screen.words().first())
        screen.tap(R.id.btnWind)
        screen.touch(900f)
        val words = screen.words()

        val state = Bundle()
        screen.controller.pause().stop().saveInstanceState(state).destroy()
        val again = open(state = state).awaitAll()
        assertEquals(words, again.words())
        assertTrue(Duration.between(first, again.chart().firstInSight).abs() < Duration.ofMinutes(90))
    }

    /** Under the chart is one line: as high as its buttons are, also after a tap, on a phone with the usual letters. */
    @Test
    fun underTheChartIsOneLine() {
        val screen = open().awaitAll()
        fun height() = (screen.activity.findViewById<View>(R.id.btnChartAbout).parent as View).height / screen.activity.resources.displayMetrics.density
        for (view in listOf(R.id.btnViewHours, R.id.btnViewDays, R.id.btnViewMonth, R.id.btnViewForecasts)) {
            screen.show(view)
            assertTrue("${screen.words()}: ${height()} dp", height() <= 56)
        }
        screen.show(R.id.btnViewHours).touch(screen.xOf(15))
        assertTrue("${screen.words()}: ${height()} dp", height() <= 56)
        screen.show(R.id.btnViewDays).activity.findViewById<DaysChartView>(R.id.chartDays).pick(LocalDate.of(2026, 12, 26))
        screen.idle()
        assertTrue("${screen.words()}: ${height()} dp", height() <= 56)
        // What had no room is in the panel, and a screen reader has it
        val about = screen.about()
        for (words in listOf("Yesterday, Sat, Dec 26", "Actual: high -6.7°C, low -16.8°C", "Warmest since 1996: about ", "Coldest since 1996: about ")) assertTrue(about, words in about)
        assertTrue("Coldest since 1996" in screen.activity.findViewById<View>(R.id.flowChartWords).contentDescription)
    }

    /** Letters at 200 %: the whole chart and its key are in the window together, without scrolling. */
    @Test
    @Config(qualifiers = PHONE, fontScale = 2f)
    fun whatIsDrawnIsNamedInSightWithTheLargestLetters() {
        val screen = open().awaitAll().show(R.id.btnViewDays)
        assertEquals(listOf("High", "Low", "Actual", "Forecast", "Normal values", "Extremes"), screen.words().filterNot { it.startsWith("Tap") })
        val window = screen.activity.findViewById<View>(R.id.scrollChart)
        val words = screen.activity.findViewById<View>(R.id.flowChartWords)
        val foot = words.parent as View
        assertTrue("${foot.top} + ${words.bottom} in ${window.height}", foot.top + words.bottom <= window.height)
    }

    /** Opened in the evening, left in the back over night: the first look the next morning is at that morning. */
    @Test
    fun afterANightInTheBackTheDayIsRightAtOnce() {
        val screen = open().awaitAll()
        screen.touch(screen.xOf(15))
        assertEquals("Yesterday, 3:00 PM", screen.words().first())
        screen.controller.pause().stop()
        services.now += Duration.ofHours(15)
        screen.controller.start().resume()
        // Not a minute later: the clock of the test's phone stands still
        screen.await("the new day") { screen.words().first() == "Sat, Dec 26, 3:00 PM" }
    }

    /** A second quick tap on the row finds the screen that the first one opens: no other one goes on top of it. */
    @Test
    fun theChartsAreOpenOnlyOnce() {
        val app = RuntimeEnvironment.getApplication()
        val info = app.packageManager.getActivityInfo(ComponentName(app, ChartsActivity::class.java), 0)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, info.launchMode)
    }

    @Test
    fun theHintIsThereUntilTheFirstTapEver() {
        val screen = open().awaitAll()
        assertEquals("Tap the chart for any hour.", screen.words().last())
        screen.touch(screen.xOf(15))
        screen.touch(screen.xOf(15))
        assertEquals(listOf("Actual", "Forecast (Historical)", "Forecast"), screen.words())
        val store = ChartHint(ChartStore(RuntimeEnvironment.getApplication()))
        screen.await("the note of it") { store.wasFollowed() }
        screen.close()
        assertEquals(listOf("Actual", "Forecast (Historical)", "Forecast"), open().awaitAll().words())
    }

    @Test
    fun thePanelStaysOpenWhenTheScreenIsBuiltAgain() {
        val screen = open().awaitAll()
        screen.tap(R.id.btnChartAbout)
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
        val state = Bundle()
        screen.controller.pause().stop().saveInstanceState(state).destroy()
        assertFalse("No panel without its screen", ShadowDialog.getLatestDialog().isShowing)
        ShadowDialog.reset()
        val again = open(state = state).awaitAll()
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
        ShadowDialog.getLatestDialog().onBackPressed()
        again.idle()
        assertFalse(ShadowDialog.getLatestDialog().isShowing)
    }

    /** The services do not answer before the test lets them: what the phone holds is drawn at once. */
    @Test
    fun theFirstDrawingDoesNotWaitForTheNetwork() {
        val waits = java.util.concurrent.CountDownLatch(1)
        services.instead = {
            waits.await(20, java.util.concurrent.TimeUnit.SECONDS)
            null
        }
        val screen = ChartsScreen(services).also { screen = it }.open(regina, "Here")
        assertEquals("The colour of the page", BoutiqueThemeEngine.LIGHT_PALETTE.background, (screen.activity.window.decorView.background as ColorDrawable).color)
        screen.await("the forecast in hand") { "Forecast" in screen.words() }
        assertEquals("Loading: Past hours, Forecast (Historical), Forecast", screen.text(R.id.tvChartTroubles))
        assertEquals(View.GONE, screen.activity.findViewById<View>(R.id.btnChartTryAgain).visibility)
        waits.countDown()
        screen.awaitAll()
        assertTrue("${screen.words()}", "Actual" in screen.words())
    }

    @Test
    fun theUnitsAreTheUsers() {
        val screen = ChartsScreen(services).also { screen = it }
        screen.preferences.saveUnitSystem(UnitSystem.US_CUSTOMARY)
        screen.open(regina, "Here").awaitAll()
        screen.touch(screen.xOf(15))
        // -7.4 and -2.4 degrees Celsius are 18.68 and 27.68 Fahrenheit
        assertEquals(listOf("Yesterday, 3:00 PM", "Actual: 18.7°F", "Forecast (Historical): 27.7°F", "9.0° colder than forecast"), screen.words())
        assertTrue("Measured at Regina International Airport, 2.7 mi away." in screen.about())
    }

    @Test
    fun aPhoneLiesOnItsSide() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE, open().activity.requestedOrientation)
    }

    @Test
    @Config(qualifiers = "en-w673dp-h841dp-xhdpi")
    fun anUnfoldedPhoneDoesNot() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, open().activity.requestedOrientation)
    }

    /** Every text of all views; of a list each row, whole, as wide as the list is. */
    private fun checkTexts() {
        val screen = open().awaitAll()
        fun check(what: String, view: View = screen.activity.window.decorView) = assertEquals(what, "", view.cutTexts().joinToString("\n"))
        for (measure in listOf(R.id.btnTemperature, R.id.btnRain, R.id.btnWind)) {
            screen.tap(measure)
            check("hours")
        }
        screen.touch(screen.xOf(15, Measure.WIND))
        check("an hour")
        for (view in listOf(R.id.btnViewDays, R.id.btnViewMonth, R.id.btnViewForecasts)) {
            screen.show(view)
            check(screen.activity.resources.getResourceEntryName(view))
            screen.tap(R.id.btnChartAbout)
            check("the panel", ShadowDialog.getLatestDialog().window!!.decorView)
            ShadowDialog.getLatestDialog().dismiss()
        }
        screen.tap(R.id.btnChartList)
        val list = screen.activity.findViewById<RecyclerView>(R.id.rvChartHours)
        assertTrue("${list.height}", list.height >= 100 * screen.activity.resources.displayMetrics.density)
        check("the way back", screen.activity.findViewById(R.id.btnChartDrawn))
        for (view in listOf(R.id.btnViewForecasts, R.id.btnViewMonth, R.id.btnViewDays, R.id.btnViewHours)) {
            screen.show(view)
            checkRows(list)
        }
    }

    private fun checkRows(list: RecyclerView) {
        @Suppress("UNCHECKED_CAST")
        val adapter = list.adapter as RecyclerView.Adapter<ChartListAdapter.Row>
        val row = adapter.onCreateViewHolder(list, 0)
        assertTrue("${adapter.itemCount}", adapter.itemCount >= 4)
        for (position in 0 until adapter.itemCount) {
            adapter.onBindViewHolder(row, position)
            row.itemView.measure(View.MeasureSpec.makeMeasureSpec(list.width - list.paddingLeft - list.paddingRight, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
            row.itemView.layout(0, 0, row.itemView.measuredWidth, row.itemView.measuredHeight)
            assertEquals("row $position", "", row.itemView.cutTexts().joinToString("\n"))
        }
    }

    @Test
    fun noTextIsCut() = checkTexts()

    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xhdpi", fontScale = 2f)
    fun noTextIsCutOnASmallPhoneWithTheLargestLetters() = checkTexts()

    @Test
    @Config(qualifiers = "fr-w891dp-h411dp-land-xhdpi", fontScale = 2f)
    fun noFrenchTextIsCutWithTheLargestLetters() = checkTexts()

    @Test
    @Config(qualifiers = "fr-w673dp-h841dp-xhdpi")
    fun noFrenchTextIsCutOnAnUnfoldedPhone() = checkTexts()

    @Test
    @Config(qualifiers = "de-w640dp-h360dp-land-xhdpi", fontScale = 2f)
    fun noGermanTextIsCutOnASmallPhoneWithTheLargestLetters() = checkTexts()

    @Test
    @Config(qualifiers = "es-w640dp-h360dp-land-xhdpi", fontScale = 2f)
    fun noSpanishTextIsCutOnASmallPhoneWithTheLargestLetters() = checkTexts()

    @Test
    @Config(qualifiers = "in-w640dp-h360dp-land-xhdpi", fontScale = 2f)
    fun noIndonesianTextIsCutOnASmallPhoneWithTheLargestLetters() = checkTexts()

    @Test
    @Config(qualifiers = "pt-w640dp-h360dp-land-xhdpi", fontScale = 2f)
    fun noPortugueseTextIsCutOnASmallPhoneWithTheLargestLetters() = checkTexts()

    @Test
    @Config(qualifiers = "ru-w640dp-h360dp-land-xhdpi", fontScale = 2f)
    fun noRussianTextIsCutOnASmallPhoneWithTheLargestLetters() = checkTexts()
}
