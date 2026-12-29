package com.weatherapp.libre

import com.weatherapp.theme.BoutiqueThemeEngine
import android.app.DatePickerDialog
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.text.format.DateFormat
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.weatherapp.libre.alerts.AlertBannerManager
import com.weatherapp.libre.alerts.AlertConsentDialog
import com.weatherapp.libre.alerts.BannerInSight
import com.weatherapp.libre.alerts.NotificationPermission
import com.weatherapp.libre.databinding.ActivityMainBinding
import java.time.LocalDate

class MainActivity : AppCompatActivity() {

    lateinit var binding: ActivityMainBinding
    private lateinit var locationPreferences: LocationPreferences
    /** A test puts one with a fake network here before onCreate. */
    internal var repository = WeatherRepository()
    /** A test puts the version of an update here before onCreate. */
    internal var versionCode = BuildConfig.VERSION_CODE

    // Decomposed Manager instances
    lateinit var themeManager: ThemeManager
    lateinit var settingsDialogManager: SettingsDialogManager
    lateinit var locationDialogManager: LocationDialogManager
    lateinit var astronomyManager: AstronomyDisplayManager
    lateinit var mainSections: MainSections
    lateinit var weatherDisplayManager: WeatherDisplayManager
    lateinit var appUpdateManager: AppUpdateManager
    lateinit var easterEggManager: EasterEggManager
    lateinit var alertBannerManager: AlertBannerManager
    private lateinit var bannerInSight: BannerInSight

    /** Has another layout for a phone on its side, which it takes only when it is opened. */
    private var datePicker: DatePickerDialog? = null

    /** The phone's clock setting with which this screen was written. */
    private var writtenWith24Hours = false

