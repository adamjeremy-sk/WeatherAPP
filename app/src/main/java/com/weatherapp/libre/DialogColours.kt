// Gives the app's pop-up questions and its two date pickers the colours of the theme, and the questions room for long words.
package com.weatherapp.libre

import android.content.DialogInterface
import android.widget.TextView
import androidx.annotation.StyleRes
import androidx.appcompat.app.AlertDialog
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

fun AlertDialog.showInColours(palette: ColorPalette) {
    show()
    colour(palette)
}

/** For a dialog that is shown: before that it has no title and no buttons yet. */
fun AlertDialog.colour(palette: ColorPalette, messageColour: Int = palette.textSecondary) {
    window?.decorView?.background?.mutate()?.setTint(palette.surfaceCard)
    findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.run {
        setTextColor(palette.textPrimary)
        text = text.replace(BETWEEN_TWO_WORDS, "-\u200b")
        showWhole()
    }
    findViewById<TextView>(android.R.id.message)?.run {
        setTextColor(messageColour)
        keepWordsWhole()
    }
    val colours = ControlColours(palette)
    for (button in listOf(DialogInterface.BUTTON_POSITIVE, DialogInterface.BUTTON_NEGATIVE, DialogInterface.BUTTON_NEUTRAL)) {
        getButton(button)?.let {
            colours.colourAll(it)
            it.showWhole()
        }
    }
}

/** Android breaks a line after a hyphen only where the text allows it: "Update-Benachrichtigung" has no room in large letters. */
private val BETWEEN_TWO_WORDS = Regex("""(?<=\p{L})-(?=\p{L})""")

/** The library cuts a long title after two lines, and a long button after one. */
private fun TextView.showWhole() {
    isSingleLine = false
    maxLines = Int.MAX_VALUE
    ellipsize = null
    keepWordsWhole()
}

/** A date picker takes its colours from a theme alone, so each palette has one in `date_picker_themes.xml`. */
@StyleRes
fun ColorPalette.datePickerTheme(): Int = when (this) {
    BoutiqueThemeEngine.LIGHT_PALETTE -> R.style.DatePicker_Light
    BoutiqueThemeEngine.CREMA_PALETTE -> R.style.DatePicker_Crema
    BoutiqueThemeEngine.CHARCOAL_PALETTE -> R.style.DatePicker_Charcoal
    BoutiqueThemeEngine.COBALT_PALETTE -> R.style.DatePicker_Cobalt
    BoutiqueThemeEngine.JADE_PALETTE -> R.style.DatePicker_Jade
    BoutiqueThemeEngine.AURORA_PALETTE -> R.style.DatePicker_Aurora
    BoutiqueThemeEngine.TERRACOTTA_PALETTE -> R.style.DatePicker_Terracotta
    BoutiqueThemeEngine.FROST_PALETTE -> R.style.DatePicker_Frost
    BoutiqueThemeEngine.ORANGE_GROVE_PALETTE -> R.style.DatePicker_OrangeGrove
    BoutiqueThemeEngine.FRUTIGER_AERO_PALETTE -> R.style.DatePicker_FrutigerAero
    BoutiqueThemeEngine.HARDY_HERON_PALETTE -> R.style.DatePicker_HardyHeron
    else -> R.style.DatePicker_Dark
}
