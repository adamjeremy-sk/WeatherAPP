// Tests what the hours chart is drawn from: its scale, the light behind it, the numbers on it and its colours.
package com.weatherapp.libre.charts.screen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import androidx.core.graphics.ColorUtils
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.charts.HourValues
import com.weatherapp.libre.charts.berlin
import com.weatherapp.libre.charts.regina
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarPositionEngine
import com.weatherapp.theme.BoutiqueThemeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w891dp-h411dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChartDrawingTest {

    @Test
    fun theScaleHasRoundLinesAroundAllValues() {
        val degrees = ValueScale.around(listOf(-16.3, 2.5), fromZero = false, least = 5.0)
        assertEquals(listOf(-20.0, -15.0, -10.0, -5.0, 0.0, 5.0), degrees.lines)
        val wind = ValueScale.around(listOf(3.0, 33.0), fromZero = true, least = 10.0)
        assertEquals(listOf(0.0, 10.0, 20.0, 30.0, 40.0), wind.lines)
        assertEquals(0f, wind.heightOf(0.0), 0f)
        assertEquals(1f, wind.heightOf(40.0), 0f)
        // Nothing known, and a day on which nothing changes
        assertTrue(ValueScale.around(emptyList(), fromZero = true, least = 1.0).high >= 1.0)
        val calm = ValueScale.around(listOf(21.0, 21.0), fromZero = false, least = 5.0)
        assertTrue(calm.low < 21.0 && calm.high >= 26.0)
    }

    /** The Sun rises and sets where its middle is 0.83 degrees under the horizon; it moves 0.25 degrees a minute at most. */
    @Test
    fun theNightIsFromSunsetToSunrise() {
        val start = Instant.parse("2026-12-26T06:00:00Z")
        val end = start.plus(1, ChronoUnit.DAYS)
        val nights = Nights.between(regina, start, end)
        assertEquals(listOf(start, end), listOf(nights.first().start, nights.last().end))
        assertEquals(2, nights.size)
        val observer = Observer(regina.latitude, regina.longitude, regina.elevation!!)
        for (moment in listOf(nights.first().end, nights.last().start)) {
            assertEquals(-0.83, SolarPositionEngine.computeTopocentric(moment, observer).trueAltitudeDegrees, 0.25)
        }
    }

    /** At 70 degrees north the Sun does not set in June and does not rise in December. */
    @Test
    fun thePolarSummerHasNoNightAndThePolarWinterIsOne() {
        val north = regina.copy(latitude = 70.0, longitude = 20.0, elevation = 0.0)
        val june = Instant.parse("2026-06-21T00:00:00Z")
        assertEquals(emptyList<Night>(), Nights.between(north, june, june.plus(3, ChronoUnit.DAYS)))
        val december = Instant.parse("2026-12-21T00:00:00Z")
        assertEquals(listOf(december to december.plus(3, ChronoUnit.DAYS)), Nights.between(north, december, december.plus(3, ChronoUnit.DAYS)).map { it.start to it.end })
    }

    private val now = Instant.parse("2026-12-27T12:00:00Z")

    /** The parts come one by one: while only the measured hours are there, the hours that were in sight may lie beyond the table's end. */
    @Test
    fun thePlaceIsKeptWhenTheForecastComesLast() {
        val app = RuntimeEnvironment.getApplication()
        val wanted = now.plus(100, ChronoUnit.HOURS)
        fun table(length: Int) = HoursTable(berlin, now, (0 until length).map { ChartHour(now.plus(it.toLong(), ChronoUnit.HOURS), null, isMeasured = false, ofModel = null, before = null, forecast = null) })
        val view = HoursChartView(app)
        view.layout(0, 0, 1782, 600)
        view.firstInSight = wanted
        for (length in listOf(90, 240)) table(length).let {
            view.show(it, Nights.between(berlin, it.start, it.hours.last().time), Measure.TEMPERATURE, ChartWords(app, UnitSystem.METRIC, berlin.zone, it.today))
        }
        var picked: Instant? = null
        view.onPick = { picked = it?.time }
        // The middle of the drawing, 36 hours from its left edge
        val area = HoursPainter(app.resources).run { area(1782, 600, ChartWords(app, UnitSystem.METRIC, berlin.zone, table(90).today), Measure.TEMPERATURE) }
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            view.dispatchTouchEvent(MotionEvent.obtain(1000, 1010, action, area.left + 36 * area.hourWidth, 200f, 0))
        }
        assertEquals(now.plus(136, ChronoUnit.HOURS), picked)
    }

    private fun plot(units: UnitSystem = UnitSystem.METRIC, measure: Measure = Measure.TEMPERATURE, before: (Int) -> HourValues? = { null }, value: (Int) -> HourValues): HoursPlot {
        val hours = (0 until 240).map { hour ->
            val time = now.plus(hour.toLong(), ChronoUnit.HOURS)
            ChartHour(time, null, isMeasured = false, ofModel = null, before = before(hour)?.copy(time = time), forecast = value(hour).copy(time = time))
        }
        val table = HoursTable(berlin, now, hours)
        val app = RuntimeEnvironment.getApplication()
        val painter = HoursPainter(app.resources)
        val words = ChartWords(app, units, berlin.zone, table.today)
        val nights = Nights.between(berlin, table.start, hours.last().time.plus(1, ChronoUnit.HOURS))
        return HoursPlot(table, measure, words, nights, painter.area(1782, 600, words, measure), painter.small, painter.strong)
    }

    @Test
    fun noTwoNumbersOrNamesLieOnEachOther() {
        for (scale in listOf(1f, 1.3f, 2f)) {
            RuntimeEnvironment.setFontScale(scale)
            val plot = plot { HourValues(now, temperature = 8 * sin(it / 24.0 * 2 * Math.PI) + 3 * sin(it * 1.1)) }
            assertTrue("${plot.values.size}", plot.values.size >= 10)
            for ((i, a) in plot.values.withIndex()) for (b in plot.values.drop(i + 1)) {
                assertTrue("${a.text} and ${b.text} at $scale", abs(a.x - b.x) >= (a.width + b.width) / 2 || abs(a.y - b.y) >= 13 * 2 * scale)
            }
            for ((a, b) in plot.hourNames.zipWithNext()) assertTrue("${a.text} and ${b.text} at $scale", b.x - a.x > (a.width + b.width) / 2)
        }
        RuntimeEnvironment.setFontScale(1f)
    }

    /** The second line runs one degree over the first, right through where the numbers of the high values would stand. */
    @Test
    fun aNumberDoesNotLieOnTheSecondLineWhereThereIsRoom() {
        fun degrees(hour: Int) = 8 * sin(hour / 24.0 * 2 * Math.PI)
        val plot = plot(before = { HourValues(now, temperature = degrees(it) + 1) }) { HourValues(now, temperature = degrees(it)) }
        assertTrue("${plot.values.size}", plot.values.size >= 18)
        val letters = 13 * 2
        for (value in plot.values) for (x in listOf(value.x - value.width / 2, value.x, value.x + value.width / 2)) {
            val hour = (x / plot.area.hourWidth).toInt()
            val part = x / plot.area.hourWidth - hour
            val line = plot.before[hour] + (plot.before[hour + 1] - plot.before[hour]) * part
            assertTrue("${value.text} at ${value.x}: ${value.y}, the line at $line", line > value.y + letters * 0.2 || line < value.y - letters * 0.9)
        }
    }

    /** 0 and 30 degrees Celsius are 32 and 86 Fahrenheit. */
    @Test
    fun theScaleIsInTheUnitsOfTheUser() {
        val plot = plot(UnitSystem.US_CUSTOMARY) { HourValues(now, temperature = if (it % 24 < 12) 0.0 else 30.0) }
        assertEquals(listOf("20°", "40°", "60°", "80°", "100°"), plot.scaleTexts)
        assertTrue(plot.scale.low <= 32 && plot.scale.high >= 86)
        assertEquals("mph", plot(UnitSystem.US_CUSTOMARY, Measure.WIND) { HourValues(now, windKmh = 10.0) }.run { words.unit(measure) })
    }

    @Test
    fun aWindowKnowsWhetherItHasRain() {
        val plot = plot(measure = Measure.PRECIPITATION) { HourValues(now, precipitationMm = if (it == 100) 0.3 else if (it > 200) null else 0.0) }
        assertEquals(false, plot.hasRain(0, 72))
        assertEquals(true, plot.hasRain(60, 132))
        assertEquals(null, plot.hasRain(201, 239))
        // The rain of an hour fell before its time
        assertEquals(100, plot.hourAt(99.2f * plot.area.hourWidth))
    }

    /** WCAG 2.2: 3 to 1 for what is drawn, 4.5 to 1 for text, on each ground; what stands beside the chart on the page too. */
    @Test
    fun everyThemeCanBeRead() {
        val palettes = CurrentThemes.map(BoutiqueThemeEngine::getThemePalette)
        assertEquals(12, palettes.map { it.chart }.distinct().size)
        for ((theme, palette) in CurrentThemes.zip(palettes)) {
            val chart = palette.chart
            // Felt more than seen
            assertTrue("theme $theme", ColorUtils.calculateContrast(chart.night, chart.day) in 1.1..1.2)
            assertTrue("theme $theme: the night is the darker one", ColorUtils.calculateLuminance(chart.night) < ColorUtils.calculateLuminance(chart.day))
            for ((name, ground) in mapOf("night" to chart.night, "day" to chart.day, "today" to chart.today, "page" to palette.background)) {
                for (drawn in listOf(chart.happened, chart.before, chart.rain)) {
                    assertTrue("theme $theme, $name", ColorUtils.calculateContrast(drawn, ground) >= 3.0)
                }
                // The model's line of the past is paler than the measured one, and can still be seen
                val ofModel = ColorUtils.compositeColors(ColorUtils.setAlphaComponent(chart.happened, PaleLine.alphaOf(chart.happened, chart)), ground)
                assertTrue("theme $theme, $name: of the model ${ColorUtils.calculateContrast(ofModel, ground)}", ColorUtils.calculateContrast(ofModel, ground) >= 3.0)
                for (text in listOf(chart.label, chart.value)) assertTrue("theme $theme, $name: text", ColorUtils.calculateContrast(text, ground) >= 4.5)
            }
        }
    }

    /** Not a check: it prints what a picture costs once the code is warm. */
    @Test
    fun costOfAPicture() {
        val plot = plot { HourValues(now, temperature = 8 * sin(it / 4.0)) }
        val painter = HoursPainter(RuntimeEnvironment.getApplication().resources).apply { setColours(BoutiqueThemeEngine.DARK_PALETTE.chart) }
        val canvas = Canvas(Bitmap.createBitmap(1782, 600, Bitmap.Config.ARGB_8888))
        repeat(200) { painter.draw(canvas, plot, it * 5f, 40, 10f) }
        val start = System.nanoTime()
        repeat(100) { painter.draw(canvas, plot, it * 5f, 40, 10f) }
        println("A picture of the hours chart: ${(System.nanoTime() - start) / 100_000} µs")
    }

    private companion object {
        val CurrentThemes = com.weatherapp.libre.CurrentWeatherLookTest.THEMES
    }
}
