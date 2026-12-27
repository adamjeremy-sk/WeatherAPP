package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.weatherapp.libre.LocationPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

abstract class BaseWeatherWidgetProvider : AppWidgetProvider() {

    companion object {
        private var lastUpdateTime = 0L
        private const val DEBOUNCE_WINDOW_MS = 10_000L // 10 seconds
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetSyncWorker.enqueuePeriodic(context)
        val now = System.currentTimeMillis()
        if (now - lastUpdateTime < DEBOUNCE_WINDOW_MS) {
            Log.i("WidgetSync", "onUpdate DEBOUNCED (last update ${now - lastUpdateTime}ms ago)")
            return
        }
        lastUpdateTime = now

        WidgetSyncWorker.enqueueImmediate(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_TIME_CHANGED) redrawForTheClock(context)
        if (intent.action == WeatherWidgetProvider.ACTION_WIDGET_SWITCH_TAB) {
            val appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            val tabIndex = intent.getIntExtra(WeatherWidgetProvider.EXTRA_TAB_INDEX, 0)
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                // 1. Verify the widget ID actually belongs to this specific receiver class
                val widgetManager = AppWidgetManager.getInstance(context)
                val info = widgetManager.getAppWidgetInfo(appWidgetId)
                if (info == null || info.provider != ComponentName(context, javaClass)) {
                    Log.w("WidgetProvider", "Ignoring ACTION_WIDGET_SWITCH_TAB for invalid or unowned appWidgetId: $appWidgetId")
                    return
                }

                // 2. Verify the tab index is within the actual configured bounds
                val tabCount = LocationPreferences(context).getTabCount()
                if (tabIndex < 0 || tabIndex >= tabCount) {
                    Log.w("WidgetProvider", "Ignoring ACTION_WIDGET_SWITCH_TAB with out-of-bounds tabIndex: $tabIndex (max: ${tabCount - 1})")
                    return
                }

                val widgetPrefs = WidgetPreferences(context)
                widgetPrefs.saveActiveTab(appWidgetId, tabIndex)

                // Async immediate redraw from cache
                redrawLater(context, listOf(appWidgetId))

                // Secondary background pass
                WidgetSyncWorker.enqueueImmediate(context)
            }
        }
    }

    /** The user made the widget larger or smaller: what it leaves out depends on that. */
    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle?) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        redrawLater(context, listOf(appWidgetId))
    }

    /**
     * The clock or the 12/24-hour setting has changed: every widget is drawn again from the stored forecasts, also right
     * after a sync. Only one receiver is told of it in the manifest, so this happens once.
     */
    private fun redrawForTheClock(context: Context) {
        val ids = placedWidgetIds(context).distinct()
        if (ids.isNotEmpty()) redrawLater(context, ids)
    }

    /** From the stored forecasts, while the system keeps the app awake for it. */
    private fun redrawLater(context: Context, appWidgetIds: List<Int>) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                redrawEach(context, appWidgetIds)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSyncWorker.enqueuePeriodic(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        if (placedWidgetIds(context).isEmpty()) WidgetSyncWorker.cancelPeriodic(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val widgetPrefs = WidgetPreferences(context)
        for (id in appWidgetIds) {
            widgetPrefs.deleteWidgetPrefs(id)
        }
    }
}

open class WeatherWidgetProvider : BaseWeatherWidgetProvider() {
    companion object {
        const val ACTION_WIDGET_SWITCH_TAB = "com.weatherapp.libre.ACTION_WIDGET_SWITCH_TAB"
        const val EXTRA_TAB_INDEX = "extra_tab_index"
        const val EXTRA_WIDGET_TAB_INDEX = "extra_widget_tab_index"
        const val EXTRA_WIDGET_SUBTAB = "extra_widget_subtab"
    }
}

class WeatherWidgetProvider4x2 : BaseWeatherWidgetProvider()
class WeatherWidgetProvider4x1 : BaseWeatherWidgetProvider()
class WeatherWidgetProvider2x1 : BaseWeatherWidgetProvider()

/** The ids of every placed widget, of all three sizes. */
fun placedWidgetIds(context: Context): List<Int> {
    val appWidgetManager = AppWidgetManager.getInstance(context) ?: return emptyList()
    return listOf(
        WeatherWidgetProvider4x2::class.java,
        WeatherWidgetProvider4x1::class.java,
        WeatherWidgetProvider2x1::class.java
    ).flatMap { appWidgetManager.getAppWidgetIds(ComponentName(context, it)).toList() }
}
