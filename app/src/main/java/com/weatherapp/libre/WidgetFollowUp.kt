// What the widgets do after a change in the app: another place or model on their tab, or a new forecast.
package com.weatherapp.libre

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import androidx.work.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val WORK_NAME_AFTER_CHANGE = "widget_sync_after_change"

/**
 * Call after a tab got another place or another model was chosen. Asks for one sync, which waits for a network; more
 * changes replace it. Until it is done a widget shows the last forecast of its place, or that it is loading.
 */
fun syncWidgetsAfterChange(context: Context) {
    val ids = placedWidgetIds(context).distinct()
    if (ids.isEmpty()) return
    val request = OneTimeWorkRequestBuilder<WidgetSyncWorker>()
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    val asked = WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME_AFTER_CHANGE, ExistingWorkPolicy.REPLACE, request)
    CoroutineScope(Dispatchers.Default).launch {
        // The redraw looks whether a sync is waiting, so it must be there first.
        try {
            asked.await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w("WidgetFollowUp", "The widget sync could not be asked for (${e.javaClass.simpleName})")
        }
        redrawEach(context, ids)
    }
}

/** Whether a sync that was asked for has still to end, the hourly one not counted. */
suspend fun isWidgetSyncPending(context: Context): Boolean {
    val query = WorkQuery.Builder
        .fromUniqueWorkNames(listOf(WORK_NAME_AFTER_CHANGE, WidgetSyncWorker.WORK_NAME_IMMEDIATE))
        .addStates(listOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED))
        .build()
    return WorkManager.getInstance(context).getWorkInfosFlow(query).first().isNotEmpty()
}

/** Redraws the widgets that show [place], whose forecast the app has just stored. */
fun redrawWidgetsOf(context: Context, place: LocationItem) {
    val widgetPreferences = WidgetPreferences(context)
    val preferences = LocationPreferences(context)
    val ids = placedWidgetIds(context).distinct().filter { id ->
        val shown = preferences.getTabLocation(widgetPreferences.getActiveTab(id).coerceIn(0, preferences.getTabCount() - 1))
        shown.latitude == place.latitude && shown.longitude == place.longitude
    }
    if (ids.isEmpty()) return
    CoroutineScope(Dispatchers.Default).launch { redrawEach(context, ids) }
}
