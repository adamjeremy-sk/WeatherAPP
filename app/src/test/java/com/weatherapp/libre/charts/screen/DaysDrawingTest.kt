// Tests what the days chart and the calendar are drawn from: the places of numbers and names, the weeks of a month, and the colours.
package com.weatherapp.libre.charts.screen

import androidx.core.graphics.ColorUtils
import com.weatherapp.libre.CurrentWeatherLookTest.Companion.THEMES
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.charts.DayValues
import com.weatherapp.libre.charts.HourValues
import com.weatherapp.libre.charts.NormalDay
import com.weatherapp.libre.charts.RecordDay
import com.weatherapp.libre.charts.berlin
import com.weatherapp.theme.BoutiqueThemeEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DaysDrawingTest {

    private val app = RuntimeEnvironment.getApplication()
    private val today = LocalDate.of(2026, 12, 27)

    @After
    fun tearDown() = RuntimeEnvironment.setFontScale(1f)

    /** 23 days that go up and down, with records so near that a number often meets their lines. */
    private fun days(origin: (LocalDate) -> Origin = { if (it < today) Origin.MEASURED else Origin.FORECAST }) = (0L until 23L).map { i ->
        val date = today.minusDays(7).plusDays(i)
        val high = -3 + 6 * sin(i * 0.9)
        val normal = NormalDay(meanMax = -9.0, meanMin = -19.0, meanPrecipitationMm = null, warmest = 5.0, warmestYear = 1999, coldest = -35.0, coldestYear = 1996)
        ChartDay(date, DayValues(date, high, high - 9), origin(date), null, normal, RecordDay(high + 3, 1999, high - 14, 1996), isRangeOfStations = true)
    }

    private fun plot(width: Int, height: Int): Pair<DaysPlot, Float> {
        val painter = DaysPainter(app.resources)
        val words = ChartWords(app, UnitSystem.METRIC, berlin.zone, today)
        val area = painter.area(width, height, words, Measure.TEMPERATURE, 23)
        return DaysPlot(DaysTable(today, days()), Measure.TEMPERATURE, words, area, painter.small, painter.strong) to painter.strong.textSize
    }

    @Test
    fun noTwoNumbersOrNamesTouchAndAllAreInside() {
        for ((letters, width) in listOf(1f to 1782, 1.3f to 1782, 2f to 1782, 2f to 1280, 1f to 1280)) {
            RuntimeEnvironment.setFontScale(letters)
            val (plot, size) = plot(width, maxOf(600, DaysPainter(app.resources).leastHeight))
            val numbers = plot.values.map { it.text }
            assertTrue("${numbers.size}", numbers.size >= 14)
            for ((i, a) in numbers.withIndex()) {
                assertTrue("${a.text} at ${a.y} of ${plot.area.top} to ${plot.area.bottom}", a.y - size * 0.75f >= plot.area.top - size * 0.5f && a.y <= plot.area.bottom + size * 0.1f)
                for (b in numbers.drop(i + 1)) assertTrue("${a.text} and ${b.text}, $letters", abs(a.x - b.x) >= (a.width + b.width) / 2 || abs(a.y - b.y) >= size * 0.75f)
            }
            for (names in listOf(plot.dayNames, plot.dayNumbers)) for ((i, a) in names.withIndex()) for (b in names.drop(i + 1)) {
                assertTrue("${a.text} and ${b.text}, $letters", abs(a.x - b.x) >= (a.width + b.width) / 2)
            }
            // The 27th is a Sunday; the word has no room in the columns of large letters
            assertEquals(if (letters == 1f && width == 1782) "Today" else "Sun", plot.dayNames.first().text)
            // Every column, or every second one, and so on: the names stand at equal distances
            val places = plot.dayNames.map { (it.x / plot.dayWidth).toInt() }.sorted()
            assertEquals("$letters, $width: $places", 1, places.zipWithNext { a, b -> b - a }.distinct().size)
        }
    }

    /**
     * The records are 3 degrees over each high and 5 under each low. A number is never beyond the mark of its day, where it
     * would be read as the record's, and touches none; where there is no room at all the mark is not drawn. Figures are about
     * three quarters of the letters' size high.
     */
    @Test
    fun aNumberStaysOnItsSideOfTheMark() {
        for ((letters, height) in listOf(1f to 600, 1.3f to 600, 2f to 500)) {
            RuntimeEnvironment.setFontScale(letters)
            val (plot, size) = plot(1782, height)
            for (number in plot.values) {
                val isHigh = number.isHigh
                val top = number.text.y - size * 0.74f
                val mark = (if (isHigh) plot.warmestMarks else plot.coldestMarks)[number.day]
                val what = "$letters: ${number.text.text} of day ${number.day}, $top to ${number.text.y}, the mark at $mark"
                if (!mark.isNaN()) assertTrue(what, if (isHigh) top > mark else number.text.y < mark)
                assertEquals(what, number.coversMark, mark.isNaN())
                // Near its own point, sideways or up and down
                val point = (if (isHigh) plot.highs else plot.lows)[number.day]
                assertTrue(what, abs(number.text.x - plot.middle(number.day)) < number.text.width / 2 + size && abs(number.text.y - size * 0.37f - point) < size * 1.6f)
            }
            if (letters == 1f) assertTrue("With usual letters every mark is drawn", plot.values.none { it.coversMark })
        }
    }

    /** Bismarck's January 4 with large letters: a high of -1.6 and a low of -4.7 near to each other, and the record not far over them. */
    @Test
    fun theNumbersOfAHighAndALowNearToEachOtherDoNotLieOnEachOther() {
        for (letters in listOf(1f, 1.5f, 2f)) for (gap in listOf(2.0, 3.0, 6.0)) for (record in listOf(1.0, 4.0, 9.0, 16.0)) {
            RuntimeEnvironment.setFontScale(letters)
            val days = List(17) { i ->
                val date = today.minusDays(7).plusDays(i.toLong())
                val high = 4 * sin(i * 0.7) - 1.6
                ChartDay(date, DayValues(date, high, high - gap), Origin.MEASURED, null, null, RecordDay(high + record, 1999, high - 38, 1990), isRangeOfStations = true)
            }
            val painter = DaysPainter(app.resources)
            val words = ChartWords(app, UnitSystem.METRIC, berlin.zone, today)
            val plot = DaysPlot(DaysTable(today, days), Measure.TEMPERATURE, words, painter.area(1782, painter.leastHeight, words, Measure.TEMPERATURE, 17), painter.small, painter.strong)
            val size = painter.strong.textSize
            for ((i, a) in plot.values.withIndex()) for (b in plot.values.drop(i + 1)) assertTrue(
                "$letters, $gap, $record: ${a.text.text} of ${a.day} and ${b.text.text} of ${b.day}",
                abs(a.text.x - b.text.x) >= (a.text.width + b.text.width) / 2 || abs(a.text.y - b.text.y) >= size * 0.74f
            )
        }
    }

    /** A flat line at 7 with the record 2 over it, as in Bismarck on December 25: there is room under the point. */
    @Test
    fun aHighUnderItsRecordHasItsNumberUnderThePoint() {
        fun day(i: Int, high: Double) = today.minusDays(7).plusDays(i.toLong()).let { date ->
            ChartDay(date, DayValues(date, high, -14.0), Origin.MEASURED, null, null, RecordDay(if (i == 5) 9.4 else 14.0, 1999, -40.0, 1990), isRangeOfStations = true)
        }
        val days = List(17) { day(it, if (it == 5) 7.2 else 3.0) }
        val painter = DaysPainter(app.resources)
        val words = ChartWords(app, UnitSystem.METRIC, berlin.zone, today)
        val plot = DaysPlot(DaysTable(today, days), Measure.TEMPERATURE, words, painter.area(1782, 640, words, Measure.TEMPERATURE, 17), painter.small, painter.strong)
        val number = plot.values.single { it.text.text == "7°" }
        assertTrue("${number.text.y} and the point at ${plot.highs[5]}", number.text.y > plot.highs[5] && !number.coversMark)
        assertTrue("The others stay over theirs", plot.values.filter { it.text.text == "3°" }.all { it.text.y < plot.highs[it.day] })
    }

    @Test
    fun theScaleEndsWhereTheValuesDo() {
        val scale = ValueScale.exactly(-41.5, 8.2, mostLines = 7)
        assertEquals(listOf(-40.0, -30.0, -20.0, -10.0, 0.0), scale.lines)
        assertEquals(0f, scale.heightOf(-41.5), 0f)
        assertEquals(1f, scale.heightOf(8.2), 0f)
    }

    /** In the data of CLDR the weeks of Germany, France, Spain and Russia begin on Monday, those of the U.S., Canada, Brazil and Indonesia on Sunday. */
    @Test
    fun theWeekIsThatOfThePhoneElseOfTheLanguage() {
        fun first(phone: String, app: String) = FirstDayOfWeek.of(Locale.forLanguageTag(phone), Locale.forLanguageTag(app))
        // A phone without a region, and the languages of the app's own list
        for (language in listOf("de", "fr", "es", "ru")) assertEquals(language, DayOfWeek.MONDAY, first(language, language))
        for (language in listOf("en", "en-US", "en-CA", "fr-CA", "pt-BR", "id")) assertEquals(language, DayOfWeek.SUNDAY, first("en", language))
        // The region of the phone goes before the language of the app
        assertEquals(DayOfWeek.SUNDAY, first("en-CA", "de"))
        assertEquals(DayOfWeek.SUNDAY, first("fr-CA", "fr"))
        assertEquals(DayOfWeek.MONDAY, first("de-DE", "en"))
        // And what the user has set before both
        assertEquals(DayOfWeek.MONDAY, first("en-US-u-fw-mon", "en"))
        assertEquals(DayOfWeek.SATURDAY, first("de-DE-u-fw-sat", "de"))
    }

    /** December 2026 begins on a Tuesday; February 2027 on a Monday and has 28 days. */
    @Test
    fun theWeeksBeginAsOnThePhone() {
        fun table(month: YearMonth, first: DayOfWeek) = MonthTable(month, DaysTable(today, (1..month.lengthOfMonth()).map { ChartDay(month.atDay(it), null, Origin.FORECAST, null, null, null, isRangeOfStations = false) }), first)
        val sunday = table(YearMonth.of(2026, 12), DayOfWeek.SUNDAY)
        assertEquals(DayOfWeek.SUNDAY, sunday.weekdays.first())
        assertEquals(2 to 5, sunday.columnOf(0) to sunday.weeks)
        assertEquals(null, sunday.indexAt(0, 1))
        assertEquals(0, sunday.indexAt(0, 2))
        // The 27th is a Sunday
        assertEquals(26, sunday.indexAt(4, 0))
        val monday = table(YearMonth.of(2026, 12), DayOfWeek.MONDAY)
        assertEquals(1, monday.columnOf(0))
        assertEquals(6, monday.columnOf(26))
        assertEquals(4, table(YearMonth.of(2027, 2), DayOfWeek.MONDAY).weeks)
        // January 2028 begins on a Saturday: 31 days in six weeks
        assertEquals(6, table(YearMonth.of(2028, 1), DayOfWeek.SUNDAY).weeks)
    }

    /** High -7 and low -17 are 2 degrees over the normal -9 and -19. */
    @Test
    fun onlyAStationsDayAndAForecastAreHeldAgainstTheRangeOfAStation() {
        val normal = NormalDay(-9.0, -19.0, null, 5.0, 1999, -35.0, 1996)
        fun day(origin: Origin, isRangeOfStations: Boolean = true) = ChartDay(today, DayValues(today, -7.0, -17.0), origin, null, normal, null, isRangeOfStations).fromNormal
        assertEquals(2.0, day(Origin.MEASURED)!!, 1e-9)
        assertEquals(2.0, day(Origin.FORECAST)!!, 1e-9)
        assertEquals(2.0, day(Origin.FROM_HOURS)!!, 1e-9)
        assertEquals(null, day(Origin.OF_MODEL))
        for (origin in Origin.entries) assertEquals(null, day(origin, isRangeOfStations = false))
    }

    /** 5 mm more than forecast: with the unit in the text of the app, and no space at which the line could break. */
    @Test
    fun aDifferenceKeepsNumberAndUnitTogether() {
        val time = Instant.parse("2026-12-26T12:00:00Z")
        fun hour(measured: HourValues, before: HourValues) = ChartHour(time, measured, isMeasured = true, ofModel = null, before = before, forecast = null)
        fun words(units: UnitSystem) = ChartWords(app, units, berlin.zone, today)
        val rain = hour(HourValues(time, precipitationMm = 6.27), HourValues(time, precipitationMm = 1.27))
        assertEquals("5.0\u00A0mm more than forecast", words(UnitSystem.METRIC).about(rain, Measure.PRECIPITATION).last().text)
        // 0.25 and 0.05 inches
        val inches = hour(HourValues(time, precipitationMm = 6.35), HourValues(time, precipitationMm = 1.27))
        assertEquals("0.20\u00A0in more than forecast", words(UnitSystem.US_CUSTOMARY).about(inches, Measure.PRECIPITATION).last().text)
        val wind = hour(HourValues(time, windKmh = 10.0), HourValues(time, windKmh = 22.0))
        assertEquals("12\u00A0km/h less wind than forecast", words(UnitSystem.METRIC).about(wind, Measure.WIND).last().text)
    }

    /** WCAG 2.2: the lines 3 to 1 on the page, on the band and on today's column; the numbers 4.5 to 1, also on every tile of the calendar. */
    @Test
    fun everyThemeCanBeRead() {
        for (theme in THEMES) {
            val palette = BoutiqueThemeEngine.getThemePalette(theme)
            val chart = palette.chart
            for (ground in listOf(palette.background, palette.surfaceCard, chart.normal, chart.today)) {
                for (line in listOf(chart.high, chart.low)) assertTrue("theme $theme", ColorUtils.calculateContrast(line, ground) >= 3.0)
                assertTrue("theme $theme: number", ColorUtils.calculateContrast(chart.value, ground) >= 4.5)
            }
            for (fromNormal in listOf(null, -20.0, -9.0, -6.0, -3.0, -1.0, 0.0, 1.0, 3.0, 6.0, 9.0, 20.0)) {
                assertTrue("theme $theme: $fromNormal", ColorUtils.calculateContrast(chart.value, MonthPlot.tileColour(chart, fromNormal)) >= 4.5)
            }
        }
    }

    /** The bars of the forecasts: the accent of the theme 3 to 1 on the page, and lighter or darker than the others, not only of another colour. */
    @Test
    fun theForecastInUseStandsOutInEveryTheme() {
        for (theme in THEMES) {
            val palette = BoutiqueThemeEngine.getThemePalette(theme)
            val others = ColorUtils.compositeColors(ColorUtils.setAlphaComponent(palette.chart.label, ScoresChartView.FAINT), palette.background)
            assertTrue("theme $theme", ColorUtils.calculateContrast(palette.chart.happened, palette.background) >= 3.0)
            assertTrue("theme $theme: the others", ColorUtils.calculateContrast(palette.chart.happened, others) >= 1.8)
        }
    }

    @Test
    fun costOfAPicture() {
        val painter = DaysPainter(app.resources)
        val palette = BoutiqueThemeEngine.getThemePalette(THEMES.first())
        painter.setColours(palette.chart, palette.background)
        val (plot, _) = plot(1782, 600)
        val canvas = android.graphics.Canvas(android.graphics.Bitmap.createBitmap(1782, 600, android.graphics.Bitmap.Config.ARGB_8888))
        val start = System.nanoTime()
        repeat(100) { painter.draw(canvas, plot, picked = 3) }
        println("A picture of the days: ${ChronoUnit.MICROS.between(Instant.EPOCH, Instant.EPOCH.plusNanos((System.nanoTime() - start) / 100))} microseconds")
    }
}
