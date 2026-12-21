// Redraws a list of widgets so that one failure never stops the others or the app.
package com.weatherapp.libre

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException

suspend fun redrawEach(
    context: Context,
    appWidgetIds: List<Int>,
    redraw: suspend (Context, Int) -> Unit = { c, id -> WidgetSyncWorker.rebuildAndUpdate(c, id) }
) {
    for (appWidgetId in appWidgetIds) {
        try {
            redraw(context, appWidgetId)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("WidgetRedraw", "Failed to redraw widget $appWidgetId", e)
        }
    }
}
