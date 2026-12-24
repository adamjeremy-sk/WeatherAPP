// The hourly job that draws the widgets again from the stored forecasts, so that they go on without a network.
package com.weatherapp.libre

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * It draws only: it asks for nothing over the network, also not when there is no forecast. It is started and ended with
 * the hourly sync, which needs a network ([WidgetSyncWorker.enqueuePeriodic]).
 */
class WidgetRedrawWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    /** Test-only: the moment to draw for. */
    var clock: Clock = Clock.systemUTC()

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (syncDrewJustNow(context, clock.instant())) return Result.success()
        redrawEach(context, placedWidgetIds(context).distinct()) { c, id -> WidgetSyncWorker.rebuildAndUpdate(c, id, clock) }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "widget_redraw_periodic"

        fun enqueuePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<WidgetRedrawWorker>(60, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}

/** A redraw so soon after one of a sync would change next to nothing. */
private val QUIET_AFTER_SYNC = Duration.ofMinutes(30)

/** In the cache folder: when it is cleared, the next redraw just runs. */
private fun syncNote(context: Context) = File(context.cacheDir, "widget_sync_drew")

/** Call when a sync has drawn the widgets. */
fun noteSyncDrew(context: Context, now: Instant) {
    try {
        syncNote(context).writeText(now.toEpochMilli().toString())
    } catch (e: IOException) {
        Log.w("WidgetRedrawWorker", "The time of the sync could not be noted (${e.javaClass.simpleName})")
    }
}

/** Whether a sync drew the widgets less than 30 minutes before [now]. */
fun syncDrewJustNow(context: Context, now: Instant): Boolean {
    val noted = try {
        syncNote(context).takeIf { it.isFile }?.readText()?.toLongOrNull()
    } catch (e: IOException) {
        Log.w("WidgetRedrawWorker", "The time of the sync could not be read (${e.javaClass.simpleName})")
        null
    } ?: return false
    val since = Duration.between(Instant.ofEpochMilli(noted), now)
    return !since.isNegative && since < QUIET_AFTER_SYNC
}
