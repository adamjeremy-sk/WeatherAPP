package com.weatherapp.libre

import com.weatherapp.theme.ColorPalette
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.databinding.DialogThemeSettingsBinding
import com.weatherapp.libre.settings.getAaaTitleColor

class ThemeManager(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val locationPreferences: LocationPreferences
) {

    var forecastAdapter: DayForecastAdapter? = null
    var metricGridAdapter: MetricGridAdapter? = null
    var inlineSolarPhaseAdapter: SolarPhaseAdapter? = null
    var hourlyForecastAdapter: HourlyForecastAdapter? = null

    companion object {
        private const val LARGEST_DAY_NAME_DP = 16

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
        binding.ivPin.setColorFilter(palette.iconOnCard)
        binding.tvLocationName.setTextColor(palette.textPrimary)
        binding.tvLocationName.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_down, 0)
        androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(binding.tvLocationName, ColorStateList.valueOf(palette.textPrimary))
        binding.tvLocationName.compoundDrawablePadding = (4 * density).toInt()
        binding.tvAttribution.setTextColor(palette.textSecondary)
        binding.tvOpenMeteoAccreditation.setTextColor(palette.textSecondary)
        binding.tvErrorMessage.setTextColor(palette.textPrimary)

        binding.cardLocationTabs.setCardBackgroundColor(palette.surfaceCard)
        binding.cardLocationTabs.strokeColor = palette.dividerColor
        binding.tabLayoutLocations.setSelectedTabIndicatorColor(palette.brandPrimary)
        binding.tabLayoutLocations.setTabTextColors(palette.textSecondary, palette.brandPrimary)

        colourCurrentWeather(binding, palette)

        binding.root.findViewById<android.widget.TextView>(R.id.tvInlineSelectedDate)?.setTextColor(palette.brandPrimary)
        binding.root.findViewById<android.widget.ImageView>(R.id.ivInlineDateIcon)?.setColorFilter(palette.iconOnCard)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlinePrevDay)?.setColorFilter(palette.textPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlineNextDay)?.setColorFilter(palette.textPrimary)

        // Astronomical utility sub-tabs theming
        binding.root.findViewById<android.widget.TextView>(R.id.tvInlineLunarWeekTitle)?.setTextColor(palette.brandPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlineLunarPrevWeek)?.setColorFilter(palette.textPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlineLunarNextWeek)?.setColorFilter(palette.textPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlineLunarJumpToToday)?.setColorFilter(palette.textPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlineLunarCache)?.setColorFilter(palette.textPrimary)
        binding.root.findViewById<android.widget.ImageButton>(R.id.btnInlineLunarFilter)?.setColorFilter(
            if ((activity as? MainActivity)?.astronomyManager?.isLunarFilterActive == true) palette.iconOnCard else palette.textPrimary
        )

        val lunarDayHeaders = listOf(
            R.id.tvLunarDaySun, R.id.tvLunarDayMon, R.id.tvLunarDayTue,
            R.id.tvLunarDayWed, R.id.tvLunarDayThu, R.id.tvLunarDayFri, R.id.tvLunarDaySat
        )
        for (headerId in lunarDayHeaders) {
            val day = binding.root.findViewById<android.widget.TextView>(headerId) ?: continue
            day.setTextColor(palette.textSecondary)
            // A seventh of the width has no room for larger letters
            day.setTextSize(TypedValue.COMPLEX_UNIT_PX, minOf(day.textSize, LARGEST_DAY_NAME_DP * density))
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
        (activity as? MainActivity)?.astronomyManager?.hourlyDisplayManager?.setPalette(palette)
        (activity as? MainActivity)?.astronomyManager?.updatePalette(palette)
        (activity as? MainActivity)?.mainSections?.setPalette(palette)

        colourTheControls(palette)
        // After them: its button has the colour of the warning
        (activity as? MainActivity)?.weatherDisplayManager?.updateAlertBanner()
    }

    private fun colourTheControls(palette: ColorPalette) {
        ControlColours(palette, palette.background).colourAll(binding.main)
        // The grounds of what is not shown at once; a warning gives its own frame a colour
        binding.layoutError.colourGround(palette.surfaceCardSecondary, palette)
        binding.root.findViewById<View>(R.id.layoutLunarCacheProgress)?.setBackgroundColor(palette.surfaceCardSecondary)
        binding.layoutAlertBanner.root.setCardBackgroundColor(palette.surfaceCard)
        binding.layoutAlertBanner.root.strokeColor = palette.dividerColor
        ControlColours(palette, palette.surfaceCardSecondary).run {
            colourAll(binding.layoutError)
            fill(binding.btnRetry)
        }
        binding.swipeRefresh.setColorSchemeColors(ControlColours(palette).accent)
        binding.swipeRefresh.setProgressBackgroundColorSchemeColor(palette.surfaceCard)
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

        dialogBinding.tvThemeSettingsDesc.setTextColor(palette.textSecondary)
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

                val titleTv = WholeWordsTextView(activity).apply {
                    text = activity.getString(info.first)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    setTextColor(palette.textPrimary)
                }

                val descTv = WholeWordsTextView(activity).apply {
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
        ControlColours(palette).colourAll(dialogBinding.root)
        // Only now do the cards exist.
        setChoicesEnabled(!isSystemDefault)

        (activity as? MainActivity)?.settingsDialogManager?.trackDialog(dialog)
        if (!activity.isFinishing && !activity.isDestroyed) {
            dialog.show()
        }
    }
}
