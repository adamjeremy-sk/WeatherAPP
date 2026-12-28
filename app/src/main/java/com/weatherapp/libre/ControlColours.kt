// Gives every switch, button, slider, radio button, progress bar and text field its colours from the palette of the theme; no other code colours a control.
package com.weatherapp.libre

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.graphics.ColorUtils
import com.google.android.material.button.MaterialButton
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputLayout
import com.weatherapp.theme.ColorPalette

/** For controls that stand on [ground]. What tells their state has a contrast of 3:1 to it at least, and their text 4.5:1. */
class ControlColours(private val palette: ColorPalette, private val ground: Int = palette.surfaceCard) {

    /** A control that is on, and the colour of a text that can be tapped. */
    val accent = readableOn(ground, palette.brandPrimary, palette.textPrimary, CONTROL_CONTRAST)
    val accentText = readableOn(ground, palette.brandPrimary, palette.textPrimary)

    /** A control that is off, and the frame of a field. */
    val quiet = readableOn(ground, palette.dividerColor, palette.textPrimary, CONTROL_CONTRAST)
    val quietText = readableOn(ground, palette.textSecondary, palette.textPrimary)

    /** The knob of a switch that is on stands out from its track. */
    val knob = ColorUtils.blendARGB(accent, palette.textPrimary, 0.35f)

    /** For [colour] on a control that cannot be used now. */
    fun faded(colour: Int): Int = ColorUtils.blendARGB(colour, ground, 0.6f)

    private fun veil(alpha: Int): Int = ColorUtils.setAlphaComponent(accent, alpha)

    private fun states(off: Int, on: Int = off, disabledOff: Int = faded(off), disabledOn: Int = faded(on)) = ColorStateList(
        arrayOf(
            intArrayOf(-android.R.attr.state_enabled, android.R.attr.state_checked), intArrayOf(-android.R.attr.state_enabled),
            intArrayOf(android.R.attr.state_checked), intArrayOf()
        ),
        intArrayOf(disabledOn, disabledOff, on, off)
    )

    /** Every control under [view]. A slider is left out: what is under it changes with it, see [colour]. */
    fun colourAll(view: View) {
        when (view) {
            is SwitchCompat -> {
                view.thumbTintList = states(off = quietText, on = knob)
                view.trackTintList = states(off = quiet, on = accent)
            }
            is CompoundButton -> view.buttonTintList = states(off = quietText, on = accent)
            is MaterialButton -> colour(view)
            is Button -> view.setTextColor(states(accentText))
            is ProgressBar -> colour(view)
            is EditText -> colour(view)
            is ViewGroup -> {
                if (view is TextInputLayout) colour(view)
                (0 until view.childCount).forEach { colourAll(view.getChildAt(it)) }
            }
        }
    }

    /** A button without a ground of its own, or one with the quiet ground of a second card. */
    private fun colour(button: MaterialButton) {
        val isText = button.backgroundTintList?.let { Color.alpha(it.defaultColor) == 0 } == true
        val text = if (isText) accentText else palette.textPrimary
        button.backgroundTintList = if (isText) ColorStateList.valueOf(Color.TRANSPARENT) else states(palette.surfaceCardSecondary)
        button.setTextColor(states(text))
        button.iconTint = states(text)
        button.strokeColor = states(quiet)
        button.rippleColor = ColorStateList.valueOf(veil(RIPPLE))
    }

    /** [colour] as the ground of a button: to be seen on [ground], and the text on it, in the colour of a card, to be read. */
    fun filled(colour: Int): Int = readableOn(palette.surfaceCard, readableOn(ground, colour, palette.textPrimary), palette.textPrimary)

    /** The one thing to do on a screen: [button] is filled with [colour]. */
    fun fill(button: MaterialButton, colour: Int = palette.brandPrimary) {
        button.backgroundTintList = states(filled(colour))
        button.setTextColor(states(palette.surfaceCard, disabledOff = palette.surfaceCard))
        button.rippleColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(palette.surfaceCard, RIPPLE))
    }

    /** One of several buttons of which one is chosen: that one is filled. */
    fun choice(button: MaterialButton) {
        button.backgroundTintList = states(off = Color.TRANSPARENT, on = filled(palette.brandPrimary))
        button.setTextColor(states(off = quietText, on = palette.surfaceCard))
        button.strokeColor = states(quiet)
        button.rippleColor = ColorStateList.valueOf(veil(RIPPLE))
    }

    /** A small coloured label, as "Supermoon" or "TEST": [colour] is its ground. */
    fun badge(label: TextView, colour: Int) {
        label.setTextColor(palette.surfaceCard)
        val shape = label.background as? GradientDrawable
        if (shape != null) shape.setColor(filled(colour)) else label.setBackgroundColor(filled(colour))
    }

    /** The names of the values under [panel], which are the texts without an id, and the lines between them. */
    fun colourLabels(panel: ViewGroup) {
        for (view in (0 until panel.childCount).map(panel::getChildAt)) when {
            view is TextView && view.id == View.NO_ID -> view.setTextColor(quietText)
            view is ViewGroup -> colourLabels(view)
            view.javaClass == View::class.java -> view.setBackgroundColor(palette.dividerColor)
        }
    }

    private fun colour(bar: ProgressBar) {
        bar.indeterminateTintList = ColorStateList.valueOf(accent)
        bar.progressTintList = states(accent)
        bar.progressBackgroundTintList = states(quiet)
        if (bar is SeekBar) bar.thumbTintList = states(accent)
    }

    private fun colour(field: EditText) {
        field.setTextColor(states(palette.textPrimary))
        field.setHintTextColor(quietText)
        field.highlightColor = veil(SELECTION)
        for (mark in listOf(field.textCursorDrawable, field.textSelectHandle, field.textSelectHandleLeft, field.textSelectHandleRight)) {
            mark?.mutate()?.setTint(accent)
        }
    }

    private fun colour(field: TextInputLayout) {
        field.setBoxStrokeColorStateList(
            ColorStateList(arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()), intArrayOf(accent, quiet))
        )
        field.defaultHintTextColor = ColorStateList.valueOf(quietText)
        field.hintTextColor = ColorStateList.valueOf(quietText)
        field.cursorColor = ColorStateList.valueOf(accent)
        field.setStartIconTintList(ColorStateList.valueOf(quietText))
        field.setEndIconTintList(ColorStateList.valueOf(quietText))
    }

    companion object {
        private const val RIPPLE = 0x33
        private const val SELECTION = 0x55
        private const val REST_OF_THE_TRACK = 0x66

        /** All parts of [slider] have the one [colour], which can be read on what is behind it at every place of the slider. */
        fun colour(slider: Slider, colour: Int, ground: Int) {
            slider.thumbTintList = ColorStateList.valueOf(colour)
            slider.haloTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(colour, RIPPLE))
            slider.trackActiveTintList = ColorStateList.valueOf(colour)
            slider.trackInactiveTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(colour, REST_OF_THE_TRACK))
            slider.tickActiveTintList = ColorStateList.valueOf(ground)
            slider.tickInactiveTintList = ColorStateList.valueOf(colour)
        }
    }
}
