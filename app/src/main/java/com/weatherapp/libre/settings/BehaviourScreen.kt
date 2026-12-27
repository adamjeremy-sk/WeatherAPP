// The behaviour screen: dates cycled by the volume keys, their speed, and the unit system.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.content.res.ColorStateList
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.MainActivity
import com.weatherapp.libre.R
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.WidgetSyncWorker
import com.weatherapp.libre.databinding.DialogBehaviourScreenBinding
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

class BehaviourScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit
) {

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogBehaviourScreenBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        styleHeader(dialogBinding, palette)

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        setUpVolumeScrollSwitch(dialogBinding, palette)
        setUpVolumeSpeed(dialogBinding, palette)
        setUpUnits(dialogBinding, palette)
        ControlColours(palette).colourAll(dialogBinding.root)

        trackDialog(dialog)
        dialog.show()
    }

    private fun styleHeader(dialogBinding: DialogBehaviourScreenBinding, palette: ColorPalette) {
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.tvHeaderTitle.setTextColor(headerTitleColor)
        dialogBinding.tvHeaderDesc.setTextColor(palette.textSecondary)
    }

    private fun setUpVolumeScrollSwitch(dialogBinding: DialogBehaviourScreenBinding, palette: ColorPalette) {
        // Volume Key Date Cycling Card
        dialogBinding.cardVolumeScrollSettings.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardVolumeScrollSettings.strokeColor = palette.dividerColor
        dialogBinding.tvVolumeScrollTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvVolumeScrollDesc.setTextColor(palette.textSecondary)
        dialogBinding.tvUnitsDesc.setTextColor(palette.textSecondary)

        val isVolumeScrollOn = locationPreferences.isVolumeScrollEnabled()
        dialogBinding.switchVolumeScroll.isChecked = isVolumeScrollOn
        dialogBinding.layoutVolumeSpeedContainer.visibility = if (isVolumeScrollOn) View.VISIBLE else View.GONE

        dialogBinding.switchVolumeScroll.setOnCheckedChangeListener { _, isChecked ->
            locationPreferences.saveVolumeScrollEnabled(isChecked)
            dialogBinding.layoutVolumeSpeedContainer.visibility = if (isChecked) View.VISIBLE else View.GONE
        }
    }

    private fun setUpVolumeSpeed(dialogBinding: DialogBehaviourScreenBinding, palette: ColorPalette) {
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
    }

    private fun setUpUnits(dialogBinding: DialogBehaviourScreenBinding, palette: ColorPalette) {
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

            // The stored forecasts are metric, whatever the units: they are converted when they are shown
            (activity as? MainActivity)?.weatherDisplayManager?.showInCurrentUnits()
            WidgetSyncWorker.notifyWidgetsInvalidated(activity.applicationContext)

            Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_units_updated), Toast.LENGTH_SHORT).show()
        }
    }
}
