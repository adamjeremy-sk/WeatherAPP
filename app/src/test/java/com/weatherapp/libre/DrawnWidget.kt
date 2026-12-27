// Test helper: draws a new 4x2 widget for the first tab from the stored forecast, as a sync does at a given moment.
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.TextView
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** Call [initializeWorkManagerWithoutWidgetSync] before it. */
fun drawWidgetAt(context: Context, now: Instant): View {
    val manager = shadowOf(AppWidgetManager.getInstance(context))
    val id = manager.createWidget(WeatherWidgetProvider4x2::class.java, R.layout.widget_layout_4x2)
    manager.addBoundWidget(id, AppWidgetProviderInfo().also {
        it.provider = ComponentName(context, WeatherWidgetProvider4x2::class.java)
        it.initialLayout = R.layout.widget_layout_4x2
    })
    runBlocking { WidgetSyncWorker.rebuildAndUpdate(context, id, Clock.fixed(now, ZoneOffset.UTC), isAfterSync = true) }
    shadowOf(context.mainLooper).idle()
    return manager.getViewFor(id)
}

/** The weather in words: a long one is written on two lines of the wide widgets. */
fun TextView.words(): String = text.toString().replace('\n', ' ')
