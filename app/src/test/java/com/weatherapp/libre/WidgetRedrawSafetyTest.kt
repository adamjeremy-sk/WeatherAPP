// Tests that one failing widget redraw does not stop the others and that widgets have one hourly trigger.
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.weatherapp.libre.rails.RepoRoot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetRedrawSafetyTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun oneFailingWidgetDoesNotStopTheOthers() {
        val redrawn = mutableListOf<Int>()

        runBlocking {
            redrawEach(context, listOf(1, 2, 3)) { _, id ->
                if (id == 2) throw IllegalStateException("widget removed")
                redrawn.add(id)
            }
        }

        assertEquals(listOf(1, 3), redrawn)
    }

    @Test
    fun cancellationIsRethrown() {
        assertThrows(CancellationException::class.java) {
            runBlocking {
                redrawEach(context, listOf(1, 2, 3)) { _, _ -> throw CancellationException("cancelled") }
            }
        }
    }

    private fun testWorkManager(): WorkManager {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build()
        )
        return WorkManager.getInstance(context)
    }

    private fun unfinishedPeriodicSyncs(workManager: WorkManager): Int =
        workManager.getWorkInfosForUniqueWork("widget_sync_periodic").get().count { !it.state.isFinished }

    private fun bindWidget(appWidgetId: Int, provider: Class<*>) {
        shadowOf(AppWidgetManager.getInstance(context))
            .bindAppWidgetId(appWidgetId, ComponentName(context, provider))
    }

    @Test
    fun removingOneSizeKeepsThePeriodicSyncForTheOthers() {
        val workManager = testWorkManager()
        bindWidget(20, WeatherWidgetProvider2x1::class.java)
        WidgetSyncWorker.enqueuePeriodic(context)

        WeatherWidgetProvider4x2().onDisabled(context)

        assertEquals(1, unfinishedPeriodicSyncs(workManager))
    }

    @Test
    fun removingTheLastWidgetCancelsThePeriodicSync() {
        val workManager = testWorkManager()
        WidgetSyncWorker.enqueuePeriodic(context)

        WeatherWidgetProvider4x2().onDisabled(context)

        assertEquals(0, unfinishedPeriodicSyncs(workManager))
    }

    @Test
    fun onUpdateSchedulesExactlyOnePeriodicSync() {
        val workManager = testWorkManager()
        val provider = WeatherWidgetProvider4x2()
        val onUpdate = { provider.onUpdate(context, AppWidgetManager.getInstance(context), intArrayOf(1)) }
        val unfinished = { unfinishedPeriodicSyncs(workManager) }

        assertEquals(0, unfinished())
        onUpdate()
        assertEquals(1, unfinished())
        onUpdate()
        assertEquals(1, unfinished())

        // The job is lost, and the next call falls inside the debounce window.
        workManager.cancelUniqueWork("widget_sync_periodic").result.get()
        onUpdate()
        assertEquals(1, unfinished())
    }

    @Test
    fun widgetsHaveNoSystemUpdatePeriod() {
        val xmlDir = File(RepoRoot.find(), "app/src/main/res/xml")
        val factory = DocumentBuilderFactory.newInstance()
        for (name in listOf("widget_info_4x2.xml", "widget_info_4x1.xml", "widget_info_2x1.xml")) {
            val provider = factory.newDocumentBuilder().parse(File(xmlDir, name)).documentElement
            assertEquals(name, "0", provider.getAttribute("android:updatePeriodMillis"))
        }
    }
}
