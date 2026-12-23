package com.weatherapp.libre

import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import com.weatherapp.libre.BuildConfig
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.util.TypedValue
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import android.view.KeyEvent
import androidx.core.view.GravityCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.databinding.DialogAboutSettingsBinding
import com.weatherapp.libre.databinding.DialogAlertsSettingsBinding
import com.weatherapp.libre.databinding.DialogBehaviourScreenBinding
import com.weatherapp.libre.databinding.DialogInfoScreenBinding
import com.weatherapp.libre.databinding.DialogLicensesSettingsBinding
import com.weatherapp.libre.databinding.DialogMenuOrganizationScreenBinding
import com.weatherapp.libre.databinding.DialogModelsSettingsBinding
import com.weatherapp.libre.databinding.DialogPrivacySettingsBinding
import com.weatherapp.libre.databinding.DialogSystemScreenBinding
import com.weatherapp.libre.databinding.DialogTabsSettingsBinding
import com.weatherapp.libre.pages.InfoPageScreen
import com.weatherapp.libre.settings.AlertLogScreen
import com.weatherapp.libre.settings.CacheInspectorScreen
import com.weatherapp.libre.settings.CacheSettingsScreen
import com.weatherapp.libre.settings.getAaaTitleColor
import kotlinx.coroutines.launch

