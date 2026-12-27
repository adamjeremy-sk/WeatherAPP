// Tests that the widgets take a changed 12/24-hour setting when Android says that the time setting changed.
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class WidgetClockSettingTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        initializeWorkManagerWithoutWidgetSync(context)
        val fetched = Instant.now()
        LocationPreferences(context).apply {
            saveTabCount(1)
            saveTabLocation(0, edmonton)
            storeForecastFile(edmonton, forecastJson(edmontonZone, fetched, 5.0), fetched.toEpochMilli())
        }
    }

    private fun place(provider: Class<*>, layout: Int): Int {
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        val id = manager.createWidget(provider.asSubclass(android.appwidget.AppWidgetProvider::class.java), layout)
        manager.addBoundWidget(id, AppWidgetProviderInfo().also {
            it.provider = ComponentName(context, provider)
            it.initialLayout = layout
        })
        return id
    }

    private fun sunrise(id: Int): String =
        shadowOf(AppWidgetManager.getInstance(context)).getViewFor(id).findViewById<TextView>(R.id.tv_widget_sunrise).text.toString()

    private fun settingIsChanged() {
        context.sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED))
        shadowOf(context.mainLooper).idle()
    }

    private fun await(what: () -> String, condition: () -> Boolean) {
        repeat(1000) {
            shadowOf(context.mainLooper).idle()
            if (condition()) return
            Thread.sleep(5)
        }
        throw AssertionError("Timed out: ${what()}")
    }

    @Test
    fun allWidgetsAreDrawnAgainWithTheNewClockAlsoRightAfterASync() {
        ShadowSettings.set24HourTimeFormat(true)
        val ids = listOf(
            place(WeatherWidgetProvider4x2::class.java, R.layout.widget_layout_4x2),
            place(WeatherWidgetProvider4x1::class.java, R.layout.widget_layout_4x1),
            place(WeatherWidgetProvider2x1::class.java, R.layout.widget_layout_2x1)
        )
        kotlinx.coroutines.runBlocking { ids.forEach { WidgetSyncWorker.rebuildAndUpdate(context, it) } }
        noteSyncDrew(context, Instant.now())
        ids.forEach { assertTrue(sunrise(it), "M" !in sunrise(it)) }

        ShadowSettings.set24HourTimeFormat(false)
        settingIsChanged()

        for (id in ids) await({ sunrise(id) }) { "AM" in sunrise(id) }
    }

    @Test
    fun oneReceiverTakesTheChangeSoThatItIsDrawnOnce() {
        val receivers = context.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_TIME_CHANGED).setPackage(context.packageName), 0)

        assertEquals(listOf(WeatherWidgetProvider4x2::class.java.name), receivers.map { it.activityInfo.name })
    }

    @Test
    fun withoutWidgetsNothingIsDone() {
        settingIsChanged()

        assertTrue(placedWidgetIds(context).isEmpty())
    }
}
