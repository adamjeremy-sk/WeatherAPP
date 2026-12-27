// Draws the pages and widgets that show times of day, with 12-hour times, to look at. Runs only when TIME_PICTURES names a folder.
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
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h3000dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimePicturesTest {

    private val folder = System.getenv("TIME_PICTURES")?.let(::File)
    private lateinit var screen: MainScreenHarness

    @Before
    fun setUp() {
        assumeTrue("TIME_PICTURES is not set", folder != null)
        ShadowSettings.set24HourTimeFormat(false)
        screen = MainScreenHarness()
        screen.setAnimations(false)
        screen.phoneIn("America/Edmonton")
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
    }

    @After
    fun tearDown() {
        if (::screen.isInitialized) screen.close()
        RuntimeEnvironment.setFontScale(1f)
    }

    private fun settle() = repeat(30) {
        shadowOf(screen.app.mainLooper).idleFor(Duration.ofMillis(100))
        Thread.sleep(50) // what is worked out off the main thread
    }

    private fun save(name: String, view: View) {
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        canvas.drawColor(android.graphics.Color.WHITE)
        view.draw(canvas)
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun drawEverything(language: String) {
        screen.preferences.saveThemeMode(LocationPreferences.THEME_LIGHT)
        screen.open()
        settle()
        save("$language-main", screen.main.binding.root)
        val pages = listOf(
            Triple(InlineSubTab.NATURAL_LIGHT, "natural-light", null),
            Triple(InlineSubTab.DARK_SKY, "dark-sky", null),
            Triple(InlineSubTab.SOLUNAR, "solunar", R.id.rvSolunarDays),
            Triple(InlineSubTab.LUNAR_CALENDAR, "lunar-calendar", R.id.rvInlineLunarWeek),
            Triple(InlineSubTab.NIGHT_VISIBILITY, "night-visibility", null)
        )
        for ((section, name, opened) in pages) {
            screen.tap(section)
            settle()
            if (opened != null) {
                val row = screen.main.findViewById<RecyclerView>(opened).getChildAt(0)
                (row.findViewById<View>(R.id.cardLunarDay) ?: row).performClick()
                settle()
            }
            save("$language-$name", screen.page(section))
        }
        drawWidget("$language-widget-4x2", WeatherWidgetProvider4x2::class.java, R.layout.widget_layout_4x2, 340, 180)
        drawWidget("$language-widget-4x1", WeatherWidgetProvider4x1::class.java, R.layout.widget_layout_4x1, 340, 90)
        drawWidget("$language-widget-2x1", WeatherWidgetProvider2x1::class.java, R.layout.widget_layout_2x1, 170, 90)
    }

    private fun drawWidget(name: String, provider: Class<out BaseWeatherWidgetProvider>, layout: Int, width: Int, height: Int) {
        val manager = shadowOf(AppWidgetManager.getInstance(screen.app))
        val id = manager.createWidget(provider, layout)
        manager.addBoundWidget(id, AppWidgetProviderInfo().also {
            it.provider = ComponentName(screen.app, provider)
            it.initialLayout = layout
        })
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(screen.app, id, isAfterSync = true) }
        settle()
        val view = manager.getViewFor(id)
        val density = screen.app.resources.displayMetrics.density
        (view.parent as? ViewGroup)?.removeView(view)
        val host = FrameLayout(screen.main).apply { addView(view) }
        host.measure(
            MeasureSpec.makeMeasureSpec((width * density).toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec((height * density).toInt(), MeasureSpec.EXACTLY)
        )
        host.layout(0, 0, host.measuredWidth, host.measuredHeight)
        save(name, host)
    }

    @Test
    fun english() = drawEverything("en")

    @Test
    @Config(qualifiers = "fr-w360dp-h3000dp-xhdpi")
    fun french() = drawEverything("fr")

    @Test
    @Config(qualifiers = "fr-w360dp-h6000dp-xhdpi")
    fun frenchWith24HoursAndTheLargestLetters() {
        ShadowSettings.set24HourTimeFormat(true)
        RuntimeEnvironment.setFontScale(2f)
        drawEverything("fr-x2-24h")
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h6000dp-xhdpi")
    fun frenchWithTheLargestLetters() {
        RuntimeEnvironment.setFontScale(2f)
        drawEverything("fr-x2")
    }
}
