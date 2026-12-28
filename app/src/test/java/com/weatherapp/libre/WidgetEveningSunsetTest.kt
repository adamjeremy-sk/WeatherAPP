// Tests that the widgets show the sunset of the date's evening, also where it falls after midnight, and not the calendar's.
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.TextView
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetEveningSunsetTest {

    private lateinit var context: Context

    private val utqiagvik = LocationItem(
        id = 1L, name = "Utqiagvik", admin1 = "", country = "", countryCode = "US", latitude = 71.2906, longitude = -156.7886
    )

    private val layouts = listOf(
        WeatherWidgetProvider4x2::class.java to R.layout.widget_layout_4x2,
        WeatherWidgetProvider4x1::class.java to R.layout.widget_layout_4x1,
        WeatherWidgetProvider2x1::class.java to R.layout.widget_layout_2x1
    )

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        ShadowSettings.set24HourTimeFormat(true)
        // Creating a widget enqueues a sync, which does nothing here, so no test touches the network.
        initializeWorkManagerWithoutWidgetSync(context)
        for (name in listOf("weather_location_prefs", "widget_prefs")) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().apply()
        }
        val prefs = LocationPreferences(context)
        context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
            .edit().putInt("app_location_tab_count", 1).apply()
        prefs.saveTabLocation(0, utqiagvik)
        val model = prefs.getActiveModelForLocation(utqiagvik).openMeteoKey
        val key = String.format(Locale.US, "cache_v2_%.4f_%.4f_%s", utqiagvik.latitude, utqiagvik.longitude, model)
        prefs.savePersistentCache(key, FORECAST_JSON, NOON.toEpochMilli())
    }

    @Test
    fun everyWidgetShowsTheSunsetAfterNoon() {
        for ((provider, layout) in layouts) {
            val sunset = drawnWidget(provider, layout).findViewById<TextView>(R.id.tv_widget_sunset)
            assertEquals(View.VISIBLE, sunset.visibility)
            assertTrue("${provider.simpleName} shows '${sunset.text}'", sunset.text.toString() in EVENING_SUNSET)
        }
    }

    @Test
    @Config(qualifiers = "fr")
    fun theWidgetLabelsAreInFrench() {
        for ((provider, layout) in layouts) {
            val widget = drawnWidget(provider, layout)
            // The forecast below has no daily values.
            assertEquals("Max —— / Min ——", widget.findViewById<TextView>(R.id.tv_widget_high_low).text.toString())
            if (layout == R.layout.widget_layout_2x1) continue // It shows arrows for the Moon.
            val rise = widget.findViewById<TextView>(R.id.tv_widget_moonrise).text.toString()
            val set = widget.findViewById<TextView>(R.id.tv_widget_moonset).text.toString()
            assertTrue(rise, rise.startsWith("Lever de lune\u00a0: "))
            assertTrue(set, set.startsWith("Coucher de lune\u00a0: "))
            if (layout != R.layout.widget_layout_4x2) continue
            val timings = widget.findViewById<TextView>(R.id.tv_widget_lunar_timings).text.toString()
            assertTrue(timings, timings.startsWith("Transit\u00a0: ") && "  •  Nadir\u00a0: " in timings)
        }
    }

    private fun drawnWidget(provider: Class<out BaseWeatherWidgetProvider>, layout: Int): View {
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        val id = manager.createWidget(provider, layout)
        // createWidget inflates the layout but registers no provider info, which the redraw needs.
        manager.addBoundWidget(id, AppWidgetProviderInfo().also {
            it.provider = ComponentName(context, provider)
            it.initialLayout = layout
        })
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(context, id, Clock.fixed(NOON, ZoneOffset.UTC)) }
        shadowOf(Looper.getMainLooper()).idle()
        return manager.getViewFor(id)
    }

    private companion object {
        /** 12:00 of 2026-08-03 in Utqiagvik. */
        val NOON: Instant = Instant.parse("2026-08-03T20:00:00Z")

        /**
         * golden/evenings/evenings.txt: the evening of 2026-08-03 ends with the sunset of 2026-08-04T09:28:32Z, 01:28:32
         * local time; within 60 s of it the nearest minute is one of these. The calendar's sunset of that date is the
         * evening before's, 2026-08-03T09:42:15Z or 01:42:15.
         */
        val EVENING_SUNSET = setOf("↓ 01:28", "↓ 01:29", "↓ 01:30")

        val FORECAST_JSON = """
            {"latitude": 71.2906, "longitude": -156.7886, "elevation": 0.0, "timezone": "America/Anchorage",
             "current": {"temperature_2m": 5.5, "weather_code": 2, "is_day": 1}}
        """.trimIndent()
    }
}
