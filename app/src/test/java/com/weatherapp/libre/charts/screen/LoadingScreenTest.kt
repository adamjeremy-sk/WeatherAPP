// Tests the charts screen while answers come (R9.2, parts C, D and E): the bar and its place, what stays where it is, and the model's values in sight and in words.
package com.weatherapp.libre.charts.screen

import android.os.SystemClock
import android.view.View
import android.widget.ProgressBar
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.FakeServices
import com.weatherapp.libre.charts.MainThreadTime
import com.weatherapp.libre.charts.berlin
import com.weatherapp.libre.charts.regina
import com.weatherapp.libre.initializeWorkManagerWithoutWidgetSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LoadingScreenTest {

    private val services = FakeServices(MainThreadTime())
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

    private fun open(place: ChartPlace) = ChartsScreen(services).also { screen = it }.open(place, "Here")

    private fun placeOf(view: View) = IntArray(2).also(view::getLocationInWindow).toList() + view.width + view.height

    /** Once the hours are drawn for the first time the bar is there; at the end it is gone, and the chart is where it was. */
    private fun checkTheBarAndTheChart() {
        services.takes = { 2000 }
        val screen = open(regina)
        screen.await("the first drawing") { screen.chart().contentDescription != null }
        assertEquals(View.VISIBLE, screen.bar().visibility)
        val before = placeOf(screen.chart())
        val bar = placeOf(screen.bar())
        assertTrue("$bar", bar[2] > 0 && bar[3] > 0)
        screen.awaitAll()
        assertEquals(View.INVISIBLE, screen.bar().visibility)
        assertEquals(before, placeOf(screen.chart()))
        screen.tap(R.id.btnViewDays)
        screen.settle()
        val days = screen.activity.findViewById<View>(R.id.chartDays)
        val top = placeOf(days)[1]
        screen.awaitAll()
        assertEquals(top, placeOf(days)[1])
    }

    @Test
    fun theBarIsThereFromTheBeginningAndMovesNothing() = checkTheBarAndTheChart()

    @Test
    @Config(qualifiers = PHONE, fontScale = 2f)
    fun withLargeLettersItMovesNothingEither() = checkTheBarAndTheChart()

    /** E6: it has a name, a kind and a state that can be asked; it is only told at the beginning and at the end. */
    @Test
    fun aScreenReaderCanAskTheBar() {
        services.takes = { 2000 }
        val screen = open(regina)
        screen.await("the bar") { screen.bar().state != null }
        assertEquals("Loading", screen.bar().contentDescription)
        val info = screen.bar().createAccessibilityNodeInfo()
        assertEquals("0 of 4", info.stateDescription)
        assertEquals(ProgressBar::class.java.name, info.className)
        assertEquals(0, screen.bar().accessibilityLiveRegion)
    }

    /** D4: the hour that is picked and the hours in sight stay while four answers come one after the other. */
    @Test
    fun thePickAndTheScrollStayWhileAnswersCome() {
        var count = 0
        services.takes = { 1000L * ++count }
        val screen = open(berlin)
        screen.await("the first drawing") { screen.chart().contentDescription != null }
        val picked = ZonedDateTime.of(2026, 12, 26, 15, 0, 0, 0, berlin.zone).toInstant()
        val first = ZonedDateTime.of(2026, 12, 25, 9, 0, 0, 0, berlin.zone).toInstant()
        screen.chart().pick(picked)
        screen.chart().firstInSight = first
        val said = mutableSetOf<String>()
        repeat(12) {
            screen.pass(600)
            screen.settle()
            assertEquals(picked to first, screen.chart().picked to screen.chart().firstInSight)
            said += screen.words().getOrNull(1).orEmpty()
        }
        screen.awaitAll()
        assertEquals(picked to first, screen.chart().picked to screen.chart().firstInSight)
        assertTrue("$said", said.any { it.startsWith("Actual: ") })
        screen.show(R.id.btnViewDays)
        val days = screen.activity.findViewById<DaysChartView>(R.id.chartDays)
        days.pick(LocalDate.of(2026, 12, 26))
        screen.pass(3000)
        assertEquals(LocalDate.of(2026, 12, 26), days.picked)
    }

    /** C1, C3: the airport does not answer: key, tapped hour, tapped day and list say whose the values are, and nothing is compared. */
    @Test
    fun theModelsValuesAreNamedEverywhere() {
        services.takes = { if ("aviationweather" in it) 60_000 else 100 }
        val screen = open(berlin)
        screen.await("the model's hours") {
            screen.pass(50)
            screen.words().firstOrNull() == "Past hours by the model (GEM)"
        }
        assertEquals("Past hours by the model (GEM)", screen.words().first())
        assertTrue("${screen.words()}", "Actual" !in screen.words())
        screen.chart().pick(ZonedDateTime.of(2026, 12, 26, 15, 0, 0, 0, berlin.zone).toInstant())
        screen.chart().onPick(null)
        val hour = screen.words()
        assertTrue("$hour", hour[1].startsWith("By the model: ") && hour.none { "than forecast" in it || it == "As forecast" })
        screen.tap(R.id.btnViewDays)
        screen.await("the model's days") { "Past days by the model (GEM)" in screen.words() }
        assertTrue("${screen.words()}", "Past days by the model (GEM)" in screen.words() && "Actual" !in screen.words())
        screen.activity.findViewById<DaysChartView>(R.id.chartDays).run {
            pick(LocalDate.of(2026, 12, 26))
            assertTrue("$contentDescription", "Yesterday: By the model: high" in contentDescription)
        }
        val day = screen.words() + screen.about().lines()
        assertTrue("$day", day.any { it.startsWith("By the model: high") } && day.none { "than average" in it || "about average" == it })
    }

    /** B5: in the end the backup stays, and there is another try. */
    @Test
    fun whatFailedKeepsItsBackupAndCanBeTriedAgain() {
        services.takes = { if ("aviationweather" in it) 60_000 else 100 }
        val screen = open(berlin)
        // First what answers at once, then the long wait: on a busy computer the time would otherwise run ahead of the work
        val start = SystemClock.uptimeMillis()
        screen.await("the quick answers") {
            screen.pass(50)
            screen.bar().state?.words == "2 of 5"
        }
        screen.pass(41_000 - (SystemClock.uptimeMillis() - start))
        screen.settle()
        assertEquals("2 of 5", screen.bar().state?.words)
        assertEquals(View.GONE, screen.activity.findViewById<View>(R.id.btnChartTryAgain).visibility)
        screen.pass(2000)
        // The button comes with the next drawing, up to a quarter of a second after the bar has gone
        screen.await("the other try") { screen.activity.findViewById<View>(R.id.btnChartTryAgain).visibility == View.VISIBLE }
        assertNull(screen.bar().state)
        assertEquals("Could not be loaded: Past hours", screen.text(R.id.tvChartTroubles))
        assertEquals("Past hours by the model (GEM)", screen.words().first())
        services.takes = { 100 }
        screen.tap(R.id.btnChartTryAgain)
        screen.await("the measured hours") { screen.words().first() == "Actual" }
        screen.awaitAll()
        assertEquals("Actual", screen.words().first())
    }

    /** D4: twenty changes in a second are at most five drawings, the first one at once and the last one always. */
    @Test
    fun itIsDrawnFourTimesASecondAtMost() {
        val looper = shadowOf(RuntimeEnvironment.getApplication().mainLooper)
        var value = 0
        val drawn = mutableListOf<Int>()
        val redraws = Redraws(CoroutineScope(Dispatchers.Main)) { drawn += value }
        repeat(20) {
            value++
            redraws.request()
            looper.idleFor(Duration.ofMillis(50))
        }
        assertTrue("$drawn", drawn.size in 3..5)
        looper.idleFor(Duration.ofSeconds(1))
        assertEquals(1, drawn.first())
        assertEquals(20, drawn.last())
        assertTrue("$drawn", drawn.size <= 5)
    }

    /** Whoever has turned animations off sees the bar jump. */
    @Test
    fun withReducedMotionTheBarJumps() {
        val app = RuntimeEnvironment.getApplication()
        val bar = LoadingBar(app)
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        bar.show(BarState(0f, "0 of 2"))
        bar.show(BarState(0.5f, "1 of 2"))
        assertEquals(0.5f, bar.drawnShare, 0f)
    }
}
