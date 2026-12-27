// The forecast models screen: which model the forecasts come from, and the automatic switch in China.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.content.res.ColorStateList
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.WeatherDisplayManager
import com.weatherapp.libre.databinding.DialogModelsSettingsBinding
import com.weatherapp.libre.syncWidgetsAfterChange
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

class ModelsScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit
) {

    fun show(weatherDisplayManager: WeatherDisplayManager) {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogModelsSettingsBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        styleScreen(dialogBinding, palette)

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        val currentModel = locationPreferences.getSavedForecastModel()

        // Populate Western Models
        dialogBinding.rgWesternModels.removeAllViews()
        val westernModels = ForecastModel.entries.filter { it.isWestern }
        showModels(dialog, dialogBinding.rgWesternModels, westernModels, currentModel, palette, weatherDisplayManager)

        // Populate Chinese Models
        dialogBinding.rgChineseModels.removeAllViews()
        val chineseModels = ForecastModel.entries.filter { !it.isWestern }
        showModels(dialog, dialogBinding.rgChineseModels, chineseModels, currentModel, palette, weatherDisplayManager)

        val isAutoChina = locationPreferences.isAutoCmaChinaEnabled()
        dialogBinding.switchAutoChina.isChecked = isAutoChina
        dialogBinding.switchAutoChina.setOnCheckedChangeListener { _, checked ->
            locationPreferences.saveAutoCmaChinaEnabled(checked)
            weatherDisplayManager.loadWeather(forceRefresh = true)
            syncWidgetsAfterChange(activity.applicationContext)
        }
        ControlColours(palette).colourAll(dialogBinding.root)

        trackDialog(dialog)
        if (!activity.isFinishing && !activity.isDestroyed) {
            dialog.show()
        }
    }

    private fun styleScreen(dialogBinding: DialogModelsSettingsBinding, palette: ColorPalette) {
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.tvModelsDesc.setTextColor(palette.textSecondary)
        dialogBinding.tvWesternHeader.setTextColor(palette.textPrimary)
        dialogBinding.tvChineseHeader.setTextColor(palette.textPrimary)
        dialogBinding.tvAutoChinaHeader.setTextColor(palette.textPrimary)
        dialogBinding.tvAutoChinaTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvAutoChinaDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardAutoChina.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardAutoChina.strokeColor = palette.dividerColor
    }

    private fun showModels(
        dialog: Dialog,
        container: LinearLayout,
        models: List<ForecastModel>,
        currentModel: ForecastModel,
        palette: ColorPalette,
        weatherDisplayManager: WeatherDisplayManager
    ) {
        for (model in models) {
            val card = optionCard(
                activity, model.getDisplayName(activity), model.getDescription(activity), currentModel == model, palette
            )

            card.setOnClickListener {
                locationPreferences.saveForecastModel(model)
                weatherDisplayManager.loadWeather(forceRefresh = true)
                syncWidgetsAfterChange(activity.applicationContext)
                Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_model_set, model.getDisplayName(activity)), Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                show(weatherDisplayManager)
            }

            container.addView(card)
        }
    }
}
