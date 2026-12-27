// Draws the day and night condition icons, the main page at night, the hours across a sunset and the widgets at night, to look at.
// Runs only when NIGHT_PICTURES names a folder.
package com.weatherapp.libre

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import com.weatherapp.theme.ColorPalette
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w400dp-h840dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NightPictureTest {

    private val folder = System.getenv("NIGHT_PICTURES")?.let(::File)

    @Before
    fun setUp() = assumeTrue("NIGHT_PICTURES is not set", folder != null)

    private fun save(name: String, view: View) {
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Each day icon above its night one, small as in the list and large as on the card, in both themes. */
    @Test
    fun icons() {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_WeatherAPP)
        val pairs = listOf(
            R.drawable.ic_condition_clear_sky to R.drawable.ic_condition_clear_night,
            R.drawable.ic_condition_mainly_clear to R.drawable.ic_condition_mainly_clear_night,
            R.drawable.ic_condition_partly_cloudy to R.drawable.ic_condition_partly_cloudy_night
        )
        for ((theme, mode) in listOf("light" to LocationPreferences.THEME_LIGHT, "dark" to LocationPreferences.THEME_DARK)) {
            val palette = ColorPalette.forMode(mode, context)
            val sheet = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(palette.surfaceCard)
            }
            for (size in listOf(64, 192)) {
                for (isNight in listOf(false, true)) {
                    val row = LinearLayout(context)
                    for ((day, night) in pairs) {
                        val icon = ImageView(context)
                        icon.setImageResource(if (isNight) night else day)
                        icon.setColorFilter(palette.brandPrimary)
                        row.addView(icon, LinearLayout.LayoutParams(size, size).apply { setMargins(16, 16, 16, 16) })
                    }
                    sheet.addView(row)
                }
            }
            sheet.measure(View.MeasureSpec.makeMeasureSpec(0, 0), View.MeasureSpec.makeMeasureSpec(0, 0))
            sheet.layout(0, 0, sheet.measuredWidth, sheet.measuredHeight)
            save("icons-$theme", sheet)
        }
    }

    private val night = java.time.LocalDateTime.parse("2026-01-15T02:00").atZone(edmontonZone).toInstant()

    private fun clearAnswer(fetched: java.time.Instant): String =
        forecastJson(edmontonZone, fetched, -12.0).replace("\"weather_code\":3", "\"weather_code\":0")

    private fun themes() = listOf("light" to LocationPreferences.THEME_LIGHT, "dark" to LocationPreferences.THEME_DARK)

    @Test
    fun currentWeatherAtNight() {
        for ((theme, mode) in themes()) {
            val screen = MainScreenHarness()
            screen.preferences.saveThemeMode(mode)
            screen.preferences.storeForecastFile(edmonton, clearAnswer(night), night.toEpochMilli())
            screen.open()
            screen.awaitFailedLoad()
            save("current-night-$theme", screen.main.binding.root)
            screen.close()
        }
    }

    /** Sunset in Edmonton in mid-January is about 16:50. */
    @Test
    fun hoursAcrossASunset() {
        val controller = org.robolectric.Robolectric.buildActivity(androidx.appcompat.app.AppCompatActivity::class.java)
        val activity = controller.get()
        activity.setTheme(R.style.Theme_WeatherAPP)
        controller.setup()
        for ((theme, mode) in themes()) {
            val palette = ColorPalette.forMode(mode, activity)
            val adapter = HourlyForecastAdapter()
            adapter.setPalette(palette)
            val hours = (0L until 6L).map {
                val time = java.time.Instant.parse("2100-01-15T21:00:00Z").plusSeconds(3600 * it)
                HourlyForecast(time = time, temperature = -10.0 - it, weatherCode = listOf(0, 1, 2)[(it % 3).toInt()])
            }
            adapter.submitForecastData(hours, "America/Edmonton", edmonton)
            val list = androidx.recyclerview.widget.RecyclerView(activity)
            list.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(activity)
            list.adapter = adapter
            list.setBackgroundColor(palette.surfaceCard)
            activity.setContentView(list)
            org.robolectric.Shadows.shadowOf(activity.mainLooper).idle()
            save("hours-across-sunset-$theme", list)
        }
    }

    @Test
    fun widgetsAtNight() = widgets("widget")

    @Test
    @Config(qualifiers = "fr-w400dp-h840dp-xhdpi")
    fun widgetsAtNightInFrench() = widgets("widget-french")

    /** The condition icon of the widgets is white without a tint, so it shows in the dark only. */
    @Test
    @Config(qualifiers = "en-w400dp-h840dp-night-xhdpi")
    fun widgetsAtNightInTheDarkTheme() = widgets("widget-dark")

    private fun widgets(name: String) {
        val context = RuntimeEnvironment.getApplication()
        initializeWorkManagerWithoutWidgetSync(context)
        val preferences = LocationPreferences(context)
        preferences.saveTabCount(1)
        preferences.saveTabLocation(0, edmonton)
        preferences.storeForecastFile(edmonton, clearAnswer(night), night.toEpochMilli())
        val manager = org.robolectric.Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(context))
        // The smallest size of each and one as a phone gives it
        val sizes = listOf(
            Triple(WeatherWidgetProvider4x2::class.java, R.layout.widget_layout_4x2, listOf(250 to 110, 250 to 180, 360 to 180)),
            Triple(WeatherWidgetProvider4x1::class.java, R.layout.widget_layout_4x1, listOf(360 to 90)),
            Triple(WeatherWidgetProvider2x1::class.java, R.layout.widget_layout_2x1, listOf(180 to 90))
        )
        for ((provider, layout, dimensions) in sizes) {
            val id = manager.createWidget(provider, layout)
            manager.addBoundWidget(id, android.appwidget.AppWidgetProviderInfo().also {
                it.provider = android.content.ComponentName(context, provider)
                it.initialLayout = layout
            })
            kotlinx.coroutines.runBlocking {
                WidgetSyncWorker.rebuildAndUpdate(context, id, java.time.Clock.fixed(night, java.time.ZoneOffset.UTC), isAfterSync = true)
            }
            org.robolectric.Shadows.shadowOf(context.mainLooper).idle()
            val view = manager.getViewFor(id)
            val density = context.resources.displayMetrics.density
            for ((width, height) in dimensions) {
                view.measure(
                    View.MeasureSpec.makeMeasureSpec((width * density).toInt(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec((height * density).toInt(), View.MeasureSpec.EXACTLY)
                )
                view.layout(0, 0, view.measuredWidth, view.measuredHeight)
                save("$name-${provider.simpleName.takeLast(3)}-${width}x$height", view)
            }
        }
    }
}
