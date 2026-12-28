// Puts a place on the main screen: its alerts at once, its stored forecast or dashes, and then a fresh forecast.
package com.weatherapp.libre

import com.weatherapp.theme.BoutiqueThemeEngine
import android.content.res.ColorStateList
import android.text.format.DateFormat
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.weatherapp.libre.alerts.AlertBannerManager
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.globe.EarthPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class WeatherDisplayManager(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val locationPreferences: LocationPreferences,
    private val repository: WeatherRepository,
    private val astronomyManager: AstronomyDisplayManager,
    private val lifecycleScope: CoroutineScope
) {

    var currentLocation: LocationItem = LocationItem(id = 0L, name = "Ottawa", admin1 = "Ontario", country = "Canada", latitude = 45.4215, longitude = -75.6972)
        private set

    /** The zone of [currentLocation]; null while no forecast of it, however old, has told it. */
    var locationTimezone: String? = null
        private set

    /** The forecast on the screen; null when there is none for [currentLocation]. */
    var currentResponse: WeatherResponse? = null
        private set
    var forecastAdapter: DayForecastAdapter? = null
    var alertBannerManager: AlertBannerManager? = null
    var metricGridAdapter: MetricGridAdapter? = null
    var hourlyDisplayManager: HourlyDisplayManager? = null
    var facts: SectionFacts? = null

    private val clock = PlaceClock(activity, binding)
    private val card = TodayCard(activity, binding, locationPreferences, astronomyManager)
    private val playDay = PlayDay(binding, clock, card, dayAt = { moment -> currentResponse?.let { dayAt(it, moment) } }, showNow = ::showThePresent)

    /** What was drawn last: for which place, on which date there, of which day, and as the present weather or as an old forecast. */
    private var shownPlace: LocationItem? = null
    private var shownOn: LocalDate? = null
    private var shownDay: DayForecast? = null
    private var isShownAsPresent = false

    /** The forecast that was on the screen when a load failed: nothing newer can be had for now. */
    private var lastKnown: WeatherResponse? = null

    private val clockHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val clockRunnable = object : Runnable {
        override fun run() {
            followTheClock(Instant.now())

            // Align the tick to the top of the next minute
            val delayMs = 60000L - (System.currentTimeMillis() % 60000L)
            clockHandler.postDelayed(this, delayMs)
        }
    }

    init {
        activity.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onResume(owner: androidx.lifecycle.LifecycleOwner) {
                clockHandler.post(clockRunnable)
                loadAgainIfOld()
            }
            override fun onPause(owner: androidx.lifecycle.LifecycleOwner) {
                clockHandler.removeCallbacks(clockRunnable)
                playDay.leave()
            }
        })
        ViewCompat.setAccessibilityDelegate(binding.globe, GlobeSpeech { zoneNamed(locationTimezone) })
        setupHeroCardClickListener()
        astronomyManager.fillSevenDays = { fillSevenDays(Instant.now()) }
    }

    fun cleanup() {
        clockHandler.removeCallbacksAndMessages(null)
        forecastAdapter?.stop()
    }

    /** Once a minute: the time in the header, the hour that is "now", and the day, which may have changed at the place. A test gives another day as [now]. */
    internal fun followTheClock(now: Instant) {
        if (playDay.isNow) showMoment(now)
        updateAlertBanner()
        if (astronomyManager.activeInlineSubTab == InlineSubTab.NATURAL_LIGHT) astronomyManager.updateInlineGoldenHourDisplay(currentLocation, now)
        val response = currentResponse ?: return

        if (!isShownRight(response, now)) {
            // The forecast has just become old, or its day has passed. Without a network one try is enough.
            if (isShownAsPresent && loadWeatherJob?.isActive != true) loadWeather() else showForecast(response, now)
            return
        }
        hourlyDisplayManager?.rebuildHourlyList()
        if (isShownAsPresent && playDay.isNow) card.showMinute(now)
        if (astronomyManager.activeInlineSubTab in updateFacts(now)) astronomyManager.updateActivePage(now)
    }

    /** The clock and the globe: always the present, also over an old forecast. */
    private fun showMoment(now: Instant) {
        clock.show(currentLocation.name, zoneNamed(locationTimezone), now)
        binding.globe.setMoment(now.toEpochMilli())
    }

    /** After a played day. */
    private fun showThePresent() {
        showMoment(Instant.now())
        shownDay?.let(::updateDetailCard) ?: card.clear()
    }

    /** The sections whose fact is over by the time alone. */
    private fun updateFacts(now: Instant): Set<InlineSubTab> {
        val response = currentResponse
        val zoneId = zoneNamed(locationTimezone)
        val inputs = if (response == null || zoneId == null) null else {
            FactInputs(currentLocation, zoneId, response, locationPreferences.getUnitSystem(), DateFormat.is24HourFormat(activity), now)
        }
        return facts?.update(inputs).orEmpty()
    }

    /** When the app comes to the front. A load that is under way is left alone. */
    private fun loadAgainIfOld() {
        if (shownPlace == null || loadWeatherJob?.isActive == true) return
        if (!isFresh(currentResponse, activeModel(), Instant.now())) loadWeather()
    }

    private fun activeModel(): ForecastModel = locationPreferences.getActiveModelForLocation(currentLocation)

    private fun isFresh(response: WeatherResponse?, model: ForecastModel, now: Instant): Boolean =
        response != null && isPresent(response, now) && (response.sourceModel ?: model) == model

    private fun isShownRight(response: WeatherResponse?, now: Instant): Boolean {
        if (shownPlace != currentLocation || response !== currentResponse) return false
        if (response == null) return true
        return shownOn == response.dateAtPlace(now) && isShownAsPresent == isPresent(response, now)
    }

    /** Within the time the user set a forecast counts as the present one, unless it is an hour old and a load has just failed. */
    private fun isPresent(response: WeatherResponse, now: Instant): Boolean =
        !response.isOld(locationPreferences, now) && !(response === lastKnown && response.isPastTheHour(now))

    /** Changes to [location]. From here on nothing of the place before it is on the screen. */
    fun showPlace(location: LocationItem) {
        currentLocation = location
        updateLocationHeader()
        loadWeather()
    }

    fun updateLocationHeader() {
        val density = binding.root.resources.displayMetrics.density
        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        binding.tvLocationName.text = breakableAtHyphens(currentLocation.displayName)
        binding.tvLocationName.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_down, 0)
        androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(binding.tvLocationName, android.content.res.ColorStateList.valueOf(palette.textPrimary))
        binding.tvLocationName.compoundDrawablePadding = (4 * density).toInt()
    }

    private var loadWeatherJob: Job? = null

    /**
     * Shows the last forecast of the place, however old, or dashes; then asks for a new one, unless the last is fresh.
     * The load before it is cancelled, so that it cannot write the values of a place that is no longer chosen.
     */
    fun loadWeather(forceRefresh: Boolean = false) {
        loadWeatherJob?.cancel()
        val now = Instant.now()
        val place = currentLocation
        val model = activeModel()

        updateAlertBanner()
        val last = repository.getLastForecast(place, model, locationPreferences)
        if (!isShownRight(last, now)) showForecast(last, now)
        binding.tvAttribution.text = (last?.sourceModel ?: model).getSourceAttribution(activity)
        binding.layoutError.visibility = View.GONE

        if (!forceRefresh && locationPreferences.isCacheTtlEnabled() && isFresh(last, model, now)) {
            showLoadingEnded()
            return
        }

        binding.pbLoading.visibility = View.VISIBLE
        loadWeatherJob = lifecycleScope.launch {
            val result = repository.getWeatherForecast(
                latitude = place.latitude,
                longitude = place.longitude,
                model = model,
                forceRefresh = true,
                locationPreferences = locationPreferences
            )
            ensureActive()

            showLoadingEnded()
            result.fold(
                onSuccess = { response ->
                    showForecast(response, Instant.now())
                    binding.tvAttribution.text = model.getSourceAttribution(activity)
                    redrawWidgetsOf(activity.applicationContext, place)
                },
                onFailure = {
                    lastKnown = currentResponse
                    val moment = Instant.now()
                    if (!isShownRight(currentResponse, moment)) showForecast(currentResponse, moment)
                    showError()
                }
            )
        }
    }

    private fun showLoadingEnded() {
        binding.pbLoading.visibility = View.GONE
        binding.swipeRefresh.isRefreshing = false
    }

    private fun showError() {
        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        binding.layoutError.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        binding.tvErrorMessage.setTextColor(palette.textPrimary)
        binding.layoutError.visibility = View.VISIBLE
        Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_failed_load_weather), Toast.LENGTH_SHORT).show()
    }

    /** Draws the forecast on the screen again in the units that are set now. */
    fun showInCurrentUnits() = showForecast(currentResponse, Instant.now())

    /**
     * Fills the whole screen from [response], or empties it when there is none. The card shows an old forecast as it was
     * when it was fetched, under that date and time; the lists always begin with the present day and hour.
     */
    private fun showForecast(response: WeatherResponse?, now: Instant) {
        currentResponse = response
        shownPlace = currentLocation
        shownOn = response?.dateAtPlace(now)
        isShownAsPresent = response != null && isPresent(response, now)
        locationTimezone = response?.placeZone()?.id
        binding.globe.setPlace(EarthPoint(currentLocation.latitude, currentLocation.longitude), currentLocation.name)
        playDay.startWith(currentLocation, zoneNamed(locationTimezone), response)
        showMoment(now)

        astronomyManager.setLocation(currentLocation, locationTimezone)
        astronomyManager.currentHourlyCloudCoverMap = response?.let(HourlyMapper::hourlyCloudCover)
        astronomyManager.updateActivePage()

        shownDay = response?.let { dayOfTheCard(it, now) }
        shownDay?.let(::updateDetailCard) ?: card.clear()

        forecastAdapter?.setUnitSystem(locationPreferences.getUnitSystem())
        forecastAdapter?.setLocation(currentLocation, locationTimezone)
        daysShownFrom = null
        if (astronomyManager.activeInlineSubTab == InlineSubTab.SEVEN_DAY) fillSevenDays(now) else forecastAdapter?.submitList(emptyList())
        hourlyDisplayManager?.updateHourlyData(response, locationTimezone, currentLocation)
        astronomyManager.sections?.charts?.show(currentLocation, response)
        updateFacts(now)
    }

    /** The forecast in the 7-day list; null while the list is empty, because its section is closed. */
    private var daysShownFrom: WeatherResponse? = null

    /** The Sun of eight days takes its time, so only when the section is open. Opened again, the list is as it was left. */
    private fun fillSevenDays(now: Instant) {
        val response = currentResponse
        if (response != null && response === daysShownFrom) return
        daysShownFrom = response
        forecastAdapter?.submitList(response?.let { daysFrom(it, now) }.orEmpty())
    }

    private fun momentOfTheCard(response: WeatherResponse?, now: Instant): Instant =
        if (response == null || isShownAsPresent) now else response.fetchedAt

    private fun dayOfTheCard(response: WeatherResponse, now: Instant): DayForecast? = dayAt(response, momentOfTheCard(response, now))

    private fun dayAt(response: WeatherResponse, moment: Instant): DayForecast? = repository.processTodayForecast(
        response = response,
        latitude = currentLocation.latitude,
        longitude = currentLocation.longitude,
        datePattern = activity.getString(R.string.date_pattern_short),
        clock = Clock.fixed(moment, ZoneOffset.UTC)
    )

    private fun daysFrom(response: WeatherResponse, now: Instant): List<DayForecast> = repository.processDailyForecast(
        response = response,
        latitude = currentLocation.latitude,
        longitude = currentLocation.longitude,
        datePattern = activity.getString(R.string.date_pattern_short),
        clock = Clock.fixed(now, ZoneOffset.UTC)
    )

    fun updateAlertBanner() {
        alertBannerManager?.updateAlertBanner(currentLocation)
    }

    fun updateDetailCard(day: DayForecast) {
        shownDay = day
        val now = Instant.now()
        card.show(day, currentResponse?.current, currentLocation, locationTimezone, momentOfTheCard(currentResponse, now), isShownAsPresent)
    }

    fun setupHeroCardClickListener() {
        val heroView = binding.root.findViewById<View>(R.id.layoutHeroSection) ?: return
        heroView.setOnClickListener {
            val response = currentResponse
            val activeModel = activeModel()
            val sourceModel = response?.sourceModelName?.ifEmpty { activeModel.idKey } ?: activeModel.idKey

            val formattedDateStr = if (response != null && response.fetchedAtEpochMillis > 0L) {
                val formatter = dateAndTimeFormatter(activity)
                response.fetchedAt.atZone(response.placeZone()).format(formatter)
            } else {
                activity.getString(R.string.label_unknown)
            }

            val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
            val density = activity.resources.displayMetrics.density

            val dialog = MaterialAlertDialogBuilder(activity)
                .setTitle(activity.getString(R.string.title_data_information))
                .setMessage(
                    listOfNotNull(
                        activity.getString(R.string.msg_data_information, formattedDateStr, sourceModel),
                        response?.filledFromBestMatch?.let { activity.getString(it.noteRes) }
                    ).joinToString("\n")
                )
                .setPositiveButton(activity.getString(R.string.btn_ok), null)
                .create()

            dialog.setOnShowListener {
                val shapeDrawable = com.google.android.material.shape.MaterialShapeDrawable(
                    com.google.android.material.shape.ShapeAppearanceModel.builder()
                        .setAllCornerSizes(16 * density)
                        .build()
                ).apply {
                    fillColor = ColorStateList.valueOf(palette.surfaceCard)
                }
                dialog.window?.setBackgroundDrawable(shapeDrawable)

                dialog.colour(palette)
            }

            dialog.show()
        }
    }

    companion object {
        fun shouldShowFeelsLike(isToday: Boolean, apparentTemperature: Double?): Boolean {
            return isToday && apparentTemperature != null
        }
    }
}
