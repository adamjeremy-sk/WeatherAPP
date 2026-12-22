// Tests what a screen reader gets from the three widgets: the condition and the location tabs, in English and French.
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetAccessibilityTest {

    private lateinit var context: Context
    private lateinit var prefs: LocationPreferences

    private val toronto = place(1L, "Toronto", 43.6532, -79.3832)
    private val gatineau = place(2L, "Gatineau", 45.4765, -75.7013)

    private val allLayouts = listOf(
        WeatherWidgetProvider4x2::class.java to R.layout.widget_layout_4x2,
        WeatherWidgetProvider4x1::class.java to R.layout.widget_layout_4x1,
        WeatherWidgetProvider2x1::class.java to R.layout.widget_layout_2x1
    )
    private val tabbedLayouts = allLayouts.take(2)

    private val pillIds = listOf(R.id.btn_widget_tab_0, R.id.btn_widget_tab_1)

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        // Creating a widget enqueues a sync; this executor never runs it, so no test touches the network.
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor { }.build())
        for (name in listOf("weather_location_prefs", "widget_prefs")) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().apply()
        }
        prefs = LocationPreferences(context)
        context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
            .edit().putInt("app_location_tab_count", 2).apply()
        prefs.saveTabLocation(0, toronto)
        prefs.saveTabLocation(1, gatineau)
        // Weather code 2 (partly cloudy) for the first tab.
        val key = String.format(Locale.US, "cache_v2_%.4f_%.4f_%s", toronto.latitude, toronto.longitude, ForecastModel.GEM.openMeteoKey)
        prefs.savePersistentCache(key, FORECAST_JSON, System.currentTimeMillis())
    }

    @Test
    fun conditionIsReadFromItsTextAndTheIconIsSkippedInEnglish() {
        assertConditionReadAs("Partly Cloudy")
    }

    @Test
    @Config(qualifiers = "fr")
    fun conditionIsReadFromItsTextAndTheIconIsSkippedInFrench() {
        assertConditionReadAs("Partiellement nuageux")
    }

    @Test
    fun eachTabReadsItsPlaceAndTheActiveOneSaysSelectedInEnglish() {
        assertTabsRead(listOf("Toronto, selected", "Gatineau"), listOf("Toronto", "Gatineau, selected"))
    }

    @Test
    @Config(qualifiers = "fr")
    fun eachTabReadsItsPlaceAndTheActiveOneSaysSelectedInFrench() {
        assertTabsRead(listOf("Toronto, sélectionné", "Gatineau"), listOf("Toronto", "Gatineau, sélectionné"))
    }

    private fun assertConditionReadAs(condition: String) {
        for ((provider, layout) in allLayouts) {
            val (_, view) = drawnWidget(provider, layout)
            val icon = view.findViewById<ImageView>(R.id.iv_widget_condition_icon)
            val text = view.findViewById<TextView>(R.id.tv_widget_condition)
            assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, icon.importantForAccessibility)
            assertNull(icon.contentDescription)
            assertEquals(View.VISIBLE, text.visibility)
            assertEquals(condition, text.text.toString())
        }
    }

    /** Draws with tab 0 active, then switches the same widget to tab 1. */
    private fun assertTabsRead(firstActive: List<String>, secondActive: List<String>) {
        for ((provider, layout) in tabbedLayouts) {
            val (id, view) = drawnWidget(provider, layout)
            assertEquals(firstActive, pillIds.map { view.findViewById<View>(it).contentDescription?.toString() })

            WidgetPreferences(context).saveActiveTab(id, 1)
            val redrawn = redraw(id)
            assertEquals(secondActive, pillIds.map { redrawn.findViewById<View>(it).contentDescription?.toString() })
        }
    }

    private fun drawnWidget(provider: Class<out BaseWeatherWidgetProvider>, layout: Int): Pair<Int, View> {
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        val id = manager.createWidget(provider, layout)
        // createWidget inflates the layout but registers no provider info, which the redraw needs.
        manager.addBoundWidget(id, AppWidgetProviderInfo().also {
            it.provider = ComponentName(context, provider)
            it.initialLayout = layout
        })
        return id to redraw(id)
    }

    private fun redraw(id: Int): View {
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(context, id) }
        shadowOf(Looper.getMainLooper()).idle()
        return shadowOf(AppWidgetManager.getInstance(context)).getViewFor(id)
    }

    private fun place(id: Long, name: String, latitude: Double, longitude: Double) = LocationItem(
        id = id,
        name = name,
        admin1 = "",
        country = "Canada",
        countryCode = "CA",
        latitude = latitude,
        longitude = longitude,
        elevationMeters = 70.0
    )

    private companion object {
        val FORECAST_JSON = """
            {"latitude": 43.6532, "longitude": -79.3832, "elevation": 76.0, "timezone": "America/Toronto",
             "current": {"temperature_2m": 20.5, "weather_code": 2, "is_day": 1}}
        """.trimIndent()
    }
}
