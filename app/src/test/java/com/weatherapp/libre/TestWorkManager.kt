// Test helper: a WorkManager for tests that create a widget, in which the sync that creating one starts does nothing.
package com.weatherapp.libre

import android.content.Context
import androidx.work.Configuration
import androidx.work.ListenableWorker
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

private class DoNothingWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = Result.success()
}
