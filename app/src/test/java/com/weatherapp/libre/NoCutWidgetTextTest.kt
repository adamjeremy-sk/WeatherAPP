// Tests that no text of the three widgets is cut at their smallest size on a phone, in every language of the app, with usual, large and the largest letters.
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.io.File
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/** The sizes in dp are those that Android's guide gives for a phone held upright: 73 n - 16 wide for n columns, 118 m - 16 high for m rows. */
enum class Widget(val provider: Class<out BaseWeatherWidgetProvider>, val layout: Int, val width: Int, val height: Int) {
    WIDE_AND_HIGH(WeatherWidgetProvider4x2::class.java, R.layout.widget_layout_4x2, 276, 220),
    WIDE(WeatherWidgetProvider4x1::class.java, R.layout.widget_layout_4x1, 276, 102),
    SMALL(WeatherWidgetProvider2x1::class.java, R.layout.widget_layout_2x1, 130, 102)
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoCutWidgetTextTest {

    private val localeBefore = Locale.getDefault()

    /** When it names a folder, the widgets are drawn there. */
    private val folder = System.getenv("SCREEN_PICTURES")?.let(::File)

    @After
    fun tearDown() = endOfLook(localeBefore)

    /** The widget as the launcher has it, for a place with four tabs and long words and numbers. */
    private fun draw(widget: Widget, code: Int): View {
        val app = RuntimeEnvironment.getApplication()
        val denver = ZoneId.of("America/Denver") // Alberta's winter time differs between versions of the zone data
        // 26 December 2026 in Edmonton: the Moon rises after 8 PM and sets after 10 AM, the longest of each
        val now = LocalDateTime.parse("2026-12-26T16:00").atZone(denver).toInstant()
        val json = forecastJson(denver, now, -28.5).replace(""""weather_code":3,""", """"weather_code":$code,""")
            .replace(Regex(""""temperature_2m_(max|min)":\[[^]]*]""")) { """"temperature_2m_${it.groupValues[1]}":[${List(8) { -28 }.joinToString(",")}]""" }
        val preferences = LocationPreferences(app)
        preferences.saveTabCount(4)
        listOf(edmonton, montreal, sydney, edmonton.copy(id = 9L, name = "Vancouver")).forEachIndexed(preferences::saveTabLocation)
        preferences.storeForecastFile(edmonton, json, now.toEpochMilli())

        val manager = shadowOf(AppWidgetManager.getInstance(app))
        val id = manager.createWidget(widget.provider, widget.layout)
        manager.addBoundWidget(id, AppWidgetProviderInfo().also {
            it.provider = ComponentName(app, widget.provider)
            it.initialLayout = widget.layout
        })
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(app, id, Clock.fixed(now, ZoneOffset.UTC), isAfterSync = true) }
        shadowOf(app.mainLooper).idle()
        val view = manager.getViewFor(id)
        (view.parent as? ViewGroup)?.removeView(view)
        val density = app.resources.displayMetrics.density
        fun exactly(dp: Int) = MeasureSpec.makeMeasureSpec((dp * density).toInt(), MeasureSpec.EXACTLY)
        return FrameLayout(app).apply {
            addView(view)
            measure(exactly(widget.width), exactly(widget.height))
            layout(0, 0, measuredWidth, measuredHeight)
        }
    }

    /** The cut texts of the three widgets in [look], with the weather of code 2 and with every one of the longest texts. */
    private fun cutIn(look: Look, is24Hour: Boolean, leastLetters: Float): List<String> {
        look.set()
        initializeWorkManagerWithoutWidgetSync(RuntimeEnvironment.getApplication())
        ShadowSettings.set24HourTimeFormat(is24Hour)
        val longest = LongestTexts(RuntimeEnvironment.getApplication())
        val cut = Widget.entries.flatMap { widget ->
            val view = draw(widget, 2)
            save("widget-$widget-${look.language}-${(look.letters * 100).toInt()}${if (is24Hour) "-24h" else ""}".lowercase(), view)
            val asDrawn = view.cutTexts(leastLetters)
            val app = RuntimeEnvironment.getApplication()
            fun with(write: RemoteViews.() -> Unit): List<CutText> {
                RemoteViews(app.packageName, widget.layout).apply(write).reapply(app, (view as ViewGroup).getChildAt(0))
                view.layoutAgain()
                return view.cutTexts(leastLetters)
            }
            val replaced = longest.weather.flatMap { with { setCondition(widget.layout, it, look.letters) } } +
                longest.phasesOnWidget.flatMap { with { setNaturalLight(widget.layout, it) } } +
                if (widget == Widget.SMALL) longest.moon.flatMap { with { setTextViewText(R.id.tv_widget_moon_stage, it) } } else emptyList()
            (asDrawn + replaced).map { "$look | $widget • $it" }
        }
        return cut.distinct()
    }

    private fun View.layoutAgain() {
        measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    private fun check(language: String, is24Hour: Boolean = true, sizes: List<Float> = listOf(1f, 1.3f, 2f), leastLetters: Float = 8f) =
        assertEquals("", sizes.flatMap { cutIn(Look(language, it), is24Hour, leastLetters) }.joinToString("\n"))

    private fun save(name: String, view: View) {
        if (folder == null) return
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture).apply { drawColor(android.graphics.Color.WHITE) })
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The letters of every text of a widget, by its view. */
    private fun sizes(widget: Widget, look: Look): Map<Int, Float> {
        look.set()
        return draw(widget, 96).shownTexts().associate { it.id to it.textSize }
    }

    @Test
    fun noLettersAreSmallerWhereTheUserWantsThemLarger() {
        initializeWorkManagerWithoutWidgetSync(RuntimeEnvironment.getApplication())
        for (language in listOf("en", "fr", "ru")) for (widget in Widget.entries) {
            val usual = sizes(widget, Look(language, 1f))
            for (letters in listOf(1.3f, 2f)) {
                val smaller = sizes(widget, Look(language, letters)).filter { (id, size) -> size < usual.getValue(id) }
                val app = RuntimeEnvironment.getApplication()
                assertEquals("$widget, $language, $letters", "", smaller.keys.joinToString { "${app.resources.getResourceEntryName(it)} ${usual[it]} → ${smaller[it]}" })
            }
        }
    }

    /** Android refuses a text whose least size is not under its largest one, and then the whole widget. */
    @Test
    fun theWidgetsCanBeDrawnWithTheSmallestLetters() = check("en", is24Hour = false, sizes = listOf(0.7f), leastLetters = 6f)

    @Test
    fun english() = check("en", is24Hour = false)

    @Test
    fun french() = check("fr")

    @Test
    fun frenchWithAmAndPm() = check("fr", is24Hour = false, sizes = listOf(1f))

    @Test
    fun german() = check("de")

    @Test
    fun spanish() = check("es")

    @Test
    fun indonesian() = check("in")

    @Test
    fun portuguese() = check("pt")

    @Test
    fun russian() = check("ru")
}
