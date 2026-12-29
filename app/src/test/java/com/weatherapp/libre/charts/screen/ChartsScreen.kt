// Test helper: opens the charts screen for a place at the moment of the recordings, with the recorded answers behind it.
package com.weatherapp.libre.charts.screen

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.FakeServices

import com.weatherapp.libre.forecastJson
import com.weatherapp.libre.shownTexts
import com.weatherapp.libre.storeForecastFile
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowDialog
import java.io.Closeable
import java.time.Duration

class ChartsScreen(private val services: FakeServices, model: ForecastModel = ForecastModel.GEM) : Closeable {

    private val app = RuntimeEnvironment.getApplication()
    val preferences = LocationPreferences(app).apply { saveForecastModel(model) }
    /** What the app holds, as the service sent it; without it made-up numbers. */
    var forecast: String? = null
    lateinit var controller: ActivityController<ChartsActivity>
    val activity: ChartsActivity get() = controller.get()

    /** [isFirst]: the charts are opened for the first time since the app runs. The app holds a forecast for the place, as it does when the user comes from the main page. */
    fun open(place: ChartPlace, name: String, state: android.os.Bundle? = null, isFirst: Boolean = true): ChartsScreen {
        if (isFirst) ChartsActivity.lastShown = R.id.btnViewHours
        val location = LocationItem(id = 1L, name = name, countryCode = place.countryCode, latitude = place.latitude, longitude = place.longitude)
        preferences.saveTabCount(1)
        preferences.saveTabLocation(0, location)
        val model = preferences.getActiveModelForLocation(location)
        val json = forecast ?: forecastJson(place.zone, services.now, 0.0, model = model).replace("\"elevation\":10.0", "\"elevation\":${place.elevation}")
        preferences.storeForecastFile(location, json, services.now.toEpochMilli(), model)
        controller = Robolectric.buildActivity(ChartsActivity::class.java)
        activity.clock = { services.now }
        activity.charts = services.repository(app)
        if (state == null) controller.setup() else controller.setup(state)
        return this
    }

    fun idle() = shadowOf(app.mainLooper).idle()

    fun await(what: String, condition: () -> Boolean) {
        repeat(4000) {
            // A little of the phone's time too: a drawing can wait for its turn
            pass(1)
            if (condition()) return
            Thread.sleep(5)
        }
        throw AssertionError("Timed out waiting for $what")
    }

    /** A moment in which the main thread does what it has to, and the others too. */
    fun settle() = repeat(5) {
        idle()
        Thread.sleep(20)
    }

    fun bar(): LoadingBar = activity.findViewById(R.id.barChartsLoading)

    /** Until everything has come or failed and is drawn; the time goes on for it. */
    fun awaitAll(): ChartsScreen = apply {
        await("the first drawing") { chart().contentDescription != null || shownWhileHidden() }
        settle()
        await("the parts") {
            if (bar().state != null) pass(500)
            bar().state == null
        }
        pass(500)
        settle()
    }

    private fun shownWhileHidden() = !chart().isShown

    /** Lets [millis] of the phone's time pass. */
    fun pass(millis: Long) = shadowOf(app.mainLooper).idleFor(Duration.ofMillis(millis))

    /** Goes to a view by its button and waits for all that it shows; the 30-year averages come last. */
    fun show(button: Int): ChartsScreen = apply {
        tap(button)
        settle()
        awaitAll()
    }

    fun chart(): HoursChartView = activity.findViewById(R.id.chartHours)

    fun text(id: Int): String = activity.findViewById<TextView>(id).text.toString()

    /** The panel "About this data", which this opens and closes: its headings and paragraphs, a line each. */
    fun about(): String {
        tap(R.id.btnChartAbout)
        val panel = ShadowDialog.getLatestDialog()
        val said = panel.window!!.decorView.shownTexts().joinToString("\n") { it.text }.replace('\u00A0', ' ')
        panel.dismiss()
        idle()
        return said
    }

    /** What stands under the chart. */
    fun words(): List<String> = activity.findViewById<ViewGroup>(R.id.flowChartWords).let { flow -> (0 until flow.childCount).mapNotNull { (flow.getChildAt(it) as? TextView)?.text?.toString() } }

    fun tap(id: Int) {
        activity.findViewById<View>(id).performClick()
        idle()
    }

    override fun close() {
        controller.pause().stop().destroy()
    }
}
