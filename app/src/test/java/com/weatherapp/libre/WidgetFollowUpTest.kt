// Tests what the widgets show, and that they are synced, after a change of place, model or units and after the app loads a forecast (audit M5, L9).
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.CompoundButton
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.weatherapp.libre.databinding.ActivityMainBinding
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class WidgetFollowUpTest {

    @get:Rule
    val activities = OpenActivities()

    private lateinit var context: Context
    private lateinit var preferences: LocationPreferences

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        initializeWorkManagerWithoutWidgetSync(context)
        preferences = LocationPreferences(context)
        preferences.saveTabCount(2)
        preferences.saveTabLocation(0, edmonton)
        preferences.saveTabLocation(1, montreal)
        preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.0)
    }

    private fun placeWidget(tab: Int = 0): Int {
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        val id = manager.createWidget(WeatherWidgetProvider4x2::class.java, R.layout.widget_layout_4x2)
        manager.addBoundWidget(id, AppWidgetProviderInfo().also {
            it.provider = ComponentName(context, WeatherWidgetProvider4x2::class.java)
            it.initialLayout = R.layout.widget_layout_4x2
        })
        WidgetPreferences(context).saveActiveTab(id, tab)
        endTheSyncOfANewWidget(context)
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(context, id) }
        // Placing a widget asks for a sync of its own, which is not the one looked for here.
        WorkManager.getInstance(context).cancelAllWork()
        idle()
        return id
    }

    private fun idle() = shadowOf(context.mainLooper).idle()

    private fun Int.view(): View = shadowOf(AppWidgetManager.getInstance(context)).getViewFor(this)

    private fun Int.textOf(id: Int): String = view().findViewById<TextView>(id).words()

    private fun await(what: String, condition: () -> Boolean) {
        repeat(1000) {
            idle()
            if (condition()) return
            Thread.sleep(5)
        }
        throw AssertionError("Timed out waiting for $what")
    }

    private fun waitingSyncs(): List<WorkInfo> =
        listOf("widget_sync_after_change", "widget_immediate_sync")
            .flatMap { WorkManager.getInstance(context).getWorkInfosForUniqueWork(it).get() }
            .filter { !it.state.isFinished }

    @Test
    fun tenChangesOfPlaceAskForOneSync() {
        placeWidget()
        repeat(10) {
            preferences.saveTabLocation(0, montreal.copy(name = "Place $it"))
            afterTabsChanged(context)
        }
        val syncs = waitingSyncs()
        assertEquals(1, syncs.size)
        assertEquals("It waits for a network", NetworkType.CONNECTED, syncs.single().constraints.requiredNetworkType)
    }

    @Test
    fun withoutAWidgetNoSyncIsAskedFor() {
        afterTabsChanged(context)
        assertEquals(0, waitingSyncs().size)
    }

    @Test
    fun aWidgetWhoseTabGotAnotherPlaceSaysThatItLoads() {
        val id = placeWidget()
        assertEquals("5°C", id.textOf(R.id.tv_widget_temp))

        preferences.saveTabLocation(0, sydney)
        afterTabsChanged(context)

        await("the redraw") { id.textOf(R.id.tv_widget_temp) != "5°C" }
        assertEquals("Loading weather...", id.textOf(R.id.tv_widget_condition))
        assertEquals("--", id.textOf(R.id.tv_widget_temp))
        // Opening the app or turning the phone meanwhile draws it again.
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(context, id) }
        assertEquals("Loading weather...", id.textOf(R.id.tv_widget_condition))
    }

    @Test
    fun withoutASyncToWaitForItSaysThatThereIsNoData() {
        preferences.saveTabLocation(0, sydney)
        assertEquals("No cached weather data", placeWidget().textOf(R.id.tv_widget_condition))
    }

    /** The sync that runs has read the place before, so another one has to follow. */
    @Test
    fun aChangeWhileASyncRunsIsSyncedAfterwards() {
        placeWidget()
        afterTabsChanged(context)
        val running = waitingSyncs().single().id
        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(running)
        await("the start of the sync") { waitingSyncs().single().state == WorkInfo.State.RUNNING }

        preferences.saveTabLocation(0, sydney)
        afterTabsChanged(context)

        val next = waitingSyncs().single()
        assertNotEquals(running, next.id)
        assertEquals(WorkInfo.State.ENQUEUED, next.state)
    }

    /** The sync itself still counts as running when it draws, but there is nothing more to wait for. */
    @Test
    fun aSyncThatGotNothingSaysThatThereIsNoData() {
        val id = placeWidget()
        preferences.saveTabLocation(0, sydney)
        afterTabsChanged(context)
        await("the redraw") { id.textOf(R.id.tv_widget_condition) == "Loading weather..." }

        val worker = TestListenableWorkerBuilder.from(context, WidgetSyncWorker::class.java).build()
        worker.weatherRepositoryOverride = WeatherRepository(OkHttpClient.Builder().addInterceptor(DeadNetwork()).build())
        runBlocking { worker.doWork() }

        assertEquals("The one that was asked for", 1, waitingSyncs().size)
        assertEquals("No cached weather data", id.textOf(R.id.tv_widget_condition))
    }

    @Test
    fun aWidgetOfTheSamePlaceKeepsItsWeatherAfterAChangeOfModel() {
        val id = placeWidget()

        preferences.saveForecastModel(ForecastModel.ECMWF)
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(context, id) }

        assertEquals("5°C", id.textOf(R.id.tv_widget_temp))
        assertEquals("Overcast", id.textOf(R.id.tv_widget_condition))
    }

    /** GFS and GEFS have one key in the service, and so one file in the app. */
    @Test
    fun aForecastOfGfsIsNotTakenForOneOfGefs() {
        val repository = WeatherRepository()
        preferences.storeForecast(montreal, montrealZone, minutesAgo(1), 1.0, model = ForecastModel.GFS)
        fun stored(model: ForecastModel) = repository.getCachedForecast(montreal.latitude, montreal.longitude, model, preferences)
        assertNotNull(stored(ForecastModel.GFS))
        assertEquals(null, stored(ForecastModel.GEFS))
    }

    @Test
    fun withoutOneOfTheChosenModelTheNewestOfTheOthersIsShown() {
        val ages = listOf(ForecastModel.GFS to 300L, ForecastModel.ECMWF to 10L, ForecastModel.CMA_GFS to 200L)
        for ((model, minutes) in ages) preferences.storeForecast(montreal, montrealZone, minutesAgo(minutes), 1.0, model = model)

        val shown = WeatherRepository().getLastForecast(montreal, ForecastModel.GEM, preferences)

        assertEquals(ForecastModel.ECMWF, shown?.sourceModel)
    }

    // After the app loads

    /** A display manager on a bare activity, whose network answers with [temperature]. */
    private fun loadInTheApp(place: LocationItem, temperature: Double, airQuality: String = "{}"): ActivityMainBinding {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val body = if (chain.request().url.host.startsWith("air-quality")) airQuality
            else forecastJson(edmontonZone, Instant.now(), temperature)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody(null)).build()
        }.build()
        val activity = activities.open(ThemedTestActivity::class.java)
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        val astronomy = AstronomyDisplayManager(activity, binding, preferences)
        astronomy.inlineSolarPhaseAdapter = SolarPhaseAdapter()
        val weather = WeatherDisplayManager(activity, binding, preferences, WeatherRepository(client), astronomy, activity.lifecycleScope)
        weather.showPlace(place)
        weather.loadWeather(forceRefresh = true)
        await("the forecast") { binding.tvCurrentTemp.text.toString() == "$temperature°C" }
        return binding
    }

    @Test
    fun aForecastThatTheAppLoadedIsDrawnOnTheWidgetsOfThatPlace() {
        val ofEdmonton = placeWidget(tab = 0)
        val ofMontreal = placeWidget(tab = 1)
        assertEquals("--", ofMontreal.textOf(R.id.tv_widget_temp))

        loadInTheApp(edmonton, 9.0)

        await("the redraw") { ofEdmonton.textOf(R.id.tv_widget_temp) == "9°C" }
        assertEquals("--", ofMontreal.textOf(R.id.tv_widget_temp))
    }

    // From the settings, on the real main screen

    private fun onTheMainScreen(check: (MainScreenHarness) -> Unit) {
        val screen = MainScreenHarness()
        try {
            screen.open()
            check(screen)
        } finally {
            screen.close()
        }
    }

    private fun View.press() {
        var view = this
        while (!view.hasOnClickListeners()) view = view.parent as View
        view.performClick()
        idle()
    }

    /** Audit L9: the files hold metric values, which are converted when they are shown. */
    @Test
    fun otherUnitsShowTheStoredForecastOnTheScreenAndTheWidgetWithoutANetwork() = onTheMainScreen { screen ->
        if (InlineSubTab.SEVEN_DAY !in screen.openPages()) screen.tap(InlineSubTab.SEVEN_DAY)
        val id = placeWidget()
        screen.main.settingsDialogManager.showBehaviourSettingsScreen()
        idle()

        ShadowDialog.getLatestDialog().findViewById<View>(R.id.btnUnitsChoice).press()

        assertEquals("41.0°F", screen.text(R.id.tvCurrentTemp))
        assertEquals("68°F", screen.text(R.id.tvDailyHigh))
        assertEquals("68°F", screen.rowsOf(R.id.rvForecast).first().single { it.startsWith("68") })
        assertEquals(0, screen.network.forecastRequests)
        await("the redraw") { id.textOf(R.id.tv_widget_temp) == "41°F" }
    }

    @Test
    fun anotherModelAsksForOneSyncAndTheWidgetKeepsItsWeather() = onTheMainScreen { screen ->
        val id = placeWidget()
        screen.main.settingsDialogManager.showModelsSettingsScreen(screen.main.weatherDisplayManager)
        idle()
        for (model in listOf(ForecastModel.GFS, ForecastModel.ECMWF)) {
            ShadowDialog.getLatestDialog().window!!.decorView.viewShowing(model.getDisplayName(screen.main)).press()
        }

        assertEquals(1, waitingSyncs().size)
        screen.awaitFailedLoad()
        assertEquals("5°C", id.textOf(R.id.tv_widget_temp))
        assertEquals("The place keeps its last forecast on the screen too", "5.0°C", screen.text(R.id.tvCurrentTemp))
        assertEquals("and its source", ForecastModel.GEM.getSourceAttribution(screen.main), screen.main.binding.tvAttribution.text.toString())
    }

    @Test
    fun theSwitchForChinaAsksForASync() = onTheMainScreen { screen ->
        placeWidget()
        screen.main.settingsDialogManager.showModelsSettingsScreen(screen.main.weatherDisplayManager)
        idle()

        val switch = ShadowDialog.getLatestDialog().findViewById<CompoundButton>(R.id.switchAutoChina)
        switch.isChecked = !switch.isChecked
        idle()

        assertEquals(1, waitingSyncs().size)
    }

    /** Audit M6. */
    @Test
    fun theAirQualityCardShowsTheValueWithItsWord() {
        val binding = loadInTheApp(edmonton, 9.0, airQuality = """{"current":{"us_aqi":42}}""")
        assertEquals("42 • Good", binding.root.findViewById<TextView>(R.id.tvAqi).text.toString())
    }
}
