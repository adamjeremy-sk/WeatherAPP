// The widget theme picker: the light and dark themes, one of which the widgets can have as their own.
package com.weatherapp.libre.settings

import com.weatherapp.libre.WholeWordsTextView
import android.app.Dialog
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.RadioButton
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.WidgetPreferences
import com.weatherapp.libre.databinding.DialogWidgetThemePickerBinding
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

class WidgetThemePickerScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit
) {

    fun show(widgetPrefs: WidgetPreferences, onThemeSelected: () -> Unit) {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogWidgetThemePickerBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        styleHeader(dialogBinding, palette)

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        val currentCustomMode = widgetPrefs.getWidgetCustomThemeMode()

        val radioButtons = mutableMapOf<Int, RadioButton>()
        val onPick = { mode: Int ->
            widgetPrefs.saveWidgetCustomThemeMode(mode)
            onThemeSelected()
            dialog.dismiss()
        }

        populateThemeGroup(dialogBinding.layoutLightThemes, lightModes(), currentCustomMode, palette, radioButtons, onPick)
        populateThemeGroup(dialogBinding.layoutDarkThemes, darkModes(), currentCustomMode, palette, radioButtons, onPick)
        ControlColours(palette).colourAll(dialogBinding.root)

        trackDialog(dialog)
        dialog.show()
    }

    private fun styleHeader(dialogBinding: DialogWidgetThemePickerBinding, palette: ColorPalette) {
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        dialogBinding.tvHeaderTitle.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.tvLightThemesHeader.setTextColor(palette.textPrimary)
        dialogBinding.tvDarkThemesHeader.setTextColor(palette.textPrimary)
    }

    /** Each theme with its title and description, sorted by the title as shown. */
    private fun lightModes(): List<Pair<Int, Pair<Int, Int>>> = listOf(
        LocationPreferences.THEME_LIGHT to (R.string.theme_light_title to R.string.theme_light_desc),
        LocationPreferences.THEME_CREMA to (R.string.theme_crema_title to R.string.theme_crema_desc),
        LocationPreferences.THEME_FROST to (R.string.theme_frost_title to R.string.theme_frost_desc),
        LocationPreferences.THEME_FRUTIGER_AERO to (R.string.theme_frutiger_aero_title to R.string.theme_frutiger_aero_desc),
        LocationPreferences.THEME_ORANGE_GROVE to (R.string.theme_orange_grove_title to R.string.theme_orange_grove_desc),
        LocationPreferences.THEME_TERRACOTTA to (R.string.theme_terracotta_title to R.string.theme_terracotta_desc)
    ).sortedBy { activity.getString(it.second.first) }

    private fun darkModes(): List<Pair<Int, Pair<Int, Int>>> = listOf(
        LocationPreferences.THEME_DARK to (R.string.theme_dark_title to R.string.theme_dark_desc),
        LocationPreferences.THEME_AURORA to (R.string.theme_aurora_title to R.string.theme_aurora_desc),
        LocationPreferences.THEME_CHARCOAL to (R.string.theme_charcoal_title to R.string.theme_charcoal_desc),
        LocationPreferences.THEME_COBALT to (R.string.theme_cobalt_title to R.string.theme_cobalt_desc),
        LocationPreferences.THEME_HARDY_HERON to (R.string.theme_hardy_heron_title to R.string.theme_hardy_heron_desc),
        LocationPreferences.THEME_JADE to (R.string.theme_jade_title to R.string.theme_jade_desc)
    ).sortedBy { activity.getString(it.second.first) }

    private fun populateThemeGroup(
        container: LinearLayout,
        modes: List<Pair<Int, Pair<Int, Int>>>,
        currentCustomMode: Int,
        palette: ColorPalette,
        radioButtons: MutableMap<Int, RadioButton>,
        onPick: (Int) -> Unit
    ) {
        container.removeAllViews()
        val density = activity.resources.displayMetrics.density

        for ((mode, info) in modes) {
            val card = themeCard(palette, density)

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

            val textLayout = themeText(info, palette, density)

            row.addView(radioButton)
            row.addView(textLayout)
            card.addView(row)

            card.setOnClickListener {
                radioButtons.values.forEach { rb -> rb.isChecked = false }
                radioButton.isChecked = true
                onPick(mode)
            }

            container.addView(card)
        }
    }

    private fun themeCard(palette: ColorPalette, density: Float): MaterialCardView = MaterialCardView(activity).apply {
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

    private fun themeText(info: Pair<Int, Int>, palette: ColorPalette, density: Float): LinearLayout {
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
        return textLayout
    }
}
