// Test helper: opens the real main screen over stored forecasts, with a network that fails, counts or keeps waiting.
package com.weatherapp.libre

import android.app.Application
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.RecyclerView
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import org.junit.Assert.assertTrue
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowDialog
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Collections
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Fails every request before it leaves the app, and notes the host that was asked for. */
class DeadNetwork : Interceptor {
    val hosts: MutableList<String> = Collections.synchronizedList(mutableListOf<String>())

    /** While it is set and closed, every request waits: a slow network. */
    @Volatile
    var gate: CountDownLatch? = null

    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url
        hosts.add(url.host)
        if (url.host == "api.open-meteo.com" && url.queryParameter("models") != null) forecasts.incrementAndGet()
        gate?.await(20, TimeUnit.SECONDS)
        throw IOException("no network")
    }

    private val forecasts = AtomicInteger()

    /** The requests of a model's forecast, one for each load; the one for UV index and visibility is not counted. */
    val forecastRequests: Int get() = forecasts.get()
}

val edmonton = LocationPreferences.DEFAULT_EDMONTON
val montreal = LocationPreferences.DEFAULT_MONTREAL
val sydney = LocationItem(id = 2L, name = "Sydney", country = "Australia", countryCode = "AU", latitude = -33.8688, longitude = 151.2093)
val edmontonZone: ZoneId = ZoneId.of("America/Edmonton")
val montrealZone: ZoneId = ZoneId.of("America/Toronto")
val sydneyZone: ZoneId = ZoneId.of("Australia/Sydney")

/**
 * An answer of the service, fetched at [fetched]: 8 days from that date in [zone] and their hours. The temperature of an
 * hour is that hour of the day, so a row shows which one it is; the maximum of day n is 20 + n.
 */
fun forecastJson(
    zone: ZoneId,
    fetched: Instant,
    temperature: Double,
    withOffset: Boolean = true,
    model: ForecastModel = ForecastModel.GEM,
    windDirection: Int = 180,
    uv: Double = 1.0
): String {
    val firstDay = fetched.atZone(zone).toLocalDate()
    val days = (0L until 8L).map { firstDay.plusDays(it) }
    val hours = days.flatMap { day -> (0..23).map { "\"${day}T%02d:00\"".format(Locale.US, it) } }
    val offset = if (withOffset) "\"utc_offset_seconds\":${zone.rules.getOffset(fetched).totalSeconds}," else ""
    fun daily(name: String, value: (Int) -> Any) = "\"$name\":[${days.indices.joinToString(",") { value(it).toString() }}]"
    fun everyHour(name: String, value: Any) = "\"$name\":[${hours.joinToString(",") { value.toString() }}]"
    return """{"latitude":1.0,"longitude":1.0,"elevation":10.0,$offset"timezone":"${zone.id}",
        "current":{"temperature_2m":$temperature,"relative_humidity_2m":61,"apparent_temperature":${temperature - 1},"weather_code":3,
        "wind_speed_10m":10.0,"wind_direction_10m":$windDirection,"visibility":9000,"uv_index":$uv,"cloud_cover":50},
        "daily":{${daily("time") { "\"${days[it]}\"" }},${daily("weather_code") { 3 }},${daily("temperature_2m_max") { 20.0 + it }},
        ${daily("temperature_2m_min") { it }}},
        "hourly":{"time":[${hours.joinToString(",")}],"temperature_2m":[${hours.indices.joinToString(",") { "${it % 24}.0" }}],
        ${everyHour("cloud_cover", 50)},${everyHour("wind_speed_10m", 10.0)},${everyHour("wind_direction_10m", windDirection)},
        ${everyHour("uv_index", uv)}},
        "fetched_at_epoch_millis":${fetched.toEpochMilli()},"source_model_name":"${model.idKey}"}"""
}

fun LocationPreferences.storeForecast(
    place: LocationItem,
    zone: ZoneId,
    fetched: Instant,
    temperature: Double,
    withOffset: Boolean = true,
    model: ForecastModel = ForecastModel.GEM,
    windDirection: Int = 180,
    uv: Double = 1.0
) = storeForecastFile(place, forecastJson(zone, fetched, temperature, withOffset, model, windDirection, uv), fetched.toEpochMilli(), model)

fun LocationPreferences.storeForecastFile(place: LocationItem, json: String, fetchedMillis: Long, model: ForecastModel = ForecastModel.GEM) =
    savePersistentCache(
        String.format(Locale.US, "cache_v2_%.4f_%.4f_%s", place.latitude, place.longitude, model.openMeteoKey), json, fetchedMillis
    )

/** A forecast of 0 minutes ago is fresh: of the date that it is at the place, whenever the test runs. */
fun minutesAgo(minutes: Long): Instant = Instant.now().minus(minutes, ChronoUnit.MINUTES)

/** Waits for the next [unit] when this one ends within [seconds], for what must not go on into it. */
fun keepClearOfTheEndOf(unit: ChronoUnit, seconds: Long) {
    val now = Instant.now()
    val left = Duration.between(now, now.truncatedTo(unit).plus(1, unit))
    if (left.seconds < seconds) Thread.sleep(left.toMillis() + 50)
}

