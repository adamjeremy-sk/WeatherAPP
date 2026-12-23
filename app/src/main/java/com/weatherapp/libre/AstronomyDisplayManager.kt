package com.weatherapp.libre

import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.view.KeyEvent
import android.view.View
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.lunar.Observer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.annotation.Keep

@Keep
enum class InlineSubTab {
    CURRENT,
    HOURLY,
    SEVEN_DAY,
    NATURAL_LIGHT,
    DARK_SKY,
    NIGHT_VISIBILITY,
    SOLUNAR,
    LUNAR_CALENDAR
}

class AstronomyDisplayManager(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val locationPreferences: LocationPreferences
) {

    val savedSubTabIdx = locationPreferences.getSavedInlineSubTab()
    var activeInlineSubTab = InlineSubTab.entries.getOrElse(savedSubTabIdx) { InlineSubTab.CURRENT }
    /** A date the user moved to; null stands for today at the place, so it follows a change of place. */
    private var pickedGoldenDate: LocalDate? = null
    private var pickedLunarDate: LocalDate? = null
    var inlineGoldenDate: LocalDate
        get() = pickedGoldenDate ?: todayAtPlace()
        set(value) { pickedGoldenDate = value.takeIf { it != todayAtPlace() } }
    var inlineLunarWeekDate: LocalDate
        get() = pickedLunarDate ?: todayAtPlace()
        set(value) { pickedLunarDate = value.takeIf { it != todayAtPlace() } }
    lateinit var inlineSolarPhaseAdapter: SolarPhaseAdapter
    var hourlyDisplayManager: HourlyDisplayManager? = null

    val darkSkyManager = DarkSkyManager()
    val nightVisibilityManager = NightVisibilityManager()
    val solunarManager = SolunarManager()

    val darkSkyAdapter = DarkSkyWindowAdapter()
    val nightVisAdapter = NightVisibilityPeriodAdapter()
    val solunarAdapter = SolunarDayAdapter()

    private var lunarDebounceJob: Job? = null
    lateinit var lunarCalendarAdapter: com.weatherapp.libre.almanac.LunarDayAdapter
    private var lunarDaysPlace: Pair<LocationItem, ZoneId>? = null

    var currentHourlyCloudCoverMap: Map<Instant, Double>? = null
    private var calculationJob: Job? = null

    private companion object {
        const val MAX_VOLUME_HOLD_MS = 10000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var isVolumeKeyHeld = false
    private var volumeKeyDirection = 1
    private var volumeKeyHoldStartTime = 0L

    private val rapidCycleRunnable = object : Runnable {
        override fun run() {
            if (isVolumeKeyHeld) {
                if (System.currentTimeMillis() - volumeKeyHoldStartTime > MAX_VOLUME_HOLD_MS) {
                    isVolumeKeyHeld = false
                    return
                }
                if (activeInlineSubTab == InlineSubTab.NATURAL_LIGHT) {
                    inlineGoldenDate = if (volumeKeyDirection > 0) inlineGoldenDate.plusDays(1) else inlineGoldenDate.minusDays(1)
                    updateInlineGoldenHourDisplay(currentLocationItem)
                } else if (activeInlineSubTab == InlineSubTab.LUNAR_CALENDAR) {
                    inlineLunarWeekDate = if (volumeKeyDirection > 0) inlineLunarWeekDate.plusWeeks(1) else inlineLunarWeekDate.minusWeeks(1)
                    updateInlineLunarCalendarDisplay(currentLocationItem)
                }

                handler.postDelayed(this, volumeScrollDelayMs())
            }
        }
    }

    init {
        activity.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onPause(owner: androidx.lifecycle.LifecycleOwner) {
                stopVolumeKeyLoop()
            }
        })
    }

    private var currentLocationItem: LocationItem = LocationItem(id = 0L, name = "Ottawa", admin1 = "Ontario", country = "Canada", latitude = 45.4215, longitude = -75.6972)
    private var locationTimezoneStr: String? = null

    fun setupUI() {
        activity.findViewById<RecyclerView>(R.id.rvDarkSkyWindows)?.apply {
            layoutManager = LinearLayoutManager(activity)
            adapter = darkSkyAdapter
        }
        activity.findViewById<RecyclerView>(R.id.rvNightVisPeriods)?.apply {
            layoutManager = LinearLayoutManager(activity)
            adapter = nightVisAdapter
        }
        activity.findViewById<RecyclerView>(R.id.rvSolunarDays)?.apply {
            layoutManager = LinearLayoutManager(activity)
            adapter = solunarAdapter
        }
    }

    fun buildObserver(location: LocationItem): Observer {
        return Observer(
            latitudeDegrees = location.latitude,
            longitudeDegrees = location.longitude,
            elevationMeters = location.elevationMeters
        )
    }

    fun resolveZoneId(timezoneStr: String?): ZoneId = zoneNamed(timezoneStr) ?: ZoneId.systemDefault()

    private fun todayAtPlace(): LocalDate = LocalDate.now(resolveZoneId(locationTimezoneStr))

    private fun volumeScrollDelayMs(): Long = when (locationPreferences.getVolumeScrollSpeedIndex()) {
        1 -> 250L
        2 -> 200L
        3 -> 160L
        4 -> 120L
        5 -> 80L
        6 -> 50L
        7 -> 30L
        else -> 120L
    }

    fun formatInstant(instant: Instant?, zoneId: ZoneId, is24Hour: Boolean = false): String {
        if (instant == null) return "——"
        val zdt = AstroDisplayTime.nearestMinute(instant).atZone(zoneId)
        val pattern = if (is24Hour) "HH:mm" else "h:mm a"
        return zdt.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }

    /** Without a [timezone] the pages wait: a time in the phone's zone would be wrong for the place. */
    fun setLocation(location: LocationItem, timezone: String?) {
        if (timezone == null || location != currentLocationItem || timezone != locationTimezoneStr) {
            listOf(calculationJob, lunarDebounceJob).forEach { it?.cancel() }
            currentHourlyCloudCoverMap = null
            activity.emptyAstronomyPages(isWaiting = timezone == null)
        }
        currentLocationItem = location
        locationTimezoneStr = timezone
    }

    fun switchInlineSubTab(subTab: InlineSubTab, location: LocationItem, timezone: String?) {
        activeInlineSubTab = subTab
        setLocation(location, timezone)
        locationPreferences.saveInlineSubTab(subTab.ordinal)

        val weatherVis = if (subTab == InlineSubTab.CURRENT) View.VISIBLE else View.GONE
        val hourlyVis = if (subTab == InlineSubTab.HOURLY) View.VISIBLE else View.GONE
        val sevenDayVis = if (subTab == InlineSubTab.SEVEN_DAY) View.VISIBLE else View.GONE
        val naturalLightVis = if (subTab == InlineSubTab.NATURAL_LIGHT) View.VISIBLE else View.GONE
        val darkSkyVis = if (subTab == InlineSubTab.DARK_SKY) View.VISIBLE else View.GONE
        val nightVisVis = if (subTab == InlineSubTab.NIGHT_VISIBILITY) View.VISIBLE else View.GONE
        val solunarVis = if (subTab == InlineSubTab.SOLUNAR) View.VISIBLE else View.GONE
        val lunarCalendarVis = if (subTab == InlineSubTab.LUNAR_CALENDAR) View.VISIBLE else View.GONE

        activity.findViewById<View>(R.id.layoutWeatherDetailsContainer)?.visibility = weatherVis
        activity.findViewById<View>(R.id.layoutHeroSection)?.visibility = weatherVis
        activity.findViewById<View>(R.id.layoutInlineHourlyContainer)?.visibility = hourlyVis
        activity.findViewById<View>(R.id.layoutInlineSevenDayContainer)?.visibility = sevenDayVis
        activity.findViewById<View>(R.id.layoutInlineGoldenHourContainer)?.visibility = naturalLightVis
        activity.findViewById<View>(R.id.layoutInlineDarkSkyContainer)?.visibility = darkSkyVis
        activity.findViewById<View>(R.id.layoutInlineNightVisibilityContainer)?.visibility = nightVisVis
        activity.findViewById<View>(R.id.layoutInlineSolunarContainer)?.visibility = solunarVis
        activity.findViewById<View>(R.id.layoutInlineLunarCalendarContainer)?.visibility = lunarCalendarVis

        val btnMenu = activity.findViewById<MaterialButton>(R.id.btnInlineMenu)
        if (btnMenu != null) {
            val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
            val density = activity.resources.displayMetrics.density
            btnMenu.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_down, 0)
            androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(btnMenu, android.content.res.ColorStateList.valueOf(palette.brandPrimary))
            btnMenu.compoundDrawablePadding = (4 * density).toInt()
        }
        when (subTab) {
            InlineSubTab.CURRENT -> {
                btnMenu?.text = activity.getString(R.string.subtab_current_weather)
                btnMenu?.setIconResource(R.drawable.ic_weather)
            }
            InlineSubTab.HOURLY -> {
                btnMenu?.text = activity.getString(R.string.subtab_hourly_dropdown)
                btnMenu?.setIconResource(R.drawable.ic_weather)
                hourlyDisplayManager?.rebuildHourlyList()
            }
            InlineSubTab.SEVEN_DAY -> {
                btnMenu?.text = activity.getString(R.string.subtab_seven_day)
                btnMenu?.setIconResource(R.drawable.ic_weather)
            }
            InlineSubTab.NATURAL_LIGHT -> {
                btnMenu?.text = activity.getString(R.string.subtab_natural_light_dropdown)
                btnMenu?.setIconResource(R.drawable.ic_golden_hour)
                updateInlineGoldenHourDisplay(location)
            }
            InlineSubTab.DARK_SKY -> {
                btnMenu?.text = activity.getString(R.string.subtab_dark_sky_dropdown)
                btnMenu?.setIconResource(R.drawable.ic_moon_new)
                updateDarkSkyDisplay(location)
            }
            InlineSubTab.NIGHT_VISIBILITY -> {
                btnMenu?.text = activity.getString(R.string.subtab_night_vis_dropdown)
                btnMenu?.setIconResource(R.drawable.ic_visibility)
                updateNightVisDisplay(location, currentHourlyCloudCoverMap)
            }
            InlineSubTab.SOLUNAR -> {
                btnMenu?.text = activity.getString(R.string.subtab_solunar_dropdown)
                btnMenu?.setIconResource(R.drawable.ic_moon_full)
                updateSolunarDisplay(location)
            }
            InlineSubTab.LUNAR_CALENDAR -> {
                btnMenu?.text = activity.getString(R.string.title_lunar_calendar)
                btnMenu?.setIconResource(R.drawable.ic_moon)
                updateInlineLunarCalendarDisplay(location)
            }
        }
        updateSevenDayForecastVisibility(subTab)
    }

    fun applyInitialLaunchState(isFreshLaunch: Boolean = false) {
        val subTab = if (isFreshLaunch) {
            locationPreferences.getDefaultLaunchSubTab()
        } else {
            activeInlineSubTab
        }
        activeInlineSubTab = subTab

        val btnMenu = activity.findViewById<MaterialButton>(R.id.btnInlineMenu)

        when (subTab) {
            InlineSubTab.CURRENT -> {
                btnMenu?.text = activity.getString(R.string.subtab_current_weather)
                btnMenu?.setIconResource(R.drawable.ic_weather)
            }
            InlineSubTab.HOURLY -> {
                btnMenu?.text = activity.getString(R.string.subtab_hourly_dropdown)
                btnMenu?.setIconResource(R.drawable.ic_weather)
            }
            InlineSubTab.SEVEN_DAY -> {
                btnMenu?.text = activity.getString(R.string.subtab_seven_day)
                btnMenu?.setIconResource(R.drawable.ic_weather)
            }
            InlineSubTab.NATURAL_LIGHT -> {
                btnMenu?.text = activity.getString(R.string.subtab_natural_light_dropdown)
                btnMenu?.setIconResource(R.drawable.ic_golden_hour)
            }
            InlineSubTab.DARK_SKY -> {
                btnMenu?.text = activity.getString(R.string.subtab_dark_sky_dropdown)
                btnMenu?.setIconResource(R.drawable.ic_moon_new)
            }
            InlineSubTab.NIGHT_VISIBILITY -> {
                btnMenu?.text = activity.getString(R.string.subtab_night_vis_dropdown)
                btnMenu?.setIconResource(R.drawable.ic_visibility)
            }
            InlineSubTab.SOLUNAR -> {
                btnMenu?.text = activity.getString(R.string.subtab_solunar_dropdown)
                btnMenu?.setIconResource(R.drawable.ic_moon_full)
            }
            InlineSubTab.LUNAR_CALENDAR -> {
                btnMenu?.text = activity.getString(R.string.title_lunar_calendar)
                btnMenu?.setIconResource(R.drawable.ic_moon)
                updateInlineLunarCalendarDisplay(currentLocationItem)
            }
        }

        updateSevenDayForecastVisibility(subTab)

        val weatherVis = if (subTab == InlineSubTab.CURRENT) View.VISIBLE else View.GONE
        val hourlyVis = if (subTab == InlineSubTab.HOURLY) View.VISIBLE else View.GONE
        val sevenDayVis = if (subTab == InlineSubTab.SEVEN_DAY) View.VISIBLE else View.GONE
        val naturalLightVis = if (subTab == InlineSubTab.NATURAL_LIGHT) View.VISIBLE else View.GONE
        val darkSkyVis = if (subTab == InlineSubTab.DARK_SKY) View.VISIBLE else View.GONE
        val nightVisVis = if (subTab == InlineSubTab.NIGHT_VISIBILITY) View.VISIBLE else View.GONE
        val solunarVis = if (subTab == InlineSubTab.SOLUNAR) View.VISIBLE else View.GONE
        val lunarCalendarVis = if (subTab == InlineSubTab.LUNAR_CALENDAR) View.VISIBLE else View.GONE

        activity.findViewById<View>(R.id.layoutWeatherDetailsContainer)?.visibility = weatherVis
        activity.findViewById<View>(R.id.layoutHeroSection)?.visibility = weatherVis
        activity.findViewById<View>(R.id.layoutInlineHourlyContainer)?.visibility = hourlyVis
        activity.findViewById<View>(R.id.layoutInlineSevenDayContainer)?.visibility = sevenDayVis
        activity.findViewById<View>(R.id.layoutInlineGoldenHourContainer)?.visibility = naturalLightVis
        activity.findViewById<View>(R.id.layoutInlineDarkSkyContainer)?.visibility = darkSkyVis
        activity.findViewById<View>(R.id.layoutInlineNightVisibilityContainer)?.visibility = nightVisVis
        activity.findViewById<View>(R.id.layoutInlineSolunarContainer)?.visibility = solunarVis
        activity.findViewById<View>(R.id.layoutInlineLunarCalendarContainer)?.visibility = lunarCalendarVis
    }

    fun updateSevenDayForecastVisibility(subTab: InlineSubTab = activeInlineSubTab) {
        val isInlineMode = !locationPreferences.getSevenDayAsMenuItem()
        val isVisible = isInlineMode && (subTab == InlineSubTab.CURRENT || subTab == InlineSubTab.HOURLY)
        val vis = if (isVisible) View.VISIBLE else View.GONE
        activity.findViewById<View>(R.id.tvForecastHeaderTitle)?.visibility = vis
        activity.findViewById<RecyclerView>(R.id.rvForecast)?.visibility = vis
    }

    fun updateDarkSkyDisplay(location: LocationItem = currentLocationItem, nowInstant: Instant = Instant.now()) {
        if (locationTimezoneStr == null) return
        currentLocationItem = location
        val zoneId = resolveZoneId(locationTimezoneStr)

        calculationJob?.cancel()
        calculationJob = activity.lifecycleScope.launch {
            val summaries = darkSkyManager.nightsFrom(nowInstant, 7, zoneId, location)
            val allWindows = summaries.flatMap { it.windows }

            darkSkyAdapter.submitList(allWindows, isMultiNight = true, zoneId = zoneId)

            val emptyTv = activity.findViewById<android.widget.TextView>(R.id.tvDarkSkyEmptyState)
            val rv = activity.findViewById<RecyclerView>(R.id.rvDarkSkyWindows)

            if (allWindows.isEmpty()) {
                val note = summaries.firstOrNull { !it.note.isNullOrEmpty() }?.note
                emptyTv?.text = activity.getString(SkyNote.textResOf(note, R.string.note_dark_sky_unavailable))
                emptyTv?.visibility = View.VISIBLE
                rv?.visibility = View.GONE
            } else {
                emptyTv?.visibility = View.GONE
                rv?.visibility = View.VISIBLE
            }
        }
    }

    fun updateNightVisDisplay(location: LocationItem = currentLocationItem, hourlyCloudCoverMap: Map<Instant, Double>? = currentHourlyCloudCoverMap, nowInstant: Instant = Instant.now()) {
        if (locationTimezoneStr == null) return
        currentLocationItem = location
        if (hourlyCloudCoverMap != null) {
            currentHourlyCloudCoverMap = hourlyCloudCoverMap
        }
        val zoneId = resolveZoneId(locationTimezoneStr)

        calculationJob?.cancel()
        calculationJob = activity.lifecycleScope.launch {
            val summaries = nightVisibilityManager.nightsFrom(nowInstant, 1, zoneId, location, currentHourlyCloudCoverMap)
            val allPeriods = summaries.flatMap { it.periods }

            nightVisAdapter.submitList(allPeriods, isMultiNight = false, zoneId = zoneId, today = nowInstant.atZone(zoneId).toLocalDate())

            val emptyTv = activity.findViewById<android.widget.TextView>(R.id.tvNightVisEmptyState)
            val rv = activity.findViewById<RecyclerView>(R.id.rvNightVisPeriods)

            if (allPeriods.isEmpty()) {
                val note = summaries.firstOrNull { !it.note.isNullOrEmpty() }?.note
                emptyTv?.text = activity.getString(SkyNote.textResOf(note, R.string.note_night_vis_unavailable))
                emptyTv?.visibility = View.VISIBLE
                rv?.visibility = View.GONE
            } else {
                emptyTv?.visibility = View.GONE
                rv?.visibility = View.VISIBLE
            }
        }
    }

    fun updateSolunarDisplay(location: LocationItem = currentLocationItem) {
        currentLocationItem = location
        val zoneId = zoneNamed(locationTimezoneStr) ?: return
        val currentDate = LocalDate.now(zoneId)

        val dates = (0..7).map { currentDate.plusDays(it.toLong()) }

        calculationJob?.cancel()
        calculationJob = activity.lifecycleScope.launch {
            val summaries = solunarManager.calculateSolunarForecast(dates, zoneId, location)

            solunarAdapter.submitList(summaries, zoneId = zoneId)

            val emptyTv = activity.findViewById<android.widget.TextView>(R.id.tvSolunarEmptyState)
            val rv = activity.findViewById<RecyclerView>(R.id.rvSolunarDays)

            if (summaries.isEmpty()) {
                emptyTv?.visibility = View.VISIBLE
                rv?.visibility = View.GONE
            } else {
                emptyTv?.visibility = View.GONE
                rv?.visibility = View.VISIBLE
            }
        }
    }

    var isLunarFilterActive: Boolean = false

    fun trigger3YearLunarMapGeneration(location: LocationItem = currentLocationItem) {
        val layoutProgress = activity.findViewById<View>(R.id.layoutLunarCacheProgress)
        val progressScore = activity.findViewById<ProgressBar>(R.id.progressLunarCache)
        val tvStatus = activity.findViewById<TextView>(R.id.tvLunarCacheProgressStatus)

        layoutProgress?.visibility = View.VISIBLE

        val zoneId = resolveZoneId(locationTimezoneStr)
        activity.lifecycleScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            val events = com.weatherapp.libre.almanac.LunarCacheManager.generate3YearMap(location, zoneId) { percent ->
                activity.runOnUiThread {
                    progressScore?.progress = percent
                    tvStatus?.text = activity.getString(R.string.status_lunar_cache_progress, percent)
                }
            }

            com.weatherapp.libre.almanac.LunarCacheManager.save3YearMapCache(activity.applicationContext, events, location, zoneId)

            activity.runOnUiThread {
                layoutProgress?.visibility = View.GONE
                isLunarFilterActive = true
                updateInlineLunarCalendarDisplay() // the place shown now, which may no longer be the list's
            }
        }
    }

    fun updateInlineLunarCalendarDisplay(location: LocationItem = currentLocationItem) {
        currentLocationItem = location
        val zoneId = zoneNamed(locationTimezoneStr) ?: return
        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())

        val btnPrev = activity.findViewById<ImageButton>(R.id.btnInlineLunarPrevWeek)
        val btnNext = activity.findViewById<ImageButton>(R.id.btnInlineLunarNextWeek)
        val btnToday = activity.findViewById<ImageButton>(R.id.btnInlineLunarJumpToToday)
        val btnCache = activity.findViewById<ImageButton>(R.id.btnInlineLunarCache)
        val btnFilter = activity.findViewById<ImageButton>(R.id.btnInlineLunarFilter)
        val tvWeekTitle = activity.findViewById<TextView>(R.id.tvInlineLunarWeekTitle)
        val rvWeek = activity.findViewById<RecyclerView>(R.id.rvInlineLunarWeek)

        val sundayDate = inlineLunarWeekDate.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.SUNDAY))
        val saturdayDate = sundayDate.plusDays(6)

        // MaterialDatePicker Listener respecting dynamic BoutiqueThemeEngine themes
        val showDatePicker = View.OnClickListener {
            val startMilli = inlineLunarWeekDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()

            val picker = com.google.android.material.datepicker.MaterialDatePicker.Builder.datePicker()
                .setTitleText(activity.getString(R.string.cd_select_date))
                .setSelection(startMilli)
                .build()

            picker.addOnPositiveButtonClickListener { selection ->
                val selectedDate = Instant.ofEpochMilli(selection).atZone(ZoneId.of("UTC")).toLocalDate()
                inlineLunarWeekDate = selectedDate
                isLunarFilterActive = false
                updateInlineLunarCalendarDisplay(location)
            }

            picker.show(activity.supportFragmentManager, "LUNAR_DATE_PICKER")
        }

        // Attach DatePicker Listener to Title text
        tvWeekTitle?.setOnClickListener(showDatePicker)

        // Jump To Today Button Click
        btnToday?.setOnClickListener {
            inlineLunarWeekDate = LocalDate.now(zoneId)
            isLunarFilterActive = false
            updateInlineLunarCalendarDisplay(location)
        }

        // Generate 3-Year Lunar Map Cache Trigger Button Click
        btnCache?.setOnClickListener {
            val dialog = MaterialAlertDialogBuilder(activity)
                .setTitle(activity.getString(R.string.title_generate_lunar_map))
                .setMessage(activity.getString(R.string.msg_generate_lunar_map_warning))
                .setPositiveButton(activity.getString(R.string.btn_proceed)) { dialog, _ ->
                    dialog.dismiss()
                    trigger3YearLunarMapGeneration(location)
                }
                .setNegativeButton(activity.getString(android.R.string.cancel)) { dialog, _ ->
                    dialog.dismiss()
                }
                .create()
            dialog.show()
        }

        // Special Events Filter Toggle Click
        btnFilter?.setOnClickListener {
            val cachedMap = com.weatherapp.libre.almanac.LunarCacheManager.getCached3YearMap(activity.applicationContext, location, zoneId)
            if (cachedMap != null) {
                isLunarFilterActive = !isLunarFilterActive
                updateInlineLunarCalendarDisplay(location)
            } else {
                val dialog = MaterialAlertDialogBuilder(activity)
                    .setTitle(activity.getString(R.string.title_generate_lunar_map))
                    .setMessage(activity.getString(R.string.msg_generate_lunar_map_warning))
                    .setPositiveButton(activity.getString(R.string.btn_proceed)) { dialog, _ ->
                        dialog.dismiss()
                        trigger3YearLunarMapGeneration(location)
                    }
                    .setNegativeButton(activity.getString(android.R.string.cancel)) { dialog, _ ->
                        dialog.dismiss()
                    }
                    .create()
                dialog.show()
            }
        }

        if (isLunarFilterActive) {
            tvWeekTitle?.text = activity.getString(R.string.title_special_lunar_events)
            btnPrev?.visibility = View.INVISIBLE
            btnNext?.visibility = View.INVISIBLE
            btnToday?.visibility = View.VISIBLE
            btnFilter?.setColorFilter(palette.brandPrimary)
        } else {
            val dateFmt = DateTimeFormatter.ofPattern(activity.getString(R.string.date_pattern_day), Locale.getDefault())
            val sunStr = sundayDate.format(dateFmt).uppercase(Locale.getDefault())
            val satStr = saturdayDate.format(dateFmt).uppercase(Locale.getDefault())
            tvWeekTitle?.text = activity.getString(R.string.week_of_format, sunStr, satStr, saturdayDate.year.toString())

            btnPrev?.visibility = View.VISIBLE
            btnNext?.visibility = View.VISIBLE
            btnToday?.visibility = View.VISIBLE
            btnFilter?.setColorFilter(palette.textPrimary)
        }

        btnPrev?.setOnClickListener {
            inlineLunarWeekDate = inlineLunarWeekDate.minusWeeks(1)
            updateInlineLunarCalendarDisplay(location)
        }

        btnNext?.setOnClickListener {
            inlineLunarWeekDate = inlineLunarWeekDate.plusWeeks(1)
            updateInlineLunarCalendarDisplay(location)
        }

        if (rvWeek != null) {
            if (rvWeek.layoutManager == null) {
                rvWeek.layoutManager = LinearLayoutManager(activity)
            }
            val shouldShowNextPhase = !isLunarFilterActive
            val shouldHighlightSpecialEvents = !isLunarFilterActive
            if (!::lunarCalendarAdapter.isInitialized ||
                lunarCalendarAdapter.showNextPhaseCountdown != shouldShowNextPhase ||
                lunarCalendarAdapter.highlightSpecialEvents != shouldHighlightSpecialEvents
            ) {
                lunarCalendarAdapter = com.weatherapp.libre.almanac.LunarDayAdapter(
                    showNextPhaseCountdown = shouldShowNextPhase,
                    highlightSpecialEvents = shouldHighlightSpecialEvents
                )
            }
            rvWeek.adapter = lunarCalendarAdapter
            if (lunarDaysPlace != location to zoneId) { // never the days of another place under this one's name
                lunarDaysPlace = location to zoneId
                lunarCalendarAdapter.submitData(emptyList(), locationPreferences.getSavedThemeMode(), zoneId)
            }

            val totalDebounceDelayMs = volumeScrollDelayMs() + 30L
            val showsEvents = isLunarFilterActive
            val clouds = currentHourlyCloudCoverMap

            lunarDebounceJob?.cancel()
            lunarDebounceJob = activity.lifecycleScope.launch {
                delay(totalDebounceDelayMs) // Volume scroll speed + 30ms debounce
                val days = withContext(Dispatchers.Default) {
                    if (showsEvents) {
                        com.weatherapp.libre.almanac.LunarCacheManager.getCached3YearMap(activity.applicationContext, location, zoneId)
                    } else {
                        com.weatherapp.libre.almanac.LunarCalendarManager.getWeeklyForecast(sundayDate, location, clouds, zoneId)
                    }
                }
                if (days == null) { // no list for this place: draw its week, title and arrows
                    isLunarFilterActive = false
                    updateInlineLunarCalendarDisplay(location)
                    return@launch
                }
                lunarCalendarAdapter.submitData(days, locationPreferences.getSavedThemeMode(), zoneId)
            }
        }
    }

    fun updatePalette(palette: ColorPalette) {
        darkSkyAdapter.setPalette(palette)
        nightVisAdapter.setPalette(palette)
        solunarAdapter.setPalette(palette)
        if (::lunarCalendarAdapter.isInitialized) {
            lunarCalendarAdapter.refreshTheme(locationPreferences.getSavedThemeMode())
        }
    }

    fun updateInlineGoldenHourDisplay(location: LocationItem = currentLocationItem, nowInstant: Instant = Instant.now()) {
        val zoneId = zoneNamed(locationTimezoneStr) ?: return
        currentLocationItem = location
        val dateFormatter = DateTimeFormatter.ofPattern(activity.getString(R.string.date_pattern_short_year), Locale.getDefault())
        val isToday = inlineGoldenDate.isEqual(LocalDate.now(resolveZoneId(locationTimezoneStr)))
        activity.findViewById<android.widget.TextView>(R.id.tvInlineSelectedDate)?.text = if (isToday) {
            "${activity.getString(R.string.label_today).uppercase(Locale.getDefault())} • ${inlineGoldenDate.format(dateFormatter).uppercase(Locale.getDefault())}"
        } else {
            inlineGoldenDate.format(dateFormatter).uppercase(Locale.getDefault())
        }

        val observer = buildObserver(location)
        inlineSolarPhaseAdapter.submitList(naturalLightRows(inlineGoldenDate, zoneId, observer, nowInstant))
    }

    fun promptSetSolarAlarm(item: SolarPhaseDetail, now: Instant = Instant.now()) {
        if (activity.isFinishing || activity.isDestroyed) return

        val leadMins = locationPreferences.getSolarAlarmLeadMinutes()
        val startInstant = item.startInstant

        if (startInstant == null) {
            Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_continuous_event_alarm_error), Toast.LENGTH_SHORT).show()
            return
        }

        val zoneId = resolveZoneId(locationTimezoneStr)
        val alarmInstant = AstroDisplayTime.nearestMinute(startInstant).minusSeconds(leadMins.toLong() * 60L)
        val alarmZdt = ZonedDateTime.ofInstant(alarmInstant, zoneId)
        val phaseZdt = ZonedDateTime.ofInstant(AstroDisplayTime.nearestMinute(startInstant), zoneId)

        val formatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        val alarmFormatted = alarmZdt.format(formatter)
        val phaseFormatted = phaseZdt.format(formatter)
        // The clock app reads hour and minute in the phone's zone
        val phoneZdt = ZonedDateTime.ofInstant(alarmInstant, ZoneId.systemDefault())
        val phoneFormatted = phoneZdt.format(formatter)
        var message = activity.getString(R.string.msg_set_solar_alarm, leadMins, item.getDisplayName(activity), phaseFormatted, alarmFormatted)
        if (phoneFormatted != alarmFormatted) message += "\n" + activity.getString(R.string.msg_alarm_time_on_phone, phoneFormatted)
        val notWithinADay = !alarmInstant.isAfter(now) || alarmInstant.isAfter(now.plusSeconds(86_400))
        if (notWithinADay) message += "\n" + activity.getString(R.string.msg_alarm_no_date, phoneFormatted) // the intent has no date

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(activity.getString(R.string.title_set_solar_alarm))
            .setMessage(message)
            .setPositiveButton(activity.getString(R.string.btn_set_alarm)) { dialog, _ ->
                try {
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, phoneZdt.hour)
                        putExtra(AlarmClock.EXTRA_MINUTES, phoneZdt.minute)
                        putExtra(AlarmClock.EXTRA_MESSAGE, "${item.getDisplayName(activity)} (${currentLocationItem.displayName})")
                        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    }
                    activity.startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_alarm_app_not_opened), Toast.LENGTH_SHORT).show()
                }
                dialog.dismiss()
            }
            .setNegativeButton(activity.getString(android.R.string.cancel)) { dialog, _ ->
                dialog.dismiss()
            }
            .create()
        dialog.show()
    }

    private fun stopVolumeKeyLoop() {
        isVolumeKeyHeld = false
        handler.removeCallbacks(rapidCycleRunnable)
    }

    fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((activeInlineSubTab == InlineSubTab.NATURAL_LIGHT || activeInlineSubTab == InlineSubTab.LUNAR_CALENDAR) && locationPreferences.isVolumeScrollEnabled()) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    if (!isVolumeKeyHeld) {
                        isVolumeKeyHeld = true
                        volumeKeyHoldStartTime = System.currentTimeMillis()
                        volumeKeyDirection = 1
                        if (activeInlineSubTab == InlineSubTab.NATURAL_LIGHT) {
                            inlineGoldenDate = inlineGoldenDate.plusDays(1)
                            updateInlineGoldenHourDisplay()
                        } else {
                            inlineLunarWeekDate = inlineLunarWeekDate.plusWeeks(1)
                            updateInlineLunarCalendarDisplay()
                        }

                        handler.postDelayed(rapidCycleRunnable, volumeScrollDelayMs())
                    }
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    if (!isVolumeKeyHeld) {
                        isVolumeKeyHeld = true
                        volumeKeyHoldStartTime = System.currentTimeMillis()
                        volumeKeyDirection = -1
                        if (activeInlineSubTab == InlineSubTab.NATURAL_LIGHT) {
                            inlineGoldenDate = inlineGoldenDate.minusDays(1)
                            updateInlineGoldenHourDisplay()
                        } else {
                            inlineLunarWeekDate = inlineLunarWeekDate.minusWeeks(1)
                            updateInlineLunarCalendarDisplay()
                        }

                        handler.postDelayed(rapidCycleRunnable, volumeScrollDelayMs())
                    }
                    return true
                }
            }
        }
        return false
    }

    fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            stopVolumeKeyLoop()
            return true
        }
        return false
    }

    fun cleanup() {
        listOf(calculationJob, lunarDebounceJob).forEach { it?.cancel() }
        stopVolumeKeyLoop()
        handler.removeCallbacksAndMessages(null)
    }
}
