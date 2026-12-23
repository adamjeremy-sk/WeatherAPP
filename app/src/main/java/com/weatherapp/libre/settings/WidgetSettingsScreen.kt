// The widget settings screen: where the widgets take their theme from, and their opacity with its preview.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.WidgetPreferences
import com.weatherapp.libre.WidgetSyncWorker
import com.weatherapp.libre.databinding.DialogWidgetsSettingsBinding
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

class WidgetSettingsScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit,
    private val themePickerScreen: WidgetThemePickerScreen
) {

    private val themeModeNames = mapOf(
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

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogWidgetsSettingsBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        styleHeader(dialogBinding, palette)
        styleThemeCards(dialogBinding, palette)

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        val widgetPrefs = WidgetPreferences(activity)

        refreshThemeCells(dialogBinding, widgetPrefs)
        setUpThemeSourceCards(dialogBinding, widgetPrefs)
        styleOpacityCard(dialogBinding)
        setUpOpacitySlider(dialogBinding, widgetPrefs)

        trackDialog(dialog)
        dialog.show()
    }

    private fun styleHeader(dialogBinding: DialogWidgetsSettingsBinding, palette: ColorPalette) {
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor
    }

    private fun styleThemeCards(dialogBinding: DialogWidgetsSettingsBinding, palette: ColorPalette) {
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
    }

    private fun resolveWidgetPalette(widgetPrefs: WidgetPreferences): ColorPalette {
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

    private fun refreshOpacityPreview(
        dialogBinding: DialogWidgetsSettingsBinding,
        widgetPrefs: WidgetPreferences,
        opacityPercent: Int = dialogBinding.sliderWidgetOpacity.value.toInt()
    ) {
        val alpha = ((opacityPercent.coerceIn(1, 100) * 255) / 100).coerceIn(0, 255)
        val palette = resolveWidgetPalette(widgetPrefs)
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

    private fun refreshThemeCells(dialogBinding: DialogWidgetsSettingsBinding, widgetPrefs: WidgetPreferences) {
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

        refreshOpacityPreview(dialogBinding, widgetPrefs)
    }

    private fun setUpThemeSourceCards(dialogBinding: DialogWidgetsSettingsBinding, widgetPrefs: WidgetPreferences) {
        dialogBinding.cardWidgetThemeSystem.setOnClickListener {
            widgetPrefs.saveWidgetThemeSource(WidgetPreferences.WIDGET_THEME_SOURCE_SYSTEM)
            refreshThemeCells(dialogBinding, widgetPrefs)
            WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
            WidgetSyncWorker.enqueueImmediate(activity)
        }

        dialogBinding.cardWidgetThemeFollow.setOnClickListener {
            widgetPrefs.saveWidgetThemeSource(WidgetPreferences.WIDGET_THEME_SOURCE_FOLLOW)
            refreshThemeCells(dialogBinding, widgetPrefs)
            WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
            WidgetSyncWorker.enqueueImmediate(activity)
        }

        dialogBinding.cardWidgetThemeCustom.setOnClickListener {
            widgetPrefs.saveWidgetThemeSource(WidgetPreferences.WIDGET_THEME_SOURCE_CUSTOM)
            refreshThemeCells(dialogBinding, widgetPrefs)
            WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
            WidgetSyncWorker.enqueueImmediate(activity)
            themePickerScreen.show(widgetPrefs) {
                refreshThemeCells(dialogBinding, widgetPrefs)
                WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
                WidgetSyncWorker.enqueueImmediate(activity)
            }
        }
    }

    private fun styleOpacityCard(dialogBinding: DialogWidgetsSettingsBinding) {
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
    }

    private fun setUpOpacitySlider(dialogBinding: DialogWidgetsSettingsBinding, widgetPrefs: WidgetPreferences) {
        val currentOpacity = widgetPrefs.getWidgetOpacity()
        dialogBinding.sliderWidgetOpacity.value = currentOpacity.toFloat()
        dialogBinding.tvWidgetOpacityValue.text = activity.getString(R.string.widget_opacity_format, currentOpacity)
        refreshOpacityPreview(dialogBinding, widgetPrefs, currentOpacity)

        var isDragging = false

        dialogBinding.sliderWidgetOpacity.addOnChangeListener { slider, value, fromUser ->
            if (fromUser) {
                val opacity = value.toInt().coerceIn(1, 100)
                dialogBinding.tvWidgetOpacityValue.text = activity.getString(R.string.widget_opacity_format, opacity)
                refreshOpacityPreview(dialogBinding, widgetPrefs, opacity)
                // Keys and accessibility services change the value without a touch. A press can move the thumb
                // before the slider reports the touch, so whether this is a drag is only known afterwards.
                slider.post {
                    if (!isDragging && opacity != widgetPrefs.getWidgetOpacity()) applyOpacity(widgetPrefs, opacity)
                }
            }
        }

        dialogBinding.sliderWidgetOpacity.addOnSliderTouchListener(object : com.google.android.material.slider.Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: com.google.android.material.slider.Slider) {
                isDragging = true
            }

            override fun onStopTrackingTouch(slider: com.google.android.material.slider.Slider) {
                isDragging = false
                val opacity = slider.value.toInt().coerceIn(1, 100)
                refreshOpacityPreview(dialogBinding, widgetPrefs, opacity)
                applyOpacity(widgetPrefs, opacity)
            }
        })
    }

    private fun applyOpacity(widgetPrefs: WidgetPreferences, opacity: Int) {
        widgetPrefs.saveWidgetOpacity(opacity)
        WidgetSyncWorker.notifyWidgetsThemeChanged(activity)
        WidgetSyncWorker.enqueueImmediate(activity)
    }
}
