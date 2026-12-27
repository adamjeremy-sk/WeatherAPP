// Tests that widgets go on with the hours of the stored forecasts without a network, and take the newer forecast (N-57, N-58).
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.TextView
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class WidgetRedrawTest {

    private lateinit var context: Context
    private lateinit var preferences: LocationPreferences

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        initializeWorkManagerWithoutWidgetSync(context)
        preferences = LocationPreferences(context)
        preferences.saveTabCount(1)
        preferences.saveTabLocation(0, edmonton)
    }

    private fun placeWidget(): Int {
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        val id = manager.createWidget(WeatherWidgetProvider4x2::class.java, R.layout.widget_layout_4x2)
        manager.addBoundWidget(id, AppWidgetProviderInfo().also {
            it.provider = ComponentName(context, WeatherWidgetProvider4x2::class.java)
            it.initialLayout = R.layout.widget_layout_4x2
        })
        endTheSyncOfANewWidget(context)
        return id
    }

    private fun Int.textOf(viewId: Int): String {
        shadowOf(context.mainLooper).idle()
        return shadowOf(AppWidgetManager.getInstance(context)).getViewFor(this).findViewById<TextView>(viewId).text.toString()
    }

    private fun Int.weather() = listOf(textOf(R.id.tv_widget_temp), textOf(R.id.tv_widget_condition), textOf(R.id.tv_widget_high_low))

    private fun redrawAt(now: Instant) {
        val worker = TestListenableWorkerBuilder.from(context, WidgetRedrawWorker::class.java).build()
        worker.clock = Clock.fixed(now, ZoneOffset.UTC)
        assertEquals(ListenableWorker.Result.success(), runBlocking { worker.doWork() })
    }

    /** 5°C and overcast measured; the temperature of an hour is the hour of the day; day n has a high of 20 + n and a low of n. */
    private fun store(fetched: Instant, model: ForecastModel = ForecastModel.GEM, measured: Double = 5.0, without: String? = null) {
        val codes = (0 until HOURS).joinToString(",") { "61" }
        val json = forecastJson(edmontonZone, fetched, measured, model = model)
            .replace(""""hourly":{""", """"hourly":{"weather_code":[$codes],""")
        // [without] is taken out of the measured values, which come before the daily ones.
        val stored = if (without == null) json else json.replaceFirst(Regex(""""$without":[0-9.]+,"""), "")
        preferences.storeForecastFile(edmonton, stored, fetched.toEpochMilli(), model)
    }

    /** The time [hours] hours and [minutes] minutes after midnight of 2026-01-14 in Edmonton (UTC-7). */
    private fun at(hours: Long, minutes: Long = 0): Instant =
        Instant.parse("2026-01-14T07:00:00Z").plus(Duration.ofHours(hours).plusMinutes(minutes))

    @Test
    fun theMeasuredValuesCountForAnHourFromTheFetch() {
        store(at(6, 30))
        val id = placeWidget()

        redrawAt(at(7, 29))
        assertEquals(listOf("5°C", "Overcast", "H: 20°C / L: 0°C"), id.weather())
        redrawAt(at(7, 30))
        assertEquals(listOf("7°C", "Slight Rain", "H: 20°C / L: 0°C"), id.weather())
    }

    @Test
    fun withoutAMeasuredTemperatureTheRowOfThisHourCountsAtOnce() {
        store(at(6, 30), without = "temperature_2m")
        val id = placeWidget()

        redrawAt(at(6, 45))

        assertEquals(listOf("6°C", "Slight Rain", "H: 20°C / L: 0°C"), id.weather())
    }

    @Test
    fun aMeasuredTemperatureWithoutACodeTakesTheCodeOfThisHour() {
        store(at(6, 30), without = "weather_code")
        val id = placeWidget()

        redrawAt(at(6, 45))

        assertEquals(listOf("5°C", "Slight Rain", "H: 20°C / L: 0°C"), id.weather())
    }

    @Test
    fun throughADayWithoutANetworkTheWidgetShowsTheRowOfEachHour() {
        store(at(6, 30))
        val id = placeWidget()

        for (hour in 8L..23L) {
            redrawAt(at(hour, 15))
            assertEquals(listOf("$hour°C", "Slight Rain", "H: 20°C / L: 0°C"), id.weather())
        }
    }

    @Test
    fun pastMidnightItShowsTheNewDateAndItsLight() {
        store(at(6, 30))
        val id = placeWidget()

        redrawAt(at(12, 30))
        val moonriseOfTheFirstDay = id.textOf(R.id.tv_widget_moonrise)
        val lightAtNoon = id.textOf(R.id.tv_widget_natural_light_period)
        redrawAt(at(24, 30))

        assertEquals(listOf("0°C", "Slight Rain", "H: 21°C / L: 1°C"), id.weather())
        assertEquals("Night", id.textOf(R.id.tv_widget_natural_light_period))
        assertNotEquals("Night", lightAtNoon)
        assertNotEquals(moonriseOfTheFirstDay, id.textOf(R.id.tv_widget_moonrise))
    }

    @Test
    fun atTheEndOfTheForecastItSaysThatThereIsNoData() {
        store(at(6, 30))
        val id = placeWidget()

        redrawAt(at(7 * 24 + 23, 30))
        assertEquals(listOf("23°C", "Slight Rain", "H: 27°C / L: 7°C"), id.weather())
        redrawAt(at(8 * 24, 30))
        assertEquals(listOf("--", "No cached weather data", "--"), id.weather())
    }

    /** Without an hour in the forecast the measured values stay until midnight at the place. */
    @Test
    fun withoutHoursTheMeasuredValuesStayOnTheDateOfTheFetch() {
        val json = forecastJson(edmontonZone, at(6, 30), 5.0).replace(""""hourly":""", """"unused":""")
        preferences.storeForecastFile(edmonton, json, at(6, 30).toEpochMilli())
        val id = placeWidget()

        redrawAt(at(23, 30))
        assertEquals(listOf("5°C", "Overcast", "H: 20°C / L: 0°C"), id.weather())
        redrawAt(at(24, 30))
        assertEquals("--", id.textOf(R.id.tv_widget_temp))
    }

    @Test
    fun aRedrawWithoutAForecastAsksForNothing() {
        val id = placeWidget()
        WorkManager.getInstance(context).cancelAllWork().result.get()
        WorkManager.getInstance(context).pruneWork().result.get()

        redrawAt(at(12))

        assertEquals("No cached weather data", id.textOf(R.id.tv_widget_condition))
        assertEquals(0, work(SYNC).size + work(REDRAW).size + work("widget_immediate_sync").size + work("widget_sync_after_change").size)
    }

    // The newer forecast (N-58)

    private fun widgetForecast(now: Instant) =
        WeatherRepository().getWidgetForecast(edmonton, ForecastModel.GEM, preferences, now)?.sourceModel

    @Test
    fun theChosenModelCountsForADayFromItsFetch() {
        store(at(0))
        store(at(10), ForecastModel.ECMWF)

        assertEquals(ForecastModel.GEM, widgetForecast(at(23, 59)))
        assertEquals(ForecastModel.ECMWF, widgetForecast(at(24)))
    }

    @Test
    fun anOldForecastOfTheChosenModelStaysWhenItIsTheNewest() {
        store(at(10))
        store(at(0), ForecastModel.ECMWF)

        assertEquals(ForecastModel.GEM, widgetForecast(at(72)))
    }

    /** The chosen one is new, but its hours are over. */
    @Test
    fun aForecastThatDoesNotReachThisHourGivesWayToOneThatDoes() {
        val ended = forecastJson(edmontonZone, at(-7 * 24), 1.0)
        preferences.storeForecastFile(edmonton, ended, at(20).toEpochMilli())
        store(at(0), ForecastModel.ECMWF)

        assertEquals(ForecastModel.ECMWF, widgetForecast(at(30)))
    }

    @Test
    fun whenNoneReachesThisHourTheChosenModelIsShownAsBefore() {
        store(at(0))
        store(at(10), ForecastModel.ECMWF)

        assertEquals(ForecastModel.GEM, widgetForecast(at(30 * 24)))
    }

    @Test
    fun theWidgetTakesTheNewerForecastAndTheAppKeepsTheChosenOne() {
        store(at(-48), measured = 1.0)
        store(at(11, 30), ForecastModel.ECMWF, measured = 9.0)
        val id = placeWidget()

        redrawAt(at(12))

        assertEquals("9°C", id.textOf(R.id.tv_widget_temp))
        val ofTheApp = WeatherRepository().getLastForecast(edmonton, ForecastModel.GEM, preferences)
        assertEquals(ForecastModel.GEM, ofTheApp?.sourceModel)
    }

    // The 30 minutes after a sync

    @Test
    fun withinHalfAnHourOfASyncThatDrewItDoesNothing() {
        store(at(6))
        val id = placeWidget()
        redrawAt(at(8))
        noteSyncDrew(context, at(8, 45))

        redrawAt(at(9, 14))
        assertEquals("8°C", id.textOf(R.id.tv_widget_temp))
        redrawAt(at(9, 15))
        assertEquals("9°C", id.textOf(R.id.tv_widget_temp))
    }

    /** The clock of the phone was set back: a note from the future holds nothing up. */
    @Test
    fun aSyncNotedLaterThanNowDoesNotStopARedraw() {
        store(at(6))
        val id = placeWidget()
        noteSyncDrew(context, at(20))

        redrawAt(at(9))

        assertEquals("9°C", id.textOf(R.id.tv_widget_temp))
    }

    @Test
    fun aSyncNotesThatItDrew() {
        store(Instant.now())
        val id = placeWidget()
        val sync = TestListenableWorkerBuilder.from(context, WidgetSyncWorker::class.java).build()
        sync.weatherRepositoryOverride = WeatherRepository(OkHttpClient.Builder().addInterceptor(DeadNetwork()).build())
        assertEquals(false, syncDrewJustNow(context, Instant.now()))

        runBlocking { sync.doWork() }

        assertEquals("5°C", id.textOf(R.id.tv_widget_temp))
        assertEquals(true, syncDrewJustNow(context, Instant.now()))
    }

    // The job

    private fun work(name: String): List<WorkInfo> = WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get()

    private fun waiting(name: String) = work(name).filter { !it.state.isFinished }

    /** 0.10.1 left only the hourly sync behind; after an update the system sends the placed widgets an update. */
    @Test
    fun anUpdateFrom0101WithAPlacedWidgetStartsTheJob() {
        val id = placeWidget()
        val manager = WorkManager.getInstance(context)
        manager.cancelAllWork().result.get()
        manager.pruneWork().result.get()
        manager.enqueueUniquePeriodicWork(
            SYNC, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<WidgetSyncWorker>(60, TimeUnit.MINUTES).build()
        ).result.get()
        val old = waiting(SYNC).single().id
        assertEquals(0, work(REDRAW).size)

        WeatherWidgetProvider4x2().onReceive(
            context,
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id))
        )

        assertEquals(old, waiting(SYNC).single().id)
        val redraw = waiting(REDRAW).single()
        assertEquals(NetworkType.NOT_REQUIRED, redraw.constraints.requiredNetworkType)
        assertEquals(true, redraw.constraints.requiresBatteryNotLow())
        assertEquals(TimeUnit.MINUTES.toMillis(60), redraw.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun theJobGoesWithTheLastWidget() {
        WidgetSyncWorker.enqueuePeriodic(context)
        assertEquals(listOf(1, 1), listOf(waiting(SYNC).size, waiting(REDRAW).size))

        WeatherWidgetProvider4x2().onDisabled(context)

        assertEquals(listOf(0, 0), listOf(waiting(SYNC).size, waiting(REDRAW).size))
    }

    private companion object {
        const val HOURS = 8 * 24
        const val SYNC = "widget_sync_periodic"
        const val REDRAW = "widget_redraw_periodic"
    }
}
