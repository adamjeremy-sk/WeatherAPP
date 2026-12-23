package com.weatherapp.libre

import com.weatherapp.theme.ColorPalette
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.databinding.DialogThemeSettingsBinding

class ThemeManager(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val locationPreferences: LocationPreferences,
    private val repository: WeatherRepository = WeatherRepository()
) {

    var forecastAdapter: DayForecastAdapter? = null
    var metricGridAdapter: MetricGridAdapter? = null
    var inlineSolarPhaseAdapter: SolarPhaseAdapter? = null
    var hourlyForecastAdapter: HourlyForecastAdapter? = null

    companion object {
        /** The AppCompat night mode that goes with a theme; the system theme and unknown values follow the phone. */
        fun nightModeFor(themeMode: Int): Int = when (themeMode) {
            LocationPreferences.THEME_LIGHT, LocationPreferences.THEME_CREMA,
            LocationPreferences.THEME_TERRACOTTA, LocationPreferences.THEME_FROST,
            LocationPreferences.THEME_ORANGE_GROVE, LocationPreferences.THEME_FRUTIGER_AERO ->
                AppCompatDelegate.MODE_NIGHT_NO
            LocationPreferences.THEME_DARK, LocationPreferences.THEME_CHARCOAL,
            LocationPreferences.THEME_COBALT, LocationPreferences.THEME_JADE,
            LocationPreferences.THEME_AURORA, LocationPreferences.THEME_HARDY_HERON ->
                AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
    }

    /** Whether [nightMode] gives another light or dark look than the screen has now, so that AppCompat rebuilds it. */
    private fun rebuildsScreen(nightMode: Int): Boolean {
        fun Configuration.isNight() = uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val night = when (nightMode) {
            AppCompatDelegate.MODE_NIGHT_NO -> false
            AppCompatDelegate.MODE_NIGHT_YES -> true
            // The system resources hold the phone's own setting, which no night mode of the app overrides.
            else -> Resources.getSystem().configuration.isNight()
        }
        return night != activity.resources.configuration.isNight()
    }

    fun applyTheme(themeMode: Int) {
        val palette = ColorPalette.forMode(themeMode, activity)
        applyPaletteToUI(palette)
    }

    fun applyPaletteToUI(palette: ColorPalette) {
        binding.drawerLayout.setBackgroundColor(palette.background)
        binding.main.setBackgroundColor(palette.background)
        binding.layoutStickyTabsContainer.setBackgroundColor(palette.background)

        SystemBarContrastHelper.updateSystemBarContrast(activity, palette.background)

        val density = activity.resources.displayMetrics.density

        val drawerDividers = listOf(
            binding.drawerDivider1,
            binding.drawerDivider2,
            binding.drawerDivider3
        )
        val drawerTitles = listOf(
            binding.tvSettingsTitle,
            binding.tvThemeTitle,
            binding.tvInfoTitle,
            binding.tvDonateTitle,
            binding.tvRateTitle,
            binding.tvShareTitle
        )
        val drawerSnippets = listOf(
            binding.tvSettingsSnippet,
            binding.tvThemeSnippet,
            binding.tvInfoSnippet,
            binding.tvDonateSnippet,
            binding.tvRateSnippet,
            binding.tvShareSnippet
        )

        binding.drawerScrollView.setBackgroundColor(palette.surfaceCard)
        binding.tvDrawerTitle.setTextColor(palette.textPrimary)
        for (divider in drawerDividers) divider.setBackgroundColor(palette.dividerColor)
        for (tv in drawerTitles) tv.setTextColor(palette.textPrimary)
        for (tv in drawerSnippets) tv.setTextColor(palette.textSecondary)

        binding.cardHeader.setCardBackgroundColor(palette.surfaceCard)
        binding.cardHeader.strokeColor = palette.dividerColor
        binding.cardHeader.strokeWidth = (1 * density).toInt()
        binding.btnMenu.setColorFilter(palette.textPrimary)
        binding.ivPin.setColorFilter(palette.brandPrimary)
        binding.tvLocationName.setTextColor(palette.textPrimary)
        binding.tvLocationName.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_down, 0)
        androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(binding.tvLocationName, ColorStateList.valueOf(palette.textPrimary))
        binding.tvLocationName.compoundDrawablePadding = (4 * density).toInt()
        binding.tvAttribution.setTextColor(palette.textSecondary)

        binding.cardLocationTabs.setCardBackgroundColor(palette.surfaceCard)
        binding.cardLocationTabs.strokeColor = palette.dividerColor
        binding.tabLayoutLocations.setSelectedTabIndicatorColor(palette.brandPrimary)
        binding.tabLayoutLocations.setTabTextColors(palette.textSecondary, palette.brandPrimary)

        binding.cardTodayDetails.setCardBackgroundColor(palette.surfaceCard)
        binding.cardTodayDetails.strokeColor = palette.dividerColor

        binding.tvSelectedDateHeader.setTextColor(palette.textSecondary)
        binding.tvMainCondition.setTextColor(palette.textPrimary)
        binding.tvCurrentTemp.setTextColor(palette.textPrimary)
        binding.tvFeelsLike.setTextColor(palette.textSecondary)
        binding.root.findViewById<android.widget.ImageView>(R.id.ivMainConditionIcon)?.setColorFilter(palette.brandPrimary)

        binding.root.findViewById<android.widget.TextView>(R.id.tvForecastHeaderTitle)?.setTextColor(palette.textPrimary)

        binding.root.findViewById<android.view.View>(R.id.cardHighTemp)?.backgroundTintList = ColorStateList.valueOf(palette.tempHighBg)
        binding.root.findViewById<android.view.View>(R.id.cardLowTemp)?.backgroundTintList = ColorStateList.valueOf(palette.tempLowBg)
        binding.root.findViewById<android.widget.ImageView>(R.id.ivHighTempIcon)?.setColorFilter(palette.tempHigh)
        binding.root.findViewById<android.widget.ImageView>(R.id.ivLowTempIcon)?.setColorFilter(palette.tempLow)
        binding.root.findViewById<android.widget.TextView>(R.id.tvDailyHigh)?.setTextColor(palette.tempHigh)
        binding.root.findViewById<android.widget.TextView>(R.id.tvDailyLow)?.setTextColor(palette.tempLow)

        binding.layoutHeroSection.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)

        binding.root.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnInlineMenu)?.apply {
            setTextColor(palette.brandPrimary)
            iconTint = ColorStateList.valueOf(palette.brandPrimary)
            strokeColor = ColorStateList.valueOf(palette.dividerColor)
            backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
            setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_down, 0)
            androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(this, ColorStateList.valueOf(palette.brandPrimary))
            compoundDrawablePadding = (4 * density).toInt()
        }

        binding.root.findViewById<android.widget.TextView>(R.id.tvInlineSelectedDate)?.setTextColor(palette.brandPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlinePrevDay)?.setColorFilter(palette.textPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlineNextDay)?.setColorFilter(palette.textPrimary)
        
        
        
        

        binding.root.findViewById<android.view.View>(R.id.layoutMetricWind)?.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        binding.root.findViewById<android.view.View>(R.id.layoutMetricAqi)?.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        binding.root.findViewById<android.view.View>(R.id.layoutMetricUv)?.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        binding.root.findViewById<android.view.View>(R.id.layoutMetricVisibility)?.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        binding.root.findViewById<android.view.View>(R.id.layoutMetricSunrise)?.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        binding.root.findViewById<android.view.View>(R.id.layoutMetricSunset)?.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        binding.root.findViewById<android.view.View>(R.id.layoutMetricDaylight)?.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        binding.root.findViewById<android.view.View>(R.id.layoutMetricMoon)?.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)

        binding.root.findViewById<android.widget.ImageView>(R.id.ivWindIcon)?.setColorFilter(palette.brandPrimary)
        binding.root.findViewById<android.widget.ImageView>(R.id.ivAqiIcon)?.setColorFilter(palette.brandPrimary)
        binding.root.findViewById<android.widget.ImageView>(R.id.ivUvIcon)?.setColorFilter(palette.brandPrimary)
        binding.root.findViewById<android.widget.ImageView>(R.id.ivVisIcon)?.setColorFilter(palette.brandPrimary)
        binding.root.findViewById<android.widget.ImageView>(R.id.ivSunriseIcon)?.setColorFilter(palette.brandPrimary)
        binding.root.findViewById<android.widget.ImageView>(R.id.ivSunsetIcon)?.setColorFilter(palette.brandPrimary)
        binding.root.findViewById<android.widget.ImageView>(R.id.ivDaylightIcon)?.setColorFilter(palette.brandPrimary)
        binding.root.findViewById<android.widget.ImageView>(R.id.ivMoonIcon)?.setColorFilter(palette.brandPrimary)

        binding.root.findViewById<android.widget.TextView>(R.id.tvWindSpeed)?.setTextColor(palette.textPrimary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvWindGusts)?.setTextColor(palette.textSecondary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvAqi)?.setTextColor(palette.textPrimary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvHumidity)?.setTextColor(palette.textSecondary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvUvIndex)?.setTextColor(palette.textPrimary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvVisibility)?.setTextColor(palette.textPrimary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvSunrise)?.setTextColor(palette.textPrimary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvSunset)?.setTextColor(palette.textPrimary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvSunriseAzimuth)?.setTextColor(palette.textSecondary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvSunsetAzimuth)?.setTextColor(palette.textSecondary)

        binding.root.findViewById<android.widget.TextView>(R.id.tvTotalDaylight)?.setTextColor(palette.textPrimary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvMoonPhase)?.setTextColor(palette.textPrimary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvMoonCyclePercentage)?.setTextColor(palette.textSecondary)

        // Astronomical utility sub-tabs theming
        binding.root.findViewById<android.widget.TextView>(R.id.tvDarkSkyTitle)?.setTextColor(palette.textPrimary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvNightVisTitle)?.setTextColor(palette.textPrimary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvSolunarTitle)?.setTextColor(palette.textPrimary)
        binding.root.findViewById<android.widget.TextView>(R.id.tvInlineLunarWeekTitle)?.setTextColor(palette.brandPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlineLunarPrevWeek)?.setColorFilter(palette.textPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlineLunarNextWeek)?.setColorFilter(palette.textPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlineLunarJumpToToday)?.setColorFilter(palette.textPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlineLunarCache)?.setColorFilter(palette.textPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlineLunarFilter)?.setColorFilter(
            if ((activity as? MainActivity)?.astronomyManager?.isLunarFilterActive == true) palette.brandPrimary else palette.textPrimary
        )

        val lunarDayHeaders = listOf(
            R.id.tvLunarDaySun, R.id.tvLunarDayMon, R.id.tvLunarDayTue,
            R.id.tvLunarDayWed, R.id.tvLunarDayThu, R.id.tvLunarDayFri, R.id.tvLunarDaySat
        )
        for (headerId in lunarDayHeaders) {
            binding.root.findViewById<android.widget.TextView>(headerId)?.setTextColor(palette.textSecondary)
        }
        binding.root.findViewById<android.view.View>(R.id.layoutLunarDayHeaders)?.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)

        (activity as? MainActivity)?.astronomyManager?.let {
            if (it.activeInlineSubTab == InlineSubTab.LUNAR_CALENDAR) {
                it.updateInlineLunarCalendarDisplay()
            }
        }

        binding.root.findViewById<android.widget.TextView>(R.id.tvDarkSkyEmptyState)?.apply {
            setTextColor(palette.textSecondary)
            backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        }
        binding.root.findViewById<android.widget.TextView>(R.id.tvNightVisEmptyState)?.apply {
            setTextColor(palette.textSecondary)
            backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        }
        binding.root.findViewById<android.widget.TextView>(R.id.tvSolunarEmptyState)?.apply {
            setTextColor(palette.textSecondary)
            backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        }

        metricGridAdapter?.setPalette(palette)
        forecastAdapter?.setPalette(palette)
        inlineSolarPhaseAdapter?.setPalette(palette)
        hourlyForecastAdapter?.setPalette(palette)
        (activity as? MainActivity)?.astronomyManager?.updatePalette(palette)

        (activity as? MainActivity)?.weatherDisplayManager?.updateAlertBanner()
    }

    private fun getAaaTitleColor(bgColor: Int): Int {
        val r = Color.red(bgColor) / 255.0
        val g = Color.green(bgColor) / 255.0
        val b = Color.blue(bgColor) / 255.0

        val rs = if (r <= 0.03928) r / 12.92 else Math.pow((r + 0.055) / 1.055, 2.4)
        val gs = if (g <= 0.03928) g / 12.92 else Math.pow((g + 0.055) / 1.055, 2.4)
        val bs = if (b <= 0.03928) b / 12.92 else Math.pow((b + 0.055) / 1.055, 2.4)

        val luminance = 0.2126 * rs + 0.7152 * gs + 0.0722 * bs
        return if (luminance > 0.4) Color.BLACK else Color.WHITE
    }

    fun showThemeSettingsScreen() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = android.app.Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogThemeSettingsBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val currentTheme = locationPreferences.getThemeMode()
        val palette = ColorPalette.forMode(currentTheme, activity)
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.mainThemeSettings.setBackgroundColor(palette.background)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor
        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        val isSystemDefault = (currentTheme == LocationPreferences.THEME_SYSTEM)
        dialogBinding.switchSystemDefault.isChecked = isSystemDefault

        dialogBinding.cardSystemDefaultSwitch.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardSystemDefaultSwitch.strokeColor = palette.dividerColor
        dialogBinding.tvSystemDefaultTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvSystemDefaultDesc.setTextColor(palette.textSecondary)

        fun setChoicesEnabled(enabled: Boolean) {
            dialogBinding.layoutThemeChoicesContainer.alpha = if (enabled) 1.0f else 0.4f
            for (i in 0 until dialogBinding.layoutStandardThemes.childCount) {
                dialogBinding.layoutStandardThemes.getChildAt(i).isEnabled = enabled
            }
            for (i in 0 until dialogBinding.layoutBoutiqueThemes.childCount) {
                dialogBinding.layoutBoutiqueThemes.getChildAt(i).isEnabled = enabled
            }
        }

        // The flag is for the rebuild that a night mode change causes; without one it would wait for the next app start.
        fun applyNightMode(nightMode: Int): Boolean {
            val rebuilds = rebuildsScreen(nightMode)
            locationPreferences.setPendingReopenThemeSettings(rebuilds)
            AppCompatDelegate.setDefaultNightMode(nightMode)
            return rebuilds
        }

        dialogBinding.switchSystemDefault.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                setChoicesEnabled(false)
                locationPreferences.saveThemeMode(LocationPreferences.THEME_SYSTEM)
                WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
                applyNightMode(nightModeFor(LocationPreferences.THEME_SYSTEM))
                applyTheme(LocationPreferences.THEME_SYSTEM)
            } else {
                setChoicesEnabled(true)
                val modeToSet = if (currentTheme == LocationPreferences.THEME_SYSTEM) LocationPreferences.THEME_DARK else currentTheme
                locationPreferences.saveThemeMode(modeToSet)
                WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
                applyNightMode(nightModeFor(modeToSet))
                applyTheme(modeToSet)
            }
        }

        dialogBinding.tvStandardHeader.setTextColor(palette.textPrimary)
        dialogBinding.tvBoutiqueHeader.setTextColor(palette.textPrimary)

        val lightModes = listOf(
            LocationPreferences.THEME_LIGHT to (R.string.theme_light_title to R.string.theme_light_desc),
            LocationPreferences.THEME_CREMA to (R.string.theme_crema_title to R.string.theme_crema_desc),
            LocationPreferences.THEME_FROST to (R.string.theme_frost_title to R.string.theme_frost_desc),
            LocationPreferences.THEME_FRUTIGER_AERO to (R.string.theme_frutiger_aero_title to R.string.theme_frutiger_aero_desc),
            LocationPreferences.THEME_ORANGE_GROVE to (R.string.theme_orange_grove_title to R.string.theme_orange_grove_desc),
            LocationPreferences.THEME_TERRACOTTA to (R.string.theme_terracotta_title to R.string.theme_terracotta_desc)
        )

        val darkModes = listOf(
            LocationPreferences.THEME_DARK to (R.string.theme_dark_title to R.string.theme_dark_desc),
            LocationPreferences.THEME_AURORA to (R.string.theme_aurora_title to R.string.theme_aurora_desc),
            LocationPreferences.THEME_CHARCOAL to (R.string.theme_charcoal_title to R.string.theme_charcoal_desc),
            LocationPreferences.THEME_COBALT to (R.string.theme_cobalt_title to R.string.theme_cobalt_desc),
            LocationPreferences.THEME_HARDY_HERON to (R.string.theme_hardy_heron_title to R.string.theme_hardy_heron_desc),
            LocationPreferences.THEME_JADE to (R.string.theme_jade_title to R.string.theme_jade_desc)
        )

        fun populateThemeGroup(
            container: LinearLayout,
            modes: List<Pair<Int, Pair<Int, Int>>>
        ) {
            container.removeAllViews()
            val density = activity.resources.displayMetrics.density

            for ((mode, info) in modes) {
                val card = MaterialCardView(activity).apply {
                    radius = 12 * density
                    strokeWidth = (1 * density).toInt()
                    strokeColor = palette.dividerColor
                    setCardBackgroundColor(palette.surfaceCard)
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    lp.setMargins(0, 0, 0, (12 * density).toInt())
                    layoutParams = lp
                }

                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((16 * density).toInt(), (14 * density).toInt(), (16 * density).toInt(), (14 * density).toInt())
                }

                val radioButton = RadioButton(activity).apply {
                    isChecked = (!isSystemDefault && currentTheme == mode)
                    isClickable = false
                    isFocusable = false
                }

                val textLayout = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
                    lp.setMargins((12 * density).toInt(), 0, 0, 0)
                    layoutParams = lp
                }

                val titleTv = TextView(activity).apply {
                    text = activity.getString(info.first)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    setTextColor(palette.textPrimary)
                }

                val descTv = TextView(activity).apply {
                    text = activity.getString(info.second)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(palette.textSecondary)
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    lp.setMargins(0, (2 * density).toInt(), 0, 0)
                    layoutParams = lp
                }

                textLayout.addView(titleTv)
                textLayout.addView(descTv)
                row.addView(radioButton)
                row.addView(textLayout)
                card.addView(row)

                card.setOnClickListener {
                    if (dialogBinding.switchSystemDefault.isChecked) return@setOnClickListener
                    locationPreferences.saveThemeMode(mode)
                    // Sync the AppCompat night mode so that dialogs and widgets resolve the right values-night
                    // resources at once instead of at the next app launch.
                    val rebuilds = applyNightMode(nightModeFor(mode))
                    WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
                    applyTheme(mode)
                    dialog.dismiss()
                    // After a rebuild the new screen opens the settings itself, from the flag.
                    if (!rebuilds) showThemeSettingsScreen()
                }

                container.addView(card)
            }
        }

        populateThemeGroup(dialogBinding.layoutStandardThemes, lightModes)
        populateThemeGroup(dialogBinding.layoutBoutiqueThemes, darkModes)
        // Only now do the cards exist.
        setChoicesEnabled(!isSystemDefault)

        (activity as? MainActivity)?.settingsDialogManager?.trackDialog(dialog)
        if (!activity.isFinishing && !activity.isDestroyed) {
            dialog.show()
        }
    }
}
