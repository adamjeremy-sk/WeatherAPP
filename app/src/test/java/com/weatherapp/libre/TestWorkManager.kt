// Test helper: a WorkManager for tests that create a widget, in which the sync that creating one starts does nothing.
package com.weatherapp.libre

import android.content.Context
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.WorkManagerTestInitHelper

private val widgetWorkers = setOf(WidgetSyncWorker::class.java.name, WidgetRedrawWorker::class.java.name)

/**
 * An executor that runs nothing does not stop [WidgetSyncWorker]: a CoroutineWorker runs on Dispatchers.Default, and
 * its redraw with the system clock can end after the test's own and overwrite it. So another worker takes its place,
 * and that of [WidgetRedrawWorker], which draws too.
 */
fun initializeWorkManagerWithoutWidgetSync(context: Context) {
    val factory = object : WorkerFactory() {
        override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker? =
            if (workerClassName in widgetWorkers) DoNothingWorker(appContext, workerParameters) else null
    }
    WorkManagerTestInitHelper.initializeTestWorkManager(
        context, Configuration.Builder().setExecutor { }.setWorkerFactory(factory).build()
    )
}

/**
 * Placing a widget asks for a sync, unless one was placed in the 10 seconds before. That sync never ends here, and while it
 * is there a widget without a forecast says that it is loading.
 */
fun endTheSyncOfANewWidget(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(WidgetSyncWorker.WORK_NAME_IMMEDIATE).result.get()
}

private class DoNothingWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = Result.success()
}
