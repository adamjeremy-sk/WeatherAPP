// The system screen: the menu of cards that leads to the other settings screens.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.content.res.ColorStateList
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.WeatherDisplayManager
import com.weatherapp.libre.databinding.DialogSystemScreenBinding
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

class SystemScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit,
    private val behaviourScreen: BehaviourScreen,
    private val menuOrganizationScreen: MenuOrganizationScreen,
    private val cacheSettingsScreen: CacheSettingsScreen,
    private val locationTabsScreen: LocationTabsScreen,
    private val alertSettingsScreen: AlertSettingsScreen,
    private val modelsScreen: ModelsScreen,
    private val widgetSettingsScreen: WidgetSettingsScreen
) {

    fun show(weatherDisplayManager: WeatherDisplayManager) {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogSystemScreenBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        styleHeader(dialogBinding, palette)

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        styleCards(dialogBinding, palette)

        dialogBinding.cardBehaviour.setOnClickListener { behaviourScreen.show() }
        dialogBinding.cardOrganizeMenu.setOnClickListener { menuOrganizationScreen.show() }
        dialogBinding.cardDataCache.setOnClickListener { cacheSettingsScreen.show() }
        dialogBinding.cardLocationTabs.setOnClickListener { locationTabsScreen.show() }
        dialogBinding.cardNotifications.setOnClickListener { alertSettingsScreen.show() }
        dialogBinding.cardWeatherModels.setOnClickListener { modelsScreen.show(weatherDisplayManager) }
        dialogBinding.cardWidgets.setOnClickListener { widgetSettingsScreen.show() }

        trackDialog(dialog)
        dialog.show()
    }

    private fun styleHeader(dialogBinding: DialogSystemScreenBinding, palette: ColorPalette) {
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

    private fun styleCards(dialogBinding: DialogSystemScreenBinding, palette: ColorPalette) {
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
    }
}
