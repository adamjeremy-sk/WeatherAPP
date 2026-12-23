// The info screen: the menu of cards that leads to the app's bundled pages, and those pages.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.content.res.ColorStateList
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.BuildConfig
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.databinding.DialogInfoScreenBinding
import com.weatherapp.libre.pages.InfoPageScreen
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

class InfoScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit
) {

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogInfoScreenBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        styleHeader(dialogBinding, palette)

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        sortAndStyleCards(dialogBinding, palette)

        dialogBinding.cardAbout.setOnClickListener { showAbout() }
        dialogBinding.cardLicenses.setOnClickListener { showLicenses() }
        dialogBinding.cardLunarAlmanac.setOnClickListener { showLunarAlmanac() }
        dialogBinding.cardPrivacy.setOnClickListener { showPrivacy() }
        dialogBinding.cardRoadmap.setOnClickListener { showRoadmap() }
        dialogBinding.cardUserManual.setOnClickListener { showUserManual() }

        trackDialog(dialog)
        dialog.show()
    }

    private fun styleHeader(dialogBinding: DialogInfoScreenBinding, palette: ColorPalette) {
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

    private fun sortAndStyleCards(dialogBinding: DialogInfoScreenBinding, palette: ColorPalette) {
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
    }

    private fun showInfoPage(title: String, assetName: String) {
        if (activity.isFinishing || activity.isDestroyed) return

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val dialog = InfoPageScreen(activity, palette).createDialog(title, assetName)
        trackDialog(dialog)
        dialog.show()
    }

    fun showLicenses() {
        showInfoPage(activity.getString(R.string.title_licenses_sources), "licenses.md")
    }

    fun showPrivacy() {
        showInfoPage(activity.getString(R.string.title_privacy_policy), "privacypolicy.md")
    }

    fun showAbout() {
        showInfoPage(activity.getString(R.string.about_page_title, BuildConfig.VERSION_NAME), "about.md")
    }

    fun showRoadmap() {
        showInfoPage(activity.getString(R.string.title_roadmap), "roadmap.md")
    }

    fun showChangelog() {
        showInfoPage(activity.getString(R.string.title_changelog), "changelog.md")
    }

    fun showUserManual() {
        showInfoPage(activity.getString(R.string.title_user_manual), "usermanual.md")
    }

    fun showLunarAlmanac() {
        showInfoPage(activity.getString(R.string.title_lunar_almanac), "almanac.md")
    }
}
