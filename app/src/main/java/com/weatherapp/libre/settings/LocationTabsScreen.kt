// The location tabs screen: whether the tabs stay at the top, and how many there are.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.content.res.ColorStateList
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.MainActivity
import com.weatherapp.libre.R
import com.weatherapp.libre.databinding.DialogTabsSettingsBinding
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

class LocationTabsScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit,
    private val onTabCountChosen: (Int) -> Unit
) {

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogTabsSettingsBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        styleScreen(dialogBinding, palette)

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        setUpStickySwitch(dialogBinding)
        showTabCountOptions(dialog, dialogBinding, palette)
        ControlColours(palette).colourAll(dialogBinding.root)

        trackDialog(dialog)
        if (!activity.isFinishing && !activity.isDestroyed) {
            dialog.show()
        }
    }

    private fun styleScreen(dialogBinding: DialogTabsSettingsBinding, palette: ColorPalette) {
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
        dialogBinding.tvTabsSettingsDesc.setTextColor(palette.textSecondary)
        dialogBinding.tvStickyTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvStickyDesc.setTextColor(palette.textSecondary)
        dialogBinding.tvTabsCountHeader.setTextColor(palette.textPrimary)
    }

    private fun setUpStickySwitch(dialogBinding: DialogTabsSettingsBinding) {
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
    }

    private fun showTabCountOptions(dialog: Dialog, dialogBinding: DialogTabsSettingsBinding, palette: ColorPalette) {
        val currentCount = locationPreferences.getTabCount()
        dialogBinding.rgTabOptions.removeAllViews()

        val tabOptions = listOf(
            1 to (activity.getString(R.string.option_1_tab_title) to activity.getString(R.string.option_1_tab_desc)),
            2 to (activity.getString(R.string.option_2_tabs_title) to activity.getString(R.string.option_2_tabs_desc)),
            3 to (activity.getString(R.string.option_3_tabs_title) to activity.getString(R.string.option_3_tabs_desc)),
            4 to (activity.getString(R.string.option_4_tabs_title) to activity.getString(R.string.option_4_tabs_desc))
        )

        for ((count, info) in tabOptions) {
            val card = optionCard(activity, info.first, info.second, currentCount == count, palette)

            card.setOnClickListener {
                onTabCountChosen(count)
                if (activity is MainActivity) {
                    activity.setupLocationTabs()
                }
                Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_tab_count_updated, count), Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                show()
            }

            dialogBinding.rgTabOptions.addView(card)
        }
    }
}