class SettingsDialogManager(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val locationPreferences: LocationPreferences
) {

    private val menuStack = mutableListOf<Dialog>()
    private var wasPopped = false

    private val cacheInspectorScreen = CacheInspectorScreen(activity, locationPreferences, ::trackDialog)
    private val alertLogScreen = AlertLogScreen(activity, locationPreferences, ::trackDialog)
    private val cacheSettingsScreen =
        CacheSettingsScreen(activity, locationPreferences, ::trackDialog, cacheInspectorScreen, alertLogScreen)

    fun trackDialog(dialog: Dialog) {
        SystemBarContrastHelper.applyDialogEdgeToEdge(dialog)
        menuStack.add(dialog)
        dialog.setOnDismissListener {
            menuStack.remove(dialog)
            if (menuStack.isEmpty() && wasPopped) {
                openDrawer()
            }
        }
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) {
                    popTopMenu()
                }
                true
            } else {
                false
            }
        }
    }

    fun popTopMenu() {
        if (menuStack.isNotEmpty()) {
            wasPopped = true
            menuStack.last().dismiss()
            wasPopped = false
        }
    }

    fun getMenuStackDepth() = menuStack.size

    fun cleanup() {
        menuStack.toList().forEach { dialog ->
            if (dialog.isShowing) {
                try {
                    dialog.dismiss()
                } catch (e: Exception) {
                    // Window may already be detached
                }
            }
        }
        menuStack.clear()
    }

    fun openDrawer() {
        (activity as? MainActivity)?.binding?.drawerLayout?.openDrawer(GravityCompat.START)
    }

    fun showLocationTabsSettingsScreen() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogTabsSettingsBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.cardStickyTabsSwitch.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardStickyTabsSwitch.strokeColor = palette.dividerColor
        dialogBinding.tvStickyTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvStickyDesc.setTextColor(palette.textSecondary)
        dialogBinding.tvTabsCountHeader.setTextColor(palette.textPrimary)

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        val isSticky = locationPreferences.isLocationTabsSticky()
        dialogBinding.switchStickyTabs.isChecked = isSticky
        dialogBinding.switchStickyTabs.setOnCheckedChangeListener { _, checked ->
            locationPreferences.saveLocationTabsSticky(checked)
            if (activity is MainActivity) {
                activity.updateStickyTabsPosition()
            }
            val msg = if (checked) activity.getString(R.string.toast_sticky_tabs_pinned) else activity.getString(R.string.toast_sticky_tabs_scroll)
            Toast.makeText(activity.applicationContext, msg, Toast.LENGTH_SHORT).show()
        }

        val currentCount = locationPreferences.getTabCount()
        dialogBinding.rgTabOptions.removeAllViews()

        val density = activity.resources.displayMetrics.density
        val tabOptions = listOf(
            1 to (activity.getString(R.string.option_1_tab_title) to activity.getString(R.string.option_1_tab_desc)),
            2 to (activity.getString(R.string.option_2_tabs_title) to activity.getString(R.string.option_2_tabs_desc)),
            3 to (activity.getString(R.string.option_3_tabs_title) to activity.getString(R.string.option_3_tabs_desc)),
            4 to (activity.getString(R.string.option_4_tabs_title) to activity.getString(R.string.option_4_tabs_desc))
        )

        for ((count, info) in tabOptions) {
            val card = MaterialCardView(activity).apply {
                radius = 12 * density
                strokeWidth = (1 * density).toInt()
                strokeColor = palette.dividerColor
                setCardBackgroundColor(palette.surfaceCard)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.setMargins(0, 0, 0, (10 * density).toInt())
                layoutParams = lp
            }

            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((16 * density).toInt(), (14 * density).toInt(), (16 * density).toInt(), (14 * density).toInt())
            }

            val rb = RadioButton(activity).apply {
                isChecked = (currentCount == count)
                isClickable = false
                isFocusable = false
            }

            val col = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
                lp.setMargins((12 * density).toInt(), 0, 0, 0)
                layoutParams = lp
            }

            val titleTv = TextView(activity).apply {
                text = info.first
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(palette.textPrimary)
            }

            val descTv = TextView(activity).apply {
                text = info.second
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(palette.textSecondary)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.setMargins(0, (2 * density).toInt(), 0, 0)
                layoutParams = lp
            }

            col.addView(titleTv)
            col.addView(descTv)
            row.addView(rb)
            row.addView(col)
            card.addView(row)

            card.setOnClickListener {
                locationPreferences.saveTabCount(count)
                afterTabsChanged(activity.applicationContext)
                if (activity is MainActivity) {
                    activity.setupLocationTabs()
                }
                Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_tab_count_updated, count), Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                showLocationTabsSettingsScreen()
            }

            dialogBinding.rgTabOptions.addView(card)
        }

        trackDialog(dialog)
        if (!activity.isFinishing && !activity.isDestroyed) {
            dialog.show()
        }
    }

    fun showModelsSettingsScreen(weatherDisplayManager: WeatherDisplayManager) {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogModelsSettingsBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val density = activity.resources.displayMetrics.density
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        dialogBinding.tvWesternHeader.setTextColor(palette.textPrimary)
        dialogBinding.tvChineseHeader.setTextColor(palette.textPrimary)
        dialogBinding.tvAutoChinaHeader.setTextColor(palette.textPrimary)
        dialogBinding.tvAutoChinaTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvAutoChinaDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardAutoChina.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardAutoChina.strokeColor = palette.dividerColor

        val currentModel = locationPreferences.getSavedForecastModel()

        // Populate Western Models
        dialogBinding.rgWesternModels.removeAllViews()
        val westernModels = ForecastModel.entries.filter { it.isWestern }
        for (model in westernModels) {
            val card = MaterialCardView(activity).apply {
                radius = 12 * density
                strokeWidth = (1 * density).toInt()
                strokeColor = palette.dividerColor
                setCardBackgroundColor(palette.surfaceCard)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.setMargins(0, 0, 0, (10 * density).toInt())
                layoutParams = lp
            }

            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((16 * density).toInt(), (14 * density).toInt(), (16 * density).toInt(), (14 * density).toInt())
            }

            val rb = RadioButton(activity).apply {
                isChecked = (currentModel == model)
                isClickable = false
                isFocusable = false
            }

            val col = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
                lp.setMargins((12 * density).toInt(), 0, 0, 0)
                layoutParams = lp
            }

            val titleTv = TextView(activity).apply {
                text = model.getDisplayName(activity)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(palette.textPrimary)
            }

            val descTv = TextView(activity).apply {
                text = model.getDescription(activity)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(palette.textSecondary)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.setMargins(0, (2 * density).toInt(), 0, 0)
                layoutParams = lp
            }

            col.addView(titleTv)
            col.addView(descTv)
            row.addView(rb)
            row.addView(col)
            card.addView(row)

            card.setOnClickListener {
                locationPreferences.saveForecastModel(model)
                weatherDisplayManager.loadWeather(forceRefresh = true)
                Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_model_set, model.getDisplayName(activity)), Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                showModelsSettingsScreen(weatherDisplayManager)
            }

            dialogBinding.rgWesternModels.addView(card)
        }

        // Populate Chinese Models
        dialogBinding.rgChineseModels.removeAllViews()
        val chineseModels = ForecastModel.entries.filter { !it.isWestern }
        for (model in chineseModels) {
            val card = MaterialCardView(activity).apply {
                radius = 12 * density
                strokeWidth = (1 * density).toInt()
                strokeColor = palette.dividerColor
                setCardBackgroundColor(palette.surfaceCard)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.setMargins(0, 0, 0, (10 * density).toInt())
                layoutParams = lp
            }

            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((16 * density).toInt(), (14 * density).toInt(), (16 * density).toInt(), (14 * density).toInt())
            }

            val rb = RadioButton(activity).apply {
                isChecked = (currentModel == model)
                isClickable = false
                isFocusable = false
            }

            val col = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
                lp.setMargins((12 * density).toInt(), 0, 0, 0)
                layoutParams = lp
            }

            val titleTv = TextView(activity).apply {
                text = model.getDisplayName(activity)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(palette.textPrimary)
            }

            val descTv = TextView(activity).apply {
                text = model.getDescription(activity)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(palette.textSecondary)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.setMargins(0, (2 * density).toInt(), 0, 0)
                layoutParams = lp
            }

            col.addView(titleTv)
            col.addView(descTv)
            row.addView(rb)
            row.addView(col)
            card.addView(row)

            card.setOnClickListener {
                locationPreferences.saveForecastModel(model)
                weatherDisplayManager.loadWeather(forceRefresh = true)
                Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_model_set, model.getDisplayName(activity)), Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                showModelsSettingsScreen(weatherDisplayManager)
            }

            dialogBinding.rgChineseModels.addView(card)
        }

        val isAutoChina = locationPreferences.isAutoCmaChinaEnabled()
        dialogBinding.switchAutoChina.isChecked = isAutoChina
        dialogBinding.switchAutoChina.setOnCheckedChangeListener { _, checked ->
            locationPreferences.saveAutoCmaChinaEnabled(checked)
            weatherDisplayManager.loadWeather(forceRefresh = true)
        }

        trackDialog(dialog)
        if (!activity.isFinishing && !activity.isDestroyed) {
            dialog.show()
        }
    }

    fun showWeatherAlertsSettingsScreen() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogAlertsSettingsBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        dialogBinding.tvHeaderTitle.setTextColor(headerTitleColor)
        dialogBinding.tvAlertsHeaderDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardAlertsSwitch.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardAlertsSwitch.strokeColor = palette.dividerColor
        dialogBinding.tvAlertsSwitchTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvAlertsSwitchDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardSolarLeadTime.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardSolarLeadTime.strokeColor = palette.dividerColor
        dialogBinding.tvSolarLeadTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvSolarLeadDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardLunarLeadTime.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardLunarLeadTime.strokeColor = palette.dividerColor
        dialogBinding.tvLunarLeadTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvLunarLeadDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardTestAlert.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardTestAlert.strokeColor = palette.dividerColor
        dialogBinding.tvTestAlertTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvTestAlertDesc.setTextColor(palette.textSecondary)

        dialogBinding.etSolarLeadMins.setTextColor(palette.textPrimary)
        dialogBinding.etSolarLeadMins.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)

        dialogBinding.etLunarLeadMins.setTextColor(palette.textPrimary)
        dialogBinding.etLunarLeadMins.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        dialogBinding.etLunarLeadMins.setText(locationPreferences.getLunarReminderLeadTimeMinutes().toString())

        dialogBinding.etLunarLeadMins.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val mins = s?.toString()?.toIntOrNull()
                if (mins != null && mins >= 0) {
                    locationPreferences.saveLunarReminderLeadTimeMinutes(mins)
                }
            }
        })

        if (BuildConfig.DEBUG) {
            // Test notification system harness
            dialogBinding.cardTestAlert.alpha = 1.0f
            dialogBinding.cardTestAlert.isEnabled = true
            dialogBinding.btnSendTestAlert.isEnabled = true
            dialogBinding.btnSendTestAlert.text = activity.getString(R.string.btn_send_test_alert)
            dialogBinding.btnSendTestAlert.setOnClickListener { v ->
                val popup = PopupMenu(activity, v)
                val ecccFixtures = com.weatherapp.libre.alerts.GlobalAlertTestHarness.EcccTestFixture.entries
                val globalFixtures = com.weatherapp.libre.alerts.GlobalAlertTestHarness.GlobalTestFixture.entries

                for (i in ecccFixtures.indices) {
                    popup.menu.add(0, i, i, ecccFixtures[i].displayName)
                }
                val dividerItem = popup.menu.add(1, 999, 999, "──────────────")
                dividerItem.isEnabled = false

                for (i in globalFixtures.indices) {
                    val itemId = ecccFixtures.size + i
                    popup.menu.add(1, itemId, itemId, globalFixtures[i].displayName)
                }

                popup.setOnMenuItemClickListener { menuItem ->
                    val itemId = menuItem.itemId
                    val currentLoc = if (activity is MainActivity) activity.weatherDisplayManager.currentLocation else locationPreferences.getSavedLocation()
                    val tz = if (activity is MainActivity) activity.weatherDisplayManager.locationTimezone else null

                    val savedTabs = (0 until locationPreferences.getTabCount()).map { locationPreferences.getTabLocation(it) }

                    if (itemId < ecccFixtures.size) {
                        val selectedFixture = ecccFixtures[itemId]
                        locationPreferences.clearPersistentCache()

                        val eligibleEcccTabs = savedTabs.filter { tab ->
                            tab.countryCode.equals("CA", ignoreCase = true) || tab.country.equals("Canada", ignoreCase = true)
                        }

                        activity.lifecycleScope.launch {
                            val injectedList = com.weatherapp.libre.alerts.GlobalAlertTestHarness.injectEcccTestFixture(
                                context = activity.applicationContext,
                                fixture = selectedFixture,
                                locations = eligibleEcccTabs,
                                timezoneStr = tz
                            )

                            if (injectedList.isNotEmpty()) {
                                if (activity is MainActivity) {
                                    activity.alertBannerManager.updateAlertBanner(currentLoc)
                                }
                                Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_test_alert_injected, selectedFixture.displayName), Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_test_alert_failed, selectedFixture.displayName), Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else if (itemId >= ecccFixtures.size && itemId < ecccFixtures.size + globalFixtures.size) {
                        val globalIdx = itemId - ecccFixtures.size
                        val selectedFixture = globalFixtures[globalIdx]
                        locationPreferences.clearPersistentCache()

                        val eligibleGlobalTabs = savedTabs.filter { tab ->
                            val countryCode = tab.countryCode?.uppercase(Locale.US) ?: ""
                            com.weatherapp.libre.alerts.routing.AlertProviderRouter.METEOALARM_COUNTRY_CODES.contains(countryCode)
                        }

                        activity.lifecycleScope.launch {
                            val injectedList = com.weatherapp.libre.alerts.GlobalAlertTestHarness.injectGlobalTestFixture(
                                context = activity.applicationContext,
                                fixture = selectedFixture,
                                locations = eligibleGlobalTabs,
                                timezoneStr = tz
                            )

                            if (injectedList.isNotEmpty()) {
                                if (activity is MainActivity) {
                                    activity.alertBannerManager.updateAlertBanner(currentLoc)
                                }
                                Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_test_alert_injected, selectedFixture.displayName), Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_test_alert_failed, selectedFixture.displayName), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    true
                }
                popup.show()
            }
        } else {
            dialogBinding.cardTestAlert.visibility = View.GONE
        }

        val thumbStates = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val thumbColors = intArrayOf(palette.brandPrimary, palette.dividerColor)
        dialogBinding.switchAlerts.thumbTintList = ColorStateList(thumbStates, thumbColors)

        val trackStates = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val trackColors = intArrayOf(
            ColorUtils.setAlphaComponent(palette.brandPrimary, 128),
            ColorUtils.setAlphaComponent(palette.dividerColor, 128)
        )
        dialogBinding.switchAlerts.trackTintList = ColorStateList(trackStates, trackColors)

        var isBindingSwitchState = true
        val isAlertsOn = locationPreferences.getAlertConsentState() == LocationPreferences.ALERT_CONSENT_OPT_IN
        dialogBinding.switchAlerts.isChecked = isAlertsOn
        isBindingSwitchState = false

        dialogBinding.switchAlerts.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingSwitchState) return@setOnCheckedChangeListener

            if (isChecked) {
                locationPreferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
                AlertNotificationHelper.createNotificationChannels(activity)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (ContextCompat.checkSelfPermission(activity, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        activity.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
                    }
                }
                com.weatherapp.libre.alerts.workers.AlertSyncWorker.schedule(activity.applicationContext)
            } else {
                locationPreferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
                com.weatherapp.libre.alerts.workers.AlertSyncWorker.cancel(activity.applicationContext)
            }
        }

        dialogBinding.etSolarLeadMins.setText(locationPreferences.getSolarAlarmLeadMinutes().toString())

        trackDialog(dialog)
        if (!activity.isFinishing && !activity.isDestroyed) {
            dialog.show()
        }
    }

    fun showCacheSettingsScreen() = cacheSettingsScreen.show()

    fun showCachedDataInspectorScreen() = cacheInspectorScreen.show()

    fun showAlertLogScreen() = alertLogScreen.show()

    private fun showInfoPage(title: String, assetName: String) {
        if (activity.isFinishing || activity.isDestroyed) return

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val dialog = InfoPageScreen(activity, palette).createDialog(title, assetName)
        trackDialog(dialog)
        dialog.show()
    }

    fun showLicensesSettingsScreen() {
        showInfoPage(activity.getString(R.string.title_licenses_sources), "licenses.md")
    }

    fun showPrivacySettingsScreen() {
        showInfoPage(activity.getString(R.string.title_privacy_policy), "privacypolicy.md")
    }

    fun showAboutSettingsScreen() {
        showInfoPage(activity.getString(R.string.about_page_title, BuildConfig.VERSION_NAME), "about.md")
    }

    fun showDonateSettingsScreen() {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UrlConfig.URL_KOFI)))
        } catch (e: Exception) {
            Toast.makeText(activity, activity.getString(R.string.toast_could_not_open_browser), Toast.LENGTH_SHORT).show()
        }
    }

    fun showRoadmapSettingsScreen() {
        showInfoPage(activity.getString(R.string.title_roadmap), "roadmap.md")
    }

    fun showChangelogSettingsScreen() {
        showInfoPage(activity.getString(R.string.title_changelog), "changelog.md")
    }

    fun showUserManualSettingsScreen() {
        showInfoPage(activity.getString(R.string.title_user_manual), "usermanual.md")
    }

    fun showLunarAlmanacSettingsScreen() {
        showInfoPage(activity.getString(R.string.title_lunar_almanac), "almanac.md")
    }

    fun showDefaultLocationSettingsScreen(locationDialogManager: LocationDialogManager) {
        locationDialogManager.showRecentLocationsDialog(isSettingDefaultLocation = true) {
            Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_default_location_updated), Toast.LENGTH_SHORT).show()
        }
    }

    fun showSystemSettingsScreen(weatherDisplayManager: WeatherDisplayManager, locationDialogManager: LocationDialogManager) {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogSystemScreenBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        dialogBinding.tvHeaderTitle.setTextColor(headerTitleColor)
        dialogBinding.tvHeaderDesc.setTextColor(palette.textSecondary)

        val cards = listOf(
            dialogBinding.cardBehaviour to (dialogBinding.tvBehaviourTitle to dialogBinding.tvBehaviourDesc),
            dialogBinding.cardDataCache to (dialogBinding.tvDataCacheTitle to dialogBinding.tvDataCacheDesc),
            dialogBinding.cardLocationTabs to (dialogBinding.tvLocationTabsTitle to dialogBinding.tvLocationTabsDesc),
            dialogBinding.cardOrganizeMenu to (dialogBinding.tvOrganizeMenuTitle to dialogBinding.tvOrganizeMenuDesc),
            dialogBinding.cardNotifications to (dialogBinding.tvNotificationsTitle to dialogBinding.tvNotificationsDesc),
            dialogBinding.cardWeatherModels to (dialogBinding.tvWeatherModelsTitle to dialogBinding.tvWeatherModelsDesc),
            dialogBinding.cardWidgets to (dialogBinding.tvWidgetsTitle to dialogBinding.tvWidgetsDesc)
        )

        for ((card, textPair) in cards) {
            card.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
            card.strokeColor = palette.dividerColor
            textPair.first.setTextColor(palette.textPrimary)
            textPair.second.setTextColor(palette.textSecondary)
        }

        dialogBinding.cardBehaviour.setOnClickListener { showBehaviourSettingsScreen() }
        dialogBinding.cardOrganizeMenu.setOnClickListener { showMenuOrganizationScreen() }
        dialogBinding.cardDataCache.setOnClickListener { showCacheSettingsScreen() }
        dialogBinding.cardLocationTabs.setOnClickListener { showLocationTabsSettingsScreen() }
        dialogBinding.cardNotifications.setOnClickListener { showWeatherAlertsSettingsScreen() }
        dialogBinding.cardWeatherModels.setOnClickListener { showModelsSettingsScreen(weatherDisplayManager) }
        dialogBinding.cardWidgets.setOnClickListener { showWidgetsSettingsScreen() }

        trackDialog(dialog)
        dialog.show()
    }

    fun showWidgetsSettingsScreen() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = com.weatherapp.libre.databinding.DialogWidgetsSettingsBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.tvWidgetThemeTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvWidgetThemeSystemTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvWidgetThemeFollowTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvWidgetThemeCustomTitle.setTextColor(palette.textPrimary)

        dialogBinding.cardWidgetThemeSystem.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardWidgetThemeSystem.strokeColor = palette.dividerColor
        dialogBinding.cardWidgetThemeFollow.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardWidgetThemeFollow.strokeColor = palette.dividerColor
        dialogBinding.cardWidgetThemeCustom.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardWidgetThemeCustom.strokeColor = palette.dividerColor
        dialogBinding.cardWidgetOpacity.strokeColor = palette.dividerColor

        dialogBinding.radioWidgetThemeSystem.buttonTintList = ColorStateList.valueOf(palette.primary)
        dialogBinding.radioWidgetThemeFollow.buttonTintList = ColorStateList.valueOf(palette.primary)
        dialogBinding.radioWidgetThemeCustom.buttonTintList = ColorStateList.valueOf(palette.primary)

        dialogBinding.tvWidgetThemeSystemDesc.setTextColor(palette.textSecondary)
        dialogBinding.tvWidgetThemeFollowDesc.setTextColor(palette.textSecondary)
        dialogBinding.tvWidgetThemeCustomDesc.setTextColor(palette.textSecondary)
        dialogBinding.ivWidgetThemeChevron.setColorFilter(palette.textSecondary)

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        val widgetPrefs = WidgetPreferences(activity)

        val themeModeNames = mapOf(
            LocationPreferences.THEME_LIGHT to R.string.theme_light_title,
            LocationPreferences.THEME_DARK to R.string.theme_dark_title,
            LocationPreferences.THEME_CREMA to R.string.theme_crema_title,
            LocationPreferences.THEME_CHARCOAL to R.string.theme_charcoal_title,
            LocationPreferences.THEME_COBALT to R.string.theme_cobalt_title,
            LocationPreferences.THEME_JADE to R.string.theme_jade_title,
            LocationPreferences.THEME_AURORA to R.string.theme_aurora_title,
            LocationPreferences.THEME_TERRACOTTA to R.string.theme_terracotta_title,
            LocationPreferences.THEME_FROST to R.string.theme_frost_title,
            LocationPreferences.THEME_ORANGE_GROVE to R.string.theme_orange_grove_title,
            LocationPreferences.THEME_FRUTIGER_AERO to R.string.theme_frutiger_aero_title,
            LocationPreferences.THEME_HARDY_HERON to R.string.theme_hardy_heron_title
        )

        fun resolveWidgetPalette(): ColorPalette {
            return when (widgetPrefs.getWidgetThemeSource()) {
                WidgetPreferences.WIDGET_THEME_SOURCE_FOLLOW -> {
                    val savedMode = locationPreferences.getSavedThemeMode()
                    val effectiveMode = locationPreferences.resolveEffectiveTheme(savedMode, activity)
                    BoutiqueThemeEngine.getThemePalette(effectiveMode)
                }
                WidgetPreferences.WIDGET_THEME_SOURCE_CUSTOM -> {
                    val customMode = widgetPrefs.getWidgetCustomThemeMode()
                    val modeToUse = if (customMode == WidgetPreferences.WIDGET_THEME_UNSET) {
                        locationPreferences.getSavedThemeMode()
                    } else {
                        customMode
                    }
                    val effectiveMode = locationPreferences.resolveEffectiveTheme(modeToUse, activity)
                    BoutiqueThemeEngine.getThemePalette(effectiveMode)
                }
                else -> {
                    ColorPalette(
                        primary = Color.parseColor("#0284C7"),
                        surfaceCard = Color.parseColor("#1E293B"),
                        surfaceCardSecondary = Color.parseColor("#334155"),
                        backgroundLight = Color.parseColor("#1E293B"),
                        textPrimary = Color.parseColor("#FFFFFF"),
                        textSecondary = Color.parseColor("#94A3B8"),
                        tempHigh = Color.parseColor("#DC2626"),
                        tempHighBg = Color.parseColor("#FEE2E2"),
                        tempLow = Color.parseColor("#0284C7"),
                        tempLowBg = Color.parseColor("#E0F2FE"),
                        goldenHourPrimary = Color.parseColor("#D97706"),
                        blueHourPrimary = Color.parseColor("#4F46E5"),
                        dividerColor = Color.parseColor("#CBD5E1")
                    )
                }
            }
        }

        fun refreshOpacityPreview(opacityPercent: Int = dialogBinding.sliderWidgetOpacity.value.toInt()) {
            val alpha = ((opacityPercent.coerceIn(1, 100) * 255) / 100).coerceIn(0, 255)
            val palette = resolveWidgetPalette()
            val previewColor = (palette.surfaceCard and 0x00FFFFFF) or (alpha shl 24)
            dialogBinding.layoutOpacityPreview.backgroundTintMode = android.graphics.PorterDuff.Mode.SRC_IN
            dialogBinding.layoutOpacityPreview.backgroundTintList = ColorStateList.valueOf(previewColor)

            dialogBinding.tvWidgetOpacityTitle.setTextColor(palette.textPrimary)
            dialogBinding.tvWidgetOpacityDesc.setTextColor(palette.textSecondary)
            dialogBinding.tvWidgetOpacityValue.setTextColor(palette.textPrimary)

            dialogBinding.sliderWidgetOpacity.thumbTintList = ColorStateList.valueOf(palette.textPrimary)
            dialogBinding.sliderWidgetOpacity.trackActiveTintList = ColorStateList.valueOf(palette.textPrimary)
            dialogBinding.sliderWidgetOpacity.trackInactiveTintList = ColorStateList.valueOf((palette.textPrimary and 0x00FFFFFF) or (0x66 shl 24))
        }

        fun refreshThemeCells() {
            val source = widgetPrefs.getWidgetThemeSource()
            dialogBinding.radioWidgetThemeSystem.isChecked = (source == WidgetPreferences.WIDGET_THEME_SOURCE_SYSTEM)
            dialogBinding.radioWidgetThemeFollow.isChecked = (source == WidgetPreferences.WIDGET_THEME_SOURCE_FOLLOW)
            dialogBinding.radioWidgetThemeCustom.isChecked = (source == WidgetPreferences.WIDGET_THEME_SOURCE_CUSTOM)

            val customMode = widgetPrefs.getWidgetCustomThemeMode()
            if (customMode == WidgetPreferences.WIDGET_THEME_UNSET) {
                dialogBinding.tvWidgetThemeCustomDesc.text = activity.getString(R.string.widget_theme_not_set)
            } else {
                val themeResId = themeModeNames[customMode] ?: R.string.theme_dark_title
                val themeName = activity.getString(themeResId)
                dialogBinding.tvWidgetThemeCustomDesc.text = activity.getString(R.string.widget_theme_currently, themeName)
            }

            refreshOpacityPreview()
        }

        refreshThemeCells()

        dialogBinding.cardWidgetThemeSystem.setOnClickListener {
            widgetPrefs.saveWidgetThemeSource(WidgetPreferences.WIDGET_THEME_SOURCE_SYSTEM)
            refreshThemeCells()
            WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
            WidgetSyncWorker.enqueueImmediate(activity)
        }

        dialogBinding.cardWidgetThemeFollow.setOnClickListener {
            widgetPrefs.saveWidgetThemeSource(WidgetPreferences.WIDGET_THEME_SOURCE_FOLLOW)
            refreshThemeCells()
            WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
            WidgetSyncWorker.enqueueImmediate(activity)
        }

        dialogBinding.cardWidgetThemeCustom.setOnClickListener {
            widgetPrefs.saveWidgetThemeSource(WidgetPreferences.WIDGET_THEME_SOURCE_CUSTOM)
            refreshThemeCells()
            WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
            WidgetSyncWorker.enqueueImmediate(activity)
            showWidgetCustomThemePickerScreen(widgetPrefs) {
                refreshThemeCells()
                WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
                WidgetSyncWorker.enqueueImmediate(activity)
            }
        }

        val darkModesList = listOf(
            LocationPreferences.THEME_DARK,
            LocationPreferences.THEME_AURORA,
            LocationPreferences.THEME_CHARCOAL,
            LocationPreferences.THEME_COBALT,
            LocationPreferences.THEME_HARDY_HERON,
            LocationPreferences.THEME_JADE
        )
        val savedThemeMode = locationPreferences.getSavedThemeMode()
        val isDarkTheme = if (savedThemeMode == LocationPreferences.THEME_SYSTEM) {
            (activity.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        } else {
            savedThemeMode in darkModesList
        }

        val opacityCardBgColor = if (isDarkTheme) Color.WHITE else Color.parseColor("#1E293B")
        dialogBinding.cardWidgetOpacity.setCardBackgroundColor(ColorStateList.valueOf(opacityCardBgColor))

        val currentOpacity = widgetPrefs.getWidgetOpacity()
        dialogBinding.sliderWidgetOpacity.value = currentOpacity.toFloat()
        dialogBinding.tvWidgetOpacityValue.text = activity.getString(R.string.widget_opacity_format, currentOpacity)
        refreshOpacityPreview(currentOpacity)

        dialogBinding.sliderWidgetOpacity.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                val opacity = value.toInt().coerceIn(1, 100)
                dialogBinding.tvWidgetOpacityValue.text = activity.getString(R.string.widget_opacity_format, opacity)
                refreshOpacityPreview(opacity)
            }
        }

        dialogBinding.sliderWidgetOpacity.addOnSliderTouchListener(object : com.google.android.material.slider.Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: com.google.android.material.slider.Slider) {}

            override fun onStopTrackingTouch(slider: com.google.android.material.slider.Slider) {
                val opacity = slider.value.toInt().coerceIn(1, 100)
                refreshOpacityPreview(opacity)
                widgetPrefs.saveWidgetOpacity(opacity)
                WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
                WidgetSyncWorker.enqueueImmediate(activity)
            }
        })

        trackDialog(dialog)
        dialog.show()
    }

    fun showWidgetCustomThemePickerScreen(widgetPrefs: WidgetPreferences, onThemeSelected: () -> Unit) {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = com.weatherapp.libre.databinding.DialogWidgetThemePickerBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        dialogBinding.tvHeaderTitle.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.tvLightThemesHeader.setTextColor(palette.textPrimary)
        dialogBinding.tvDarkThemesHeader.setTextColor(palette.textPrimary)

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        val currentCustomMode = widgetPrefs.getWidgetCustomThemeMode()

        val lightModes = listOf(
            LocationPreferences.THEME_LIGHT to (R.string.theme_light_title to R.string.theme_light_desc),
            LocationPreferences.THEME_CREMA to (R.string.theme_crema_title to R.string.theme_crema_desc),
            LocationPreferences.THEME_FROST to (R.string.theme_frost_title to R.string.theme_frost_desc),
            LocationPreferences.THEME_FRUTIGER_AERO to (R.string.theme_frutiger_aero_title to R.string.theme_frutiger_aero_desc),
            LocationPreferences.THEME_ORANGE_GROVE to (R.string.theme_orange_grove_title to R.string.theme_orange_grove_desc),
            LocationPreferences.THEME_TERRACOTTA to (R.string.theme_terracotta_title to R.string.theme_terracotta_desc)
        ).sortedBy { activity.getString(it.second.first) }

        val darkModes = listOf(
            LocationPreferences.THEME_DARK to (R.string.theme_dark_title to R.string.theme_dark_desc),
            LocationPreferences.THEME_AURORA to (R.string.theme_aurora_title to R.string.theme_aurora_desc),
            LocationPreferences.THEME_CHARCOAL to (R.string.theme_charcoal_title to R.string.theme_charcoal_desc),
            LocationPreferences.THEME_COBALT to (R.string.theme_cobalt_title to R.string.theme_cobalt_desc),
            LocationPreferences.THEME_HARDY_HERON to (R.string.theme_hardy_heron_title to R.string.theme_hardy_heron_desc),
            LocationPreferences.THEME_JADE to (R.string.theme_jade_title to R.string.theme_jade_desc)
        ).sortedBy { activity.getString(it.second.first) }

        val radioButtons = mutableMapOf<Int, RadioButton>()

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
                    isChecked = (currentCustomMode == mode)
                    isClickable = false
                    isFocusable = false
                }
                radioButtons[mode] = radioButton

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
                    radioButtons.values.forEach { rb -> rb.isChecked = false }
                    radioButton.isChecked = true
                    widgetPrefs.saveWidgetCustomThemeMode(mode)
                    onThemeSelected()
                    dialog.dismiss()
                }

                container.addView(card)
            }
        }

        populateThemeGroup(dialogBinding.layoutLightThemes, lightModes)
        populateThemeGroup(dialogBinding.layoutDarkThemes, darkModes)

        trackDialog(dialog)
        dialog.show()
    }

    fun showBehaviourSettingsScreen() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogBehaviourScreenBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        dialogBinding.tvHeaderTitle.setTextColor(headerTitleColor)
        dialogBinding.tvHeaderDesc.setTextColor(palette.textSecondary)

        // Volume Key Date Cycling Card
        dialogBinding.cardVolumeScrollSettings.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardVolumeScrollSettings.strokeColor = palette.dividerColor
        dialogBinding.tvVolumeScrollTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvVolumeScrollDesc.setTextColor(palette.textSecondary)

        val isVolumeScrollOn = locationPreferences.isVolumeScrollEnabled()
        dialogBinding.switchVolumeScroll.isChecked = isVolumeScrollOn
        dialogBinding.layoutVolumeSpeedContainer.visibility = if (isVolumeScrollOn) View.VISIBLE else View.GONE

        dialogBinding.switchVolumeScroll.setOnCheckedChangeListener { _, isChecked ->
            locationPreferences.saveVolumeScrollEnabled(isChecked)
            dialogBinding.layoutVolumeSpeedContainer.visibility = if (isChecked) View.VISIBLE else View.GONE
        }

        val currentSpeedIndex = locationPreferences.getVolumeScrollSpeedIndex().coerceIn(1, 7)
        dialogBinding.seekBarVolumeSpeed.max = 6
        dialogBinding.seekBarVolumeSpeed.progress = currentSpeedIndex - 1
        dialogBinding.tvVolumeSpeedLabel.text = activity.getString(R.string.label_cycling_speed, locationPreferences.getVolumeScrollSpeedLabel(activity, currentSpeedIndex))
        dialogBinding.tvVolumeSpeedLabel.setTextColor(palette.textPrimary)

        dialogBinding.seekBarVolumeSpeed.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                val speedIndex = (progress + 1).coerceIn(1, 7)
                dialogBinding.tvVolumeSpeedLabel.text = activity.getString(R.string.label_cycling_speed, locationPreferences.getVolumeScrollSpeedLabel(activity, speedIndex))
                if (fromUser) {
                    locationPreferences.saveVolumeScrollSpeedIndex(speedIndex)
                }
            }
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })

        // Units Card
        dialogBinding.cardUnitsSelector.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardUnitsSelector.strokeColor = palette.dividerColor
        dialogBinding.tvUnitsTitle.setTextColor(palette.textPrimary)

        val isUsUnits = (locationPreferences.getUnitSystem() == UnitSystem.US_CUSTOMARY)
        dialogBinding.btnUnitsChoice.text = if (isUsUnits) activity.getString(R.string.units_us_short) else activity.getString(R.string.units_metric_short)
        dialogBinding.tvUnitsDesc.text = if (isUsUnits) activity.getString(R.string.units_us_long) else activity.getString(R.string.units_metric_long)

        dialogBinding.btnUnitsChoice.setOnClickListener {
            val newUnits = if (locationPreferences.getUnitSystem() == UnitSystem.METRIC) UnitSystem.US_CUSTOMARY else UnitSystem.METRIC
            locationPreferences.saveUnitSystem(newUnits)
            dialogBinding.btnUnitsChoice.text = if (newUnits == UnitSystem.US_CUSTOMARY) activity.getString(R.string.units_us_short) else activity.getString(R.string.units_metric_short)
            dialogBinding.tvUnitsDesc.text = if (newUnits == UnitSystem.US_CUSTOMARY) activity.getString(R.string.units_us_long) else activity.getString(R.string.units_metric_long)

            // Clear weather cache and reload weather for active tab immediately
            if (activity is MainActivity) {
                activity.repository.clearMemoryAndDiskCache(locationPreferences)
                activity.weatherDisplayManager.loadWeather(forceRefresh = true)
            }

            Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_units_updated), Toast.LENGTH_SHORT).show()
        }

        trackDialog(dialog)
        dialog.show()
    }

    private fun checkActiveTabValidity() {
        if (activity is MainActivity) {
            val activeTab = activity.astronomyManager.activeInlineSubTab
            val showSevenDay = locationPreferences.getSevenDayAsMenuItem()
            val enabledFlags = locationPreferences.getMenuEnabledFlags()
            val isTabEnabled = enabledFlags[activeTab] ?: true
            val isSevenDayInvalid = (activeTab == InlineSubTab.SEVEN_DAY && !showSevenDay)

            if (!isTabEnabled || isSevenDayInvalid) {
                val defaultTab = locationPreferences.getDefaultLaunchSubTab()
                activity.astronomyManager.switchInlineSubTab(
                    defaultTab,
                    activity.weatherDisplayManager.currentLocation,
                    activity.weatherDisplayManager.locationTimezone
                )
            }
        }
    }

    fun showMenuOrganizationScreen() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogMenuOrganizationScreenBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }
        dialogBinding.tvHeaderTitle.setTextColor(headerTitleColor)
        dialogBinding.tvHeaderDesc.setTextColor(palette.textSecondary)

        // Palette theming for cards
        dialogBinding.cardSevenDayPlacement.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardSevenDayPlacement.strokeColor = palette.dividerColor
        dialogBinding.tvSevenDayPlacementTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvSevenDayPlacementDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardSeparatorStepper.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardSeparatorStepper.strokeColor = palette.dividerColor
        dialogBinding.tvNumSeparatorsTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvSeparatorCount.setTextColor(palette.textPrimary)
        dialogBinding.btnMinusSeparators.setColorFilter(palette.brandPrimary)
        dialogBinding.btnPlusSeparators.setColorFilter(palette.brandPrimary)

        // Saved state
        val orgItems = locationPreferences.getMenuOrder().toMutableList()
        val showSevenDay = locationPreferences.getSevenDayAsMenuItem()

        val enabledFlags = locationPreferences.getMenuEnabledFlags().toMutableMap()
        var defaultLaunchSubTab = locationPreferences.getDefaultLaunchSubTab()

        // Adapter - create first so it can be updated
        lateinit var adapter: MenuOrganizationAdapter

        // 7-Day Placement Toggle Card
        dialogBinding.switchSevenDayPlacement.isChecked = showSevenDay
        dialogBinding.tvSevenDayPlacementDesc.text = activity.getString(
            if (showSevenDay) R.string.desc_seven_day_placement_menu else R.string.desc_seven_day_placement_inline
        )

        dialogBinding.switchSevenDayPlacement.setOnCheckedChangeListener { _, isChecked: Boolean ->
            locationPreferences.saveSevenDayAsMenuItem(isChecked)
            dialogBinding.tvSevenDayPlacementDesc.text = activity.getString(
                if (isChecked) R.string.desc_seven_day_placement_menu else R.string.desc_seven_day_placement_inline
            )
            val flags = locationPreferences.getMenuEnabledFlags().toMutableMap()
            flags[InlineSubTab.SEVEN_DAY] = isChecked
            locationPreferences.saveMenuEnabledFlags(flags)

            adapter.updateSevenDayPlacement(isChecked)
            checkActiveTabValidity()
            if (activity is MainActivity) {
                activity.astronomyManager.updateSevenDayForecastVisibility()
            }
        }

        // Stepper
        val initialSepCount = orgItems.count { it == "SEPARATOR" }
        dialogBinding.tvSeparatorCount.text = initialSepCount.toString()

        adapter = MenuOrganizationAdapter(
            context = activity,
            items = orgItems,
            enabledFlags = enabledFlags,
            defaultSubTab = defaultLaunchSubTab,
            palette = palette,
            showSevenDayInMenu = showSevenDay,
            onItemReordered = {
                locationPreferences.saveMenuEnabledFlags(enabledFlags)
                locationPreferences.saveMenuOrder(orgItems)
            },
            onDefaultChanged = { newDefault ->
                defaultLaunchSubTab = newDefault
                locationPreferences.saveDefaultLaunchSubTab(newDefault)
                locationPreferences.saveMenuEnabledFlags(enabledFlags)
            },
            onToggleDisabledActiveTab = {
                checkActiveTabValidity()
            }
        )

        dialogBinding.btnMinusSeparators.setOnClickListener {
            val currentOrder = locationPreferences.getMenuOrder().toMutableList()
            val count = currentOrder.count { it == "SEPARATOR" }
            if (count > 0) {
                currentOrder.removeAt(currentOrder.lastIndexOf("SEPARATOR"))
                locationPreferences.saveMenuOrder(currentOrder)
                adapter.updateItems(locationPreferences.getMenuOrder())
                dialogBinding.tvSeparatorCount.text = locationPreferences.getMenuOrder().count { it == "SEPARATOR" }.toString()
            }
        }

        dialogBinding.btnPlusSeparators.setOnClickListener {
            val currentOrder = locationPreferences.getMenuOrder().toMutableList()
            val count = currentOrder.count { it == "SEPARATOR" }
            if (count < 6) {
                currentOrder.add("SEPARATOR")
                locationPreferences.saveMenuOrder(currentOrder)
                adapter.updateItems(locationPreferences.getMenuOrder())
                dialogBinding.tvSeparatorCount.text = locationPreferences.getMenuOrder().count { it == "SEPARATOR" }.toString()
            }
        }

        dialogBinding.rvMenuOrgItems.layoutManager = LinearLayoutManager(activity)
        dialogBinding.rvMenuOrgItems.adapter = adapter
        dialogBinding.rvMenuOrgItems.isNestedScrollingEnabled = false
        dialogBinding.rvMenuOrgItems.setHasFixedSize(false)

        // Reset to Default button
        dialogBinding.btnResetDefaults.setOnClickListener {
            locationPreferences.saveMenuOrder(LocationPreferences.DEFAULT_MENU_ORDER)
            locationPreferences.saveMenuEnabledFlags(InlineSubTab.entries.associateWith { true })
            locationPreferences.saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
            locationPreferences.saveSevenDayAsMenuItem(false)

            checkActiveTabValidity()
            if (activity is MainActivity) {
                activity.astronomyManager.updateSevenDayForecastVisibility()
            }

            Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_reset_default_settings), Toast.LENGTH_SHORT).show()
            dialog.dismiss()
            showMenuOrganizationScreen()
        }

        val touchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val fromPos = viewHolder.adapterPosition
                val toPos = target.adapterPosition
                if (fromPos != RecyclerView.NO_POSITION && toPos != RecyclerView.NO_POSITION) {
                    adapter.moveItem(fromPos, toPos)
                }
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}
        })

        touchHelper.attachToRecyclerView(dialogBinding.rvMenuOrgItems)

        trackDialog(dialog)
        dialog.show()
    }

    fun showInfoSettingsScreen() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogInfoScreenBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        dialogBinding.tvHeaderTitle.setTextColor(headerTitleColor)
        dialogBinding.tvHeaderDesc.setTextColor(palette.textSecondary)

        val rawCards = listOf(
            Triple(dialogBinding.cardAbout, dialogBinding.tvAboutTitle, dialogBinding.tvAboutDesc),
            Triple(dialogBinding.cardLicenses, dialogBinding.tvLicensesTitle, dialogBinding.tvLicensesDesc),
            Triple(dialogBinding.cardLunarAlmanac, dialogBinding.tvLunarAlmanacTitle, dialogBinding.tvLunarAlmanacDesc),
            Triple(dialogBinding.cardPrivacy, dialogBinding.tvPrivacyTitle, dialogBinding.tvPrivacyDesc),
            Triple(dialogBinding.cardRoadmap, dialogBinding.tvRoadmapTitle, dialogBinding.tvRoadmapDesc),
            Triple(dialogBinding.cardUserManual, dialogBinding.tvUserManualTitle, dialogBinding.tvUserManualDesc)
        )

        val container = dialogBinding.cardAbout.parent as? LinearLayout
        val sortedCards = rawCards.sortedBy { it.second.text.toString() }
        if (container != null) {
            for (item in sortedCards) {
                container.removeView(item.first)
                container.addView(item.first)
            }
        }

        for ((card, titleTv, descTv) in sortedCards) {
            card.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
            card.strokeColor = palette.dividerColor
            titleTv.setTextColor(palette.textPrimary)
            descTv.setTextColor(palette.textSecondary)
        }

        dialogBinding.cardAbout.setOnClickListener { showAboutSettingsScreen() }
        dialogBinding.cardLicenses.setOnClickListener { showLicensesSettingsScreen() }
        dialogBinding.cardLunarAlmanac.setOnClickListener { showLunarAlmanacSettingsScreen() }
        dialogBinding.cardPrivacy.setOnClickListener { showPrivacySettingsScreen() }
        dialogBinding.cardRoadmap.setOnClickListener { showRoadmapSettingsScreen() }
        dialogBinding.cardUserManual.setOnClickListener { showUserManualSettingsScreen() }

        trackDialog(dialog)
        dialog.show()
    }

    fun shareProject() {
        val message = activity.getString(R.string.share_message_body, PLAY_STORE_URL, WEBSITE_URL)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(sendIntent, activity.getString(R.string.share_chooser_title))
        activity.startActivity(chooser)
    }

    companion object {
        const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.weatherapp.libre"
        const val WEBSITE_URL = "https://www.weatherapplibre.ca"
    }
}
