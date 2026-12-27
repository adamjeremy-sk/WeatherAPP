// Tests that 12-hour times, which are longer, are whole in the rows and widgets of a 720 px wide phone, also with large letters.
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.view.ContextThemeWrapper
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.almanac.LunarDayAdapter
import com.weatherapp.libre.almanac.MoonAlmanacDay
import com.weatherapp.libre.lunar.MoonPhaseCalculator
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** 720 px at xhdpi. The longest times have two digits in the hour: 10:45 PM – 12:08 AM. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimeRowsFitTest {

    private val app = RuntimeEnvironment.getApplication()
    private val zone: ZoneId = ZoneId.of("America/Toronto")
    private val wrong = mutableListOf<String>()

    @Before
    fun setUp() = ShadowSettings.set24HourTimeFormat(false)

    @After
    fun tearDown() = RuntimeEnvironment.setFontScale(1f)

    private fun at(text: String): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()

    private fun View.shownTexts(): List<TextView> = when {
        visibility != View.VISIBLE -> emptyList()
        this is TextView -> listOf(this).filter { it.text.isNotEmpty() }
        this is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).shownTexts() }
        else -> emptyList()
    }

    /** Not cut at its end or its foot, and no line is broken within a time. */
    private fun checkWhole(place: String, view: TextView) {
        val text = view.text.toString()
        val layout = view.layout
        if (layout == null || view.width == 0) {
            wrong += "$place: '$text' has no room"
            return
        }
        if ((0 until layout.lineCount).any { layout.getEllipsisCount(it) > 0 }) wrong += "$place: '$text' is cut at its end"
        if (layout.height > view.height - view.paddingTop - view.paddingBottom) wrong += "$place: '$text' is cut at its foot"
        for (time in Regex("""\d{1,2}:\d{2}\h[AP]M""").findAll(text)) {
            if (layout.getLineForOffset(time.range.first) != layout.getLineForOffset(time.range.last)) {
                wrong += "$place: '${time.value}' is broken"
            }
        }
    }

    /** The first row of [adapter], as wide as the page, with every one of its texts whole. */
    private fun <H : RecyclerView.ViewHolder> checkRow(place: String, adapter: RecyclerView.Adapter<H>, expand: Int? = null) {
        val parent = FrameLayout(ContextThemeWrapper(app, R.style.Theme_WeatherAPP))
        val holder = adapter.createViewHolder(parent, 0)
        adapter.bindViewHolder(holder, 0)
        if (expand != null) {
            holder.itemView.let { it.findViewById<View>(expand) ?: it }.performClick()
            adapter.bindViewHolder(holder, 0)
        }
        parent.addView(holder.itemView)
        val width = (360 * app.resources.displayMetrics.density).toInt()
        parent.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        parent.layout(0, 0, parent.measuredWidth, parent.measuredHeight)
        parent.shownTexts().forEach { checkWhole(place, it) }
    }

    private fun checkTheRows() {
        val from = at("2026-12-20T22:45")
        val to = at("2026-12-21T00:08")
        val phases = SolarPhaseAdapter()
        val phase = SolarPhaseDetail(
            1, "Astronomical Twilight", SolarPhaseKind.ASTRONOMICAL_TWILIGHT_MORNING, "", "10h 45m", "", startInstant = from, endInstant = to
        )
        phases.submitList(listOf(SolarPhaseText.withShownMinutes(phase.copy(timeRangeText = "x"), zone, is24Hour = false)))
        checkRow("Natural Light", phases)

        val darkSky = DarkSkyWindowAdapter()
        darkSky.submitList(listOf(DarkSkyWindow(from, to, 630, "Excellent", 100, "")), isMultiNight = true, zoneId = zone)
        checkRow("Dark Sky", darkSky)

        val nights = NightVisibilityPeriodAdapter()
        nights.submitList(listOf(VisibilityPeriod(from, to, "No Natural Light", 0.1, 1.0, "", "100% Cloud Cover")), isMultiNight = true, zoneId = zone)
        checkRow("Night Visibility", nights)

        val solunar = SolunarDayAdapter()
        val period = SolunarPeriod(from, to, "Major", "Transit")
        solunar.submitList(
            listOf(
                SolunarDaySummary(
                    date = LocalDate.of(2026, 12, 20), phaseName = "", illumination = 1.0, moonrise = from, moonset = to,
                    transit = from, nadir = to, majorPeriods = listOf(period, period), minorPeriods = listOf(period, period),
                    rating = 100, ratingLabel = ""
                )
            ),
            zoneId = zone
        )
        checkRow("Solunar", solunar, expand = View.NO_ID)

        val calendar = LunarDayAdapter()
        calendar.submitData(
            listOf(
                MoonAlmanacDay(
                    date = LocalDate.of(2026, 12, 23), primaryPhase = MoonPhaseCalculator.phaseAt(at("2026-12-23T12:00")),
                    distanceKm = 400000.0, eclipseInfo = null, moonrise = from, moonset = to,
                    exactPhasePeakTime = at("2026-12-23T22:45"), isSupermoon = true
                )
            ),
            1, zone
        )
        checkRow("Lunar Calendar", calendar, expand = R.id.cardLunarDay)
        assertEquals("", wrong.distinct().joinToString("\n"))
    }

    @Test
    fun rowsInEnglish() = checkTheRows()

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi")
    fun rowsInFrench() = checkTheRows()

    @Test
    @Config(fontScale = 2f)
    fun rowsInEnglishWithTheLargestLetters() = checkTheRows()

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi", fontScale = 2f)
    fun rowsInFrenchWithTheLargestLetters() = checkTheRows()

    /** The largest scale at which the columns of the rows still stand side by side. */
    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi", fontScale = 1.3f)
    fun rowsInFrenchWithLargeLetters() = checkTheRows()

    /** The times of the main page's rows; the longest is the night's, whose name of the darkness follows it. */
    private fun checkTheSectionRows() {
        val screen = MainScreenHarness()
        try {
            screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
            screen.open()
            screen.holdTheClock()
            screen.await("the last fact") {
                screen.row(InlineSubTab.LUNAR_CALENDAR).findViewById<View>(R.id.tvSectionFact).visibility == View.VISIBLE
            }
            val (from, to) = unbroken("10:45 PM") to unbroken("12:08 AM")
            for (category in listOf("No Natural Light", "Moderate Light")) {
                val name = VisibilityPeriod(Instant.EPOCH, Instant.EPOCH, category, 0.0, 0.0, "", null).getLocalizedCategory(screen.main)
                val text = screen.main.getString(R.string.fact_hours, from, to, name)
                screen.main.mainSections.setFact(InlineSubTab.NIGHT_VISIBILITY, SectionFact(text, text))
                screen.idle()
                val root = screen.main.binding.root
                root.measure(
                    MeasureSpec.makeMeasureSpec(720, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(1480, MeasureSpec.EXACTLY)
                )
                root.layout(0, 0, 720, 1480)
                val line = screen.row(InlineSubTab.NIGHT_VISIBILITY).findViewById<TextView>(R.id.tvSectionFact)
                assertEquals(text, line.text.toString())
                checkWhole("section row", line)
            }
        } finally {
            screen.close()
        }
        assertEquals("", wrong.distinct().joinToString("\n"))
    }

    @Test
    fun sectionRowsInEnglish() = checkTheSectionRows()

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi")
    fun sectionRowsInFrench() = checkTheSectionRows()

    @Test
    @Config(fontScale = 2f)
    fun sectionRowsInEnglishWithTheLargestLetters() = checkTheSectionRows()

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi", fontScale = 2f)
    fun sectionRowsInFrenchWithTheLargestLetters() = checkTheSectionRows()

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi", fontScale = 1.3f)
    fun sectionRowsInFrenchWithLargeLetters() = checkTheSectionRows()

    /** The widgets at their sizes on such a phone. With the largest letters their fixed height holds only a part, as before. */
    private fun checkTheWidgets() {
        initializeWorkManagerWithoutWidgetSync(app)
        val preferences = LocationPreferences(app)
        preferences.saveTabCount(1)
        preferences.saveTabLocation(0, edmonton)
        val denver = ZoneId.of("America/Denver") // Alberta's winter time differs between versions of the zone data
        // 26 December 2026 in Edmonton: the Moon rises after 8 PM and sets after 10 AM, the longest of each.
        val now = LocalDateTime.parse("2026-12-26T16:00").atZone(denver).toInstant()
        preferences.storeForecast(edmonton, denver, now, 5.5)
        val manager = shadowOf(AppWidgetManager.getInstance(app))
        val widgets = listOf(
            Triple(WeatherWidgetProvider4x2::class.java, R.layout.widget_layout_4x2, 340 to 180),
            Triple(WeatherWidgetProvider4x1::class.java, R.layout.widget_layout_4x1, 340 to 100),
            Triple(WeatherWidgetProvider2x1::class.java, R.layout.widget_layout_2x1, 170 to 100)
        )
        val lines = listOf(
            R.id.tv_widget_sunrise, R.id.tv_widget_sunset, R.id.tv_widget_moonrise, R.id.tv_widget_moonset, R.id.tv_widget_condition
        )
        for ((provider, layout, size) in widgets) {
            val id = manager.createWidget(provider, layout)
            manager.addBoundWidget(id, AppWidgetProviderInfo().also {
                it.provider = ComponentName(app, provider)
                it.initialLayout = layout
            })
            runBlocking { WidgetSyncWorker.rebuildAndUpdate(app, id, Clock.fixed(now, ZoneOffset.UTC), isAfterSync = true) }
            shadowOf(app.mainLooper).idle()
            val view = manager.getViewFor(id)
            (view.parent as? ViewGroup)?.removeView(view)
            val host = FrameLayout(app).apply { addView(view) }
            val density = app.resources.displayMetrics.density
            host.measure(
                MeasureSpec.makeMeasureSpec((size.first * density).toInt(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec((size.second * density).toInt(), MeasureSpec.EXACTLY)
            )
            host.layout(0, 0, host.measuredWidth, host.measuredHeight)
            val shown = host.shownTexts().filter { it.id in lines }
            val name = app.resources.getResourceEntryName(layout)
            // Under each other in one view: the sunrise and sunset, and on the smallest widget the moonrise and moonset
            val views = if (layout == R.layout.widget_layout_2x1) 3 else 4
            assertEquals("$name: ${shown.map { it.text }}", views, shown.size)
            shown.forEach { checkWhole(name, it) }
        }
        assertEquals("", wrong.distinct().joinToString("\n"))
    }

    @Test
    fun widgetsInEnglish() = checkTheWidgets()

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi")
    fun widgetsInFrench() = checkTheWidgets()
}
