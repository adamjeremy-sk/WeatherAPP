// The cache settings screen: the cache switch, the cache duration, and the ways to the alert log and the cached data.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.content.res.ColorStateList
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.databinding.DialogCacheSettingsBinding
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

class CacheSettingsScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit,
    private val inspectorScreen: CacheInspectorScreen,
    private val alertLogScreen: AlertLogScreen
) {

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) return

        var isSubScreenActive = false
        val dialogBinding = DialogCacheSettingsBinding.inflate(activity.layoutInflater)
        val cacheSettingsView = dialogBinding.root

        val dialog = ComponentDialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val backCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isSubScreenActive) {
                    isSubScreenActive = false
                    dialog.setContentView(cacheSettingsView)
                } else {
                    dialog.dismiss()
                }
            }
        }
        dialog.onBackPressedDispatcher.addCallback(dialog, backCallback)

        dialog.window?.let { window ->
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        }
        dialog.setContentView(cacheSettingsView)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        styleHeader(dialog, dialogBinding, palette)
        setUpAlertLogCard(dialog, dialogBinding, palette) { isSubScreenActive = true }
        setUpCachedDataCard(dialog, dialogBinding, palette) { isSubScreenActive = true }
        styleTtlTexts(dialogBinding, palette)

        val isCacheOn = locationPreferences.isCacheTtlEnabled()
        dialogBinding.switchCacheEnabled.isChecked = isCacheOn
        dialogBinding.switchCacheEnabled.setOnCheckedChangeListener { _, isChecked ->
            locationPreferences.saveCacheTtlEnabled(isChecked)
        }
        showTtlOptions(dialog, dialogBinding, palette)
        ControlColours(palette).colourAll(dialogBinding.root)

        trackDialog(dialog)
        if (!activity.isFinishing && !activity.isDestroyed) {
            dialog.show()
        }
    }

    private fun styleHeader(dialog: Dialog, dialogBinding: DialogCacheSettingsBinding, palette: ColorPalette) {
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
        dialogBinding.tvCacheHeaderDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardCacheSwitch.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardCacheSwitch.strokeColor = palette.dividerColor
        dialogBinding.tvCacheSwitchTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvCacheSwitchDesc.setTextColor(palette.textSecondary)
    }

    private fun setUpAlertLogCard(
        dialog: ComponentDialog,
        dialogBinding: DialogCacheSettingsBinding,
        palette: ColorPalette,
        onSubScreen: () -> Unit
    ) {
        val alertLogCard = dialogBinding.root.findViewById<com.google.android.material.card.MaterialCardView>(com.weatherapp.libre.R.id.cardAlertLog)
        val tvAlertLogTitle = dialogBinding.root.findViewById<TextView>(com.weatherapp.libre.R.id.tvAlertLogTitle)
        val tvAlertLogDesc = dialogBinding.root.findViewById<TextView>(com.weatherapp.libre.R.id.tvAlertLogDesc)

        alertLogCard?.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        alertLogCard?.strokeColor = palette.dividerColor
        tvAlertLogTitle?.setTextColor(palette.textPrimary)
        tvAlertLogDesc?.setTextColor(palette.textSecondary)
        alertLogCard?.setOnClickListener {
            onSubScreen()
            val alertLogView = alertLogScreen.createView(dialog) {
                dialog.onBackPressedDispatcher.onBackPressed()
            }
            dialog.setContentView(alertLogView)
        }
    }

    private fun setUpCachedDataCard(
        dialog: ComponentDialog,
        dialogBinding: DialogCacheSettingsBinding,
        palette: ColorPalette,
        onSubScreen: () -> Unit
    ) {
        val cachedDataCard = dialogBinding.root.findViewById<com.google.android.material.card.MaterialCardView>(com.weatherapp.libre.R.id.cardCachedData)
        val tvCachedDataTitle = dialogBinding.root.findViewById<TextView>(com.weatherapp.libre.R.id.tvCachedDataTitle)
        val tvCachedDataDesc = dialogBinding.root.findViewById<TextView>(com.weatherapp.libre.R.id.tvCachedDataDesc)

        cachedDataCard?.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        cachedDataCard?.strokeColor = palette.dividerColor
        tvCachedDataTitle?.setTextColor(palette.textPrimary)
        tvCachedDataDesc?.setTextColor(palette.textSecondary)
        cachedDataCard?.setOnClickListener {
            onSubScreen()
            val inspectorView = inspectorScreen.createView(dialog) {
                dialog.onBackPressedDispatcher.onBackPressed()
            }
            dialog.setContentView(inspectorView)
        }
    }

    private fun styleTtlTexts(dialogBinding: DialogCacheSettingsBinding, palette: ColorPalette) {
        dialogBinding.tvTtlHeader.setTextColor(palette.textPrimary)
        dialogBinding.tvTtlReasoningHeader.setTextColor(palette.textPrimary)
        dialogBinding.tvTtlReasoningDesc.setTextColor(palette.textSecondary)
        dialogBinding.tvRateLimitingHeader.setTextColor(palette.tempHigh)
        dialogBinding.tvRateLimitingDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardTtlReasoning.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCardSecondary))
        dialogBinding.cardRateLimiting.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCardSecondary))
    }

    private fun showTtlOptions(dialog: Dialog, dialogBinding: DialogCacheSettingsBinding, palette: ColorPalette) {
        val currentTtl = locationPreferences.getCacheTtlMinutes()
        dialogBinding.layoutTtlOptions.removeAllViews()

        val ttlOptions = listOf(
            30 to (activity.getString(R.string.ttl_30_min_title) to activity.getString(R.string.ttl_30_min_desc)),
            60 to (activity.getString(R.string.ttl_60_min_title) to activity.getString(R.string.ttl_60_min_desc)),
            120 to (activity.getString(R.string.ttl_120_min_title) to activity.getString(R.string.ttl_120_min_desc)),
            240 to (activity.getString(R.string.ttl_240_min_title) to activity.getString(R.string.ttl_240_min_desc)),
            360 to (activity.getString(R.string.ttl_360_min_title) to activity.getString(R.string.ttl_360_min_desc))
        )

        for ((mins, info) in ttlOptions) {
            val card = optionCard(activity, info.first, info.second, currentTtl == mins, palette)

            card.setOnClickListener {
                locationPreferences.saveCacheTtlMinutes(mins)
                Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_cache_ttl_set, info.first), Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                show()
            }

            dialogBinding.layoutTtlOptions.addView(card)
        }
    }
}