    companion object {
        const val EXTRA_REOPEN_THEME_SETTINGS = "extra_reopen_theme_settings"

        /** Back closes a menu, the drawer or a section, but not the section that the app starts with: then the app closes. */
        fun shouldInterceptBack(menuDepth: Int, drawerOpen: Boolean, subTab: InlineSubTab, startSection: InlineSubTab): Boolean =
            menuDepth > 0 || drawerOpen || (subTab != InlineSubTab.CURRENT && subTab != startSection)

        fun shouldReloadAfterTabEdit(pressedIndex: Int, activeIndex: Int): Boolean =
            pressedIndex == activeIndex
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        locationPreferences = LocationPreferences(this)
        val savedTheme = locationPreferences.getThemeMode()

        AppCompatDelegate.setDefaultNightMode(ThemeManager.nightModeFor(savedTheme))

        super.onCreate(savedInstanceState)
        writtenWith24Hours = DateFormat.is24HourFormat(this)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.drawerLayout) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.main.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )
            binding.drawerContainer.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )

            insets
        }

        val isStartSectionMoved = locationPreferences.checkAndPerformVersionMigration(versionCode)

        alertBannerManager = AlertBannerManager(this, binding, locationPreferences)

        // Initialize Managers
        themeManager = ThemeManager(this, binding, locationPreferences)
        settingsDialogManager = SettingsDialogManager(this, locationPreferences)
        locationDialogManager = LocationDialogManager(this, locationPreferences, repository, lifecycleScope)
        astronomyManager = AstronomyDisplayManager(this, binding, locationPreferences)
        weatherDisplayManager = WeatherDisplayManager(this, binding, locationPreferences, repository, astronomyManager, lifecycleScope)
        weatherDisplayManager.alertBannerManager = alertBannerManager
        appUpdateManager = AppUpdateManager(this, locationPreferences)
        easterEggManager = EasterEggManager(this, binding)

        WidgetSyncWorker.notifyWidgetsInvalidated(this)

        setupUI()
        bannerInSight = BannerInSight(this, binding, mainSections.scroller)
        alertBannerManager.onUpdated = bannerInSight::onBanner
        val isFreshLaunch = (savedInstanceState == null)
        // After that move the saved page says little: a version with the menu did not save the one of a fresh start, and
        // version 34 saved the 7 days that it had opened itself
        astronomyManager.applyInitialLaunchState(isFreshLaunch || isStartSectionMoved)
        setupDrawerNavigation()

        val backCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val menuDepth = settingsDialogManager.getMenuStackDepth()
                val drawerOpen = binding.drawerLayout.isDrawerOpen(GravityCompat.START)
                val subTab = astronomyManager.activeInlineSubTab
                if (shouldInterceptBack(menuDepth, drawerOpen, subTab, mainSections.startSection())) {
                    if (menuDepth > 0) {
                        settingsDialogManager.popTopMenu()
                    } else if (drawerOpen) {
                        binding.drawerLayout.closeDrawer(GravityCompat.START)
                    } else {
                        mainSections.close()
                    }
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, backCallback)

        locationPreferences.migrateLegacyConsentState()
        AlertConsentDialog.checkAndShowConsentPrompt(this, locationPreferences)
        val isOptedIn = locationPreferences.getAlertConsentState() == LocationPreferences.ALERT_CONSENT_OPT_IN
        if (isOptedIn) com.weatherapp.libre.alerts.workers.AlertSyncWorker.schedule(applicationContext)

        themeManager.applyTheme(savedTheme)

        if (locationPreferences.isFirstLaunch()) {
            locationPreferences.saveTabCount(3)
            locationPreferences.saveTabLocation(0, LocationPreferences.DEFAULT_EDMONTON)
            locationPreferences.saveTabLocation(1, LocationPreferences.DEFAULT_MONTREAL)
            locationPreferences.saveTabLocation(2, LocationPreferences.DEFAULT_HALIFAX)
            locationPreferences.setFirstLaunchCompleted()
        }

        setupLocationTabs()

        handleNotificationIntent(intent)
        handleWidgetIntent(intent)

        if (locationPreferences.consumePendingReopenThemeSettings() || intent.getBooleanExtra(EXTRA_REOPEN_THEME_SETTINGS, false)) {
            themeManager.showThemeSettingsScreen()
        }

        if (isFreshLaunch) appUpdateManager.onAppStart()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        NotificationPermission.onAnswer(this, permissions, grantResults)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
        handleWidgetIntent(intent)
    }

    fun handleWidgetIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        if (!intent.hasExtra(WeatherWidgetProvider.EXTRA_WIDGET_TAB_INDEX)) return false

        val tabIndex = intent.getIntExtra(WeatherWidgetProvider.EXTRA_WIDGET_TAB_INDEX, -1)
        val tabCount = locationPreferences.getTabCount()
        var handled = false
        if (tabIndex in 0 until tabCount) {
            selectTab(tabIndex)
            handled = true
        }

        val subTabName = intent.getStringExtra(WeatherWidgetProvider.EXTRA_WIDGET_SUBTAB)
        InlineSubTab.entries.firstOrNull { it.name == subTabName }?.let { subTab ->
            if (subTab == InlineSubTab.CURRENT) {
                mainSections.goToTop()
            } else {
                mainSections.openAndScroll(subTab)
            }
        }

        intent.removeExtra(WeatherWidgetProvider.EXTRA_WIDGET_TAB_INDEX)
        intent.removeExtra(WeatherWidgetProvider.EXTRA_WIDGET_SUBTAB)
        return handled
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean = super.dispatchTouchEvent(event).also { bannerInSight.onTouch(event) }

    /** A tap on the notification of a warning: its place, and the top of the page, where the banner is. */
    fun handleNotificationIntent(intent: Intent?) {
        val locationKey = intent?.getStringExtra("EXTRA_LOCATION_KEY") ?: return
        intent.removeExtra("EXTRA_LOCATION_KEY")

        val tabIndex = (0 until locationPreferences.getTabCount()).firstOrNull {
            com.weatherapp.libre.alerts.cache.GlobalAlertCache.cacheKey(locationPreferences.getTabLocation(it)).equals(locationKey, ignoreCase = true)
        }
        if (tabIndex != null) {
            locationPreferences.saveActiveTabIndex(tabIndex)
            binding.tabLayoutLocations.getTabAt(tabIndex)?.select()
        }
        settingsDialogManager.closeScreens()
        locationDialogManager.closeScreens()
        binding.drawerLayout.closeDrawer(GravityCompat.START, false)
        bannerInSight.goThere()
    }

    override fun onResume() {
        super.onResume()
        // Unlike another language, another 12/24-hour setting does not make Android build the screen again, so it is done here.
        if (DateFormat.is24HourFormat(this) != writtenWith24Hours) return recreate()
        updateStickyTabsPosition()
        weatherDisplayManager.updateAlertBanner()
        NotificationPermission.onAppInFront(this)
        themeManager.applyTheme(locationPreferences.getThemeMode())
    }

    fun updateStickyTabsPosition() {
        val isSticky = locationPreferences.isLocationTabsSticky()
        val cardTabs = binding.cardLocationTabs
        val stickyContainer = binding.layoutStickyTabsContainer
        val scrollableContainer = binding.layoutScrollableTabsContainer

        val targetParent = if (isSticky) stickyContainer else scrollableContainer

        if (cardTabs.parent != targetParent) {
            (cardTabs.parent as? ViewGroup)?.removeView(cardTabs)
            targetParent.addView(cardTabs)
        }

        stickyContainer.visibility = if (isSticky) View.VISIBLE else View.GONE
        scrollableContainer.visibility = if (isSticky) View.GONE else View.VISIBLE
    }

    /** A turn of the phone, or another size of the window: the page lays itself out anew. Android does not build it again for that (manifest). */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        mainSections.onTurnOfThePhone()
        binding.tabLayoutLocations.giveNamesRoom()
        datePicker?.dismiss()
    }

    override fun onDestroy() {
        weatherDisplayManager.cleanup()
        astronomyManager.cleanup()
        settingsDialogManager.cleanup()
        locationDialogManager.cleanup()
        binding.tabLayoutLocations.clearOnTabSelectedListeners()
        binding.tabLayoutLocations.removeAllTabs()
        super.onDestroy()
    }

    private fun setupUI() {
        binding.btnMenu.setOnClickListener {
            binding.drawerLayout.openDrawer(GravityCompat.START)
        }

        binding.layoutLocationClickable.setOnClickListener {
            val tabIndex = locationPreferences.getActiveTabIndex() // another tab can be active when the place is chosen
            locationDialogManager.showRecentLocationsDialog { selectedLoc -> updateTabCity(tabIndex, selectedLoc) }
        }

        binding.swipeRefresh.setOnRefreshListener {
            weatherDisplayManager.loadWeather(forceRefresh = true)
        }

        binding.btnRetry.setOnClickListener {
            weatherDisplayManager.loadWeather()
        }

        binding.btnDismissError.setOnClickListener {
            binding.layoutError.visibility = View.GONE
        }

        // Easter Egg Clicks
        findViewById<android.view.View>(R.id.cardHighTemp)?.setOnClickListener { easterEggManager.handleDailyHighTap() }
        findViewById<android.view.View>(R.id.cardLowTemp)?.setOnClickListener { easterEggManager.handleDailyLowTap() }
        findViewById<android.view.View>(R.id.btnDismissHighEffect)?.setOnClickListener { easterEggManager.stopShimmerEffect() }
        findViewById<android.view.View>(R.id.btnDismissLowEffect)?.setOnClickListener { easterEggManager.stopSnowEffect() }

        // Date Controls for Inline Golden Hour View
        findViewById<android.view.View>(R.id.btnInlinePrevDay)?.setOnClickListener {
            astronomyManager.inlineGoldenDate = astronomyManager.inlineGoldenDate.minusDays(1)
            astronomyManager.updateInlineGoldenHourDisplay()
        }

        findViewById<android.view.View>(R.id.btnInlineNextDay)?.setOnClickListener {
            astronomyManager.inlineGoldenDate = astronomyManager.inlineGoldenDate.plusDays(1)
            astronomyManager.updateInlineGoldenHourDisplay()
        }

        findViewById<android.view.View>(R.id.layoutInlineDateClickable)?.setOnClickListener {
            val currDate = astronomyManager.inlineGoldenDate
            val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
            val datePickerDialog = DatePickerDialog(
                ContextThemeWrapper(this, palette.datePickerTheme()),
                { _, yr, monthIdx, dayOfMonth ->
                    astronomyManager.inlineGoldenDate = LocalDate.of(yr, monthIdx + 1, dayOfMonth)
                    astronomyManager.updateInlineGoldenHourDisplay()
                },
                currDate.year,
                currDate.monthValue - 1,
                currDate.dayOfMonth
            )
            datePicker = datePickerDialog
            datePickerDialog.show()
        }

        // Adapters
        val unitSystem = locationPreferences.getUnitSystem()
        val forecastAdapter = DayForecastAdapter(unitSystem)
        val metricGridAdapter = MetricGridAdapter()
        findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.rvForecast)?.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = forecastAdapter
        }
        weatherDisplayManager.forecastAdapter = forecastAdapter
        weatherDisplayManager.metricGridAdapter = metricGridAdapter
        themeManager.forecastAdapter = forecastAdapter
        themeManager.metricGridAdapter = metricGridAdapter

        val solarAdapter = SolarPhaseAdapter { item -> astronomyManager.promptSetSolarAlarm(item) }
        findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.rvInlineSolarPhases)?.layoutManager = LinearLayoutManager(this)
        findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.rvInlineSolarPhases)?.adapter = solarAdapter
        astronomyManager.inlineSolarPhaseAdapter = solarAdapter
        themeManager.inlineSolarPhaseAdapter = solarAdapter

        astronomyManager.setupUI()
        nameWeekdays(binding.root)

        val hourlyDisplayManager = HourlyDisplayManager(this, locationPreferences)
        hourlyDisplayManager.setupRecyclerView()
        weatherDisplayManager.hourlyDisplayManager = hourlyDisplayManager
        astronomyManager.hourlyDisplayManager = hourlyDisplayManager
        mainSections = MainSections(this, binding, locationPreferences.menu) { section ->
            astronomyManager.switchInlineSubTab(section, weatherDisplayManager.currentLocation, weatherDisplayManager.locationTimezone)
        }
        astronomyManager.sections = mainSections
        val factSource = astronomyManager.run { SectionFactSource(this@MainActivity, repository, darkSkyManager, nightVisibilityManager, solunarManager) }
        weatherDisplayManager.facts = SectionFacts(lifecycleScope, factSource::keyOf, factSource::factOf, mainSections::setFact)
        themeManager.hourlyForecastAdapter = hourlyDisplayManager.hourlyAdapter

        // Pass initial palette to adapters
        val currentPalette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        forecastAdapter.setPalette(currentPalette)
        solarAdapter.setPalette(currentPalette)
        hourlyDisplayManager.setPalette(currentPalette)
    }

    fun loadTabData(position: Int) {
        val tabCount = locationPreferences.getTabCount()
        val pos = position.coerceIn(0, tabCount - 1)
        locationPreferences.saveActiveTabIndex(pos)
        weatherDisplayManager.showPlace(locationPreferences.getTabLocation(pos))
    }

    /** Shows the place of the tab. select() does nothing for a tab that is selected already, so its place is shown here. */
    private fun selectTab(index: Int) {
        val tab = binding.tabLayoutLocations.getTabAt(index)
        if (tab?.isSelected == true) loadTabData(index) else tab?.select()
    }

    fun setupLocationTabs() {
        val tabCount = locationPreferences.getTabCount()
        binding.tabLayoutLocations.clearOnTabSelectedListeners()
        binding.tabLayoutLocations.removeAllTabs()

        for (i in 0 until tabCount) {
            val loc = locationPreferences.getTabLocation(i)
            val tab = binding.tabLayoutLocations.newTab().setText(loc.name)
            binding.tabLayoutLocations.addTab(tab)
            tab.view.setOnLongClickListener {
                locationDialogManager.showRecentLocationsDialog { selectedLoc ->
                    if (i >= locationPreferences.getTabCount()) return@showRecentLocationsDialog
                    locationPreferences.saveTabLocation(i, selectedLoc)
                    tab.text = selectedLoc.name
                    binding.tabLayoutLocations.giveNamesRoom()
                    afterTabsChanged(this@MainActivity)
                    if (shouldReloadAfterTabEdit(i, locationPreferences.getActiveTabIndex())) {
                        loadTabData(i)
                    }
                }
                true
            }
        }

        binding.tabLayoutLocations.addOnTabSelectedListener(object : com.google.android.material.tabs.TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: com.google.android.material.tabs.TabLayout.Tab) {
                loadTabData(tab.position)
            }
            override fun onTabUnselected(tab: com.google.android.material.tabs.TabLayout.Tab) {}
            override fun onTabReselected(tab: com.google.android.material.tabs.TabLayout.Tab) {}
        })

        binding.tabLayoutLocations.giveNamesRoom()

        selectTab(locationPreferences.getActiveTabIndex().coerceIn(0, tabCount - 1))

        updateStickyTabsPosition()
    }

    /** Puts [location] on the tab [index] and shows it; nothing when there are fewer tabs by now. */
    private fun updateTabCity(index: Int, location: LocationItem) {
        if (index >= locationPreferences.getTabCount()) return
        locationPreferences.saveTabLocation(index, location)
        locationPreferences.saveActiveTabIndex(index)
        setupLocationTabs()
        afterTabsChanged(this)
    }

    private fun setupDrawerNavigation() {
        binding.rowTheme.setOnClickListener {
            themeManager.showThemeSettingsScreen()
        }
        binding.rowSettings.setOnClickListener {
            settingsDialogManager.showSystemSettingsScreen(weatherDisplayManager)
        }
        binding.rowInfo.setOnClickListener {
            settingsDialogManager.showInfoSettingsScreen()
        }
        binding.rowDonate.setOnClickListener {
            settingsDialogManager.showDonateSettingsScreen()
        }
        binding.rowRate.setOnClickListener {
            binding.drawerLayout.closeDrawer(GravityCompat.START)
            openUrl("https://play.google.com/store/apps/details?id=$packageName")
        }
        binding.rowShare.setOnClickListener {
            binding.drawerLayout.closeDrawer(GravityCompat.START)
            settingsDialogManager.shareProject()
        }
    }

    private fun openUrl(url: String) {
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(applicationContext, getString(R.string.toast_could_not_open_link), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (astronomyManager.onKeyDown(keyCode, event)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (astronomyManager.onKeyUp(keyCode, event)) return true
        return super.onKeyUp(keyCode, event)
    }
}
