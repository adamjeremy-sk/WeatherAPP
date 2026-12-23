// Tests that the widgets show the sunset of the date's evening, also where it falls after midnight, and not the calendar's.
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import com.weatherapp.libre.solar.LightingDefinitions
import com.weatherapp.libre.solar.Observer
import com.weatherapp.libre.solar.SolarLightingEngine
import com.weatherapp.libre.solar.SolarLightingResult
import com.weatherapp.libre.solar.SolarRiseSetSolver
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
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [WidgetEveningSunsetTest.EngineOfOneDate::class])
class WidgetEveningSunsetTest {

    /** The widget asks for the phone's date, which a test cannot set; this gives it the real sun times of [DATE] instead. */
    @Implements(SolarLightingEngine::class, isInAndroidSdk = false)
    class EngineOfOneDate {
        @Implementation
        fun calculateSolarLightingPhases(
            @Suppress("UNUSED_PARAMETER") localDate: LocalDate,
            zoneId: ZoneId,
            observer: Observer,
            lightingDefinitions: LightingDefinitions
        ): SolarLightingResult = SolarRiseSetSolver.solve(DATE, zoneId, observer, lightingDefinitions)
    }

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
        // Creating a widget enqueues a sync; this executor never runs it, so no test touches the network.
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor { }.build())
        for (name in listOf("weather_location_prefs", "widget_prefs")) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().apply()
        }
        val prefs = LocationPreferences(context)
        context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
            .edit().putInt("app_location_tab_count", 1).apply()
        prefs.saveTabLocation(0, utqiagvik)
        val model = prefs.getActiveModelForLocation(utqiagvik).openMeteoKey
        val key = String.format(Locale.US, "cache_v2_%.4f_%.4f_%s", utqiagvik.latitude, utqiagvik.longitude, model)
        prefs.savePersistentCache(key, FORECAST_JSON, System.currentTimeMillis())
    }

    @Test
    fun everyWidgetShowsTheSunsetAfterNoon() {
        for ((provider, layout) in layouts) {
            val sunset = drawnWidget(provider, layout).findViewById<TextView>(R.id.tv_widget_sunset)
            assertEquals(View.VISIBLE, sunset.visibility)
            assertTrue("${provider.simpleName} shows '${sunset.text}'", sunset.text.toString() in EVENING_SUNSET)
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
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(context, id) }
        shadowOf(Looper.getMainLooper()).idle()
        return manager.getViewFor(id)
    }

    private companion object {
        val DATE: LocalDate = LocalDate.of(2026, 8, 3)

        /**
         * golden/evenings/evenings.txt: the evening of 2026-08-03 ends with the sunset of 2026-08-04T09:28:32Z, 01:28:32
         * local time; within 60 s of it the shown minute is one of these. The calendar's sunset of that date is the
         * evening before's, 2026-08-03T09:42:15Z or 01:42:15.
         */
        val EVENING_SUNSET = setOf("↓ 01:27", "↓ 01:28", "↓ 01:29")

        val FORECAST_JSON = """
            {"latitude": 71.2906, "longitude": -156.7886, "elevation": 0.0, "timezone": "America/Anchorage",
             "current": {"temperature_2m": 5.5, "weather_code": 2, "is_day": 1}}
        """.trimIndent()
    }
}
