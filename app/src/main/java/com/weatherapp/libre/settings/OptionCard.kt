// A selectable row of a settings screen: a card with a radio mark, a title and a description.
package com.weatherapp.libre.settings

import com.weatherapp.libre.WholeWordsTextView
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.RadioButton
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.weatherapp.theme.ColorPalette

internal fun optionCard(
    activity: AppCompatActivity,
    title: String,
    description: String,
    isSelected: Boolean,
    palette: ColorPalette
): MaterialCardView {
    val density = activity.resources.displayMetrics.density
    val card = MaterialCardView(activity).apply {
        radius = 12 * density
        strokeWidth = (1 * density).toInt()
        strokeColor = palette.dividerColor
        setCardBackgroundColor(palette.surfaceCard)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, 0, 0, (10 * density).toInt())
        layoutParams = lp
    }

    val row = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding((16 * density).toInt(), (14 * density).toInt(), (16 * density).toInt(), (14 * density).toInt())
    }

    val rb = RadioButton(activity).apply {
        isChecked = isSelected
        isClickable = false
        isFocusable = false
    }

    val col = optionText(activity, title, description, palette)

    row.addView(rb)
    row.addView(col)
    card.addView(row)
    return card
}

private fun optionText(activity: AppCompatActivity, title: String, description: String, palette: ColorPalette): LinearLayout {
    val density = activity.resources.displayMetrics.density
    val col = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
        lp.setMargins((12 * density).toInt(), 0, 0, 0)
        layoutParams = lp
    }

    val titleTv = WholeWordsTextView(activity).apply {
        text = title
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setTextColor(palette.textPrimary)
    }

    val descTv = WholeWordsTextView(activity).apply {
        text = description
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(palette.textSecondary)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, (2 * density).toInt(), 0, 0)
        layoutParams = lp
    }

    col.addView(titleTv)
    col.addView(descTv)
    return col
}