private val PAGE_IDS = mapOf(
    InlineSubTab.HOURLY to R.id.layoutInlineHourlyContainer,
    InlineSubTab.SEVEN_DAY to R.id.layoutInlineSevenDayContainer,
    InlineSubTab.NATURAL_LIGHT to R.id.layoutInlineGoldenHourContainer,
    InlineSubTab.LUNAR_CALENDAR to R.id.layoutInlineLunarCalendarContainer,
    InlineSubTab.NIGHT_VISIBILITY to R.id.layoutInlineNightVisibilityContainer,
    InlineSubTab.DARK_SKY to R.id.layoutInlineDarkSkyContainer,
    InlineSubTab.SOLUNAR to R.id.layoutInlineSolunarContainer
)

/** The main screen with Edmonton, Montreal and Sydney on its tabs. Call [open] after the forecasts are stored, and [close] at the end. */
class MainScreenHarness {
    val app: Application = RuntimeEnvironment.getApplication()
    val network = DeadNetwork()
    val preferences = LocationPreferences(app)
    lateinit var controller: ActivityController<MainActivity>

    /** The version that [open] starts. */
    var versionCode = BuildConfig.VERSION_CODE
    private val previousZone: TimeZone = TimeZone.getDefault()

    val main: MainActivity get() = controller.get()

    init {
        keepClearOfTheEndOf(ChronoUnit.HOURS, seconds = 60) // a forecast of 0 minutes ago would be one of yesterday
        initializeWorkManagerWithoutWidgetSync(app)
        preferences.setFirstLaunchCompleted()
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
        preferences.saveTabCount(3)
        listOf(edmonton, montreal, sydney).forEachIndexed(preferences::saveTabLocation)
    }

    fun phoneIn(zone: String) = TimeZone.setDefault(TimeZone.getTimeZone(zone))

    fun open(state: Bundle? = null): MainActivity {
        controller = Robolectric.buildActivity(MainActivity::class.java)
        main.repository = WeatherRepository(OkHttpClient.Builder().addInterceptor(network).build())
        main.versionCode = versionCode
        if (state == null) controller.setup() else controller.setup(state)
        idle()
        return main
    }

    /** Whether the page glides or jumps to a place, as the user sets it for the whole phone. */
    fun setAnimations(areOn: Boolean) {
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, if (areOn) 1f else 0f)
    }

    /** What a turn of the phone does: this activity ends and a new one starts from its saved state. */
    fun turnThePhone() {
        val state = Bundle()
        controller.pause().stop().saveInstanceState(state).destroy()
        open(state)
    }

    fun toTheBackAndToTheFront() {
        controller.pause().stop()
        idle()
        controller.start().resume()
        idle()
    }

    /** From here on only the test moves the clock on: the screen's own tick would bring the real time back. */
    fun holdTheClock() {
        controller.pause()
        idle()
    }

    fun idle() = shadowOf(app.mainLooper).idle()

    fun await(what: String, condition: () -> Boolean) {
        repeat(2000) {
            idle()
            if (condition()) return
            Thread.sleep(5)
        }
        throw AssertionError("Timed out waiting for $what")
    }

    /** Until the load that runs has failed, which shows the error panel. */
    fun awaitFailedLoad() = await("the end of the load") {
        main.binding.pbLoading.visibility == View.GONE && main.binding.layoutError.visibility == View.VISIBLE
    }

    fun selectTab(index: Int) {
        main.binding.tabLayoutLocations.getTabAt(index)!!.select()
        idle()
    }

    fun text(id: Int): String = main.findViewById<TextView>(id).text.toString()

    /** The page of a section, by its view id; for [InlineSubTab.CURRENT], which has no row, the front page above them. */
    fun page(section: InlineSubTab): View = main.findViewById(PAGE_IDS[section] ?: R.id.layoutCurrentWeather)

    /** The row of a section: the view just above its page. */
    fun row(section: InlineSubTab): View = (page(section).parent as ViewGroup).let { it.getChildAt(it.indexOfChild(page(section)) - 1) }

    /** What the user taps of the row, and what a screen reader reads. */
    fun button(section: InlineSubTab): View = row(section).findViewById(R.id.layoutSectionButton)

    /** When the forecast on the front page is from; null while it counts as the present weather. */
    fun age(): String? = main.binding.tvForecastAge.takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    /** The second line of the row: its key fact. */
    fun line(section: InlineSubTab): String = row(section).findViewById<TextView>(R.id.tvSectionFact).text.toString()

    fun tap(section: InlineSubTab) {
        assertTrue("$section has no row", row(section).visibility == View.VISIBLE && button(section).performClick())
        idle()
    }

    /** The sections whose page is on the screen. */
    fun openPages(): List<InlineSubTab> = PAGE_IDS.keys.filter { page(it).visibility == View.VISIBLE }

    /** The sections that have a row, in their order on the screen. */
    fun shownRows(): List<InlineSubTab> {
        val list = main.findViewById<ViewGroup>(R.id.layoutSections)
        return PAGE_IDS.keys.filter { row(it).visibility == View.VISIBLE }.sortedBy { list.indexOfChild(row(it)) }
    }

    /** The texts of every row of the list [id]. */
    fun rowsOf(id: Int): List<List<String>> {
        val adapter = main.findViewById<RecyclerView>(id).adapter ?: return emptyList()
        return (0 until adapter.itemCount).map { position ->
            val holder = adapter.createViewHolder(FrameLayout(main), adapter.getItemViewType(position))
            adapter.bindViewHolder(holder, position)
            holder.itemView.allTexts()
        }
    }

    fun close() {
        network.gate?.countDown()
        if (::controller.isInitialized) {
            ShadowDialog.getShownDialogs().forEach { it.dismiss() }
            controller.pause().stop().destroy()
        }
        TimeZone.setDefault(previousZone)
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_UNSPECIFIED)
    }
}
