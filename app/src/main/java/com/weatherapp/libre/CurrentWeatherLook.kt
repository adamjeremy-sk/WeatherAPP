// Gives the current weather, which stands on the page itself, the colours of the theme: the globe, the texts, the icons and the thin lines.
package com.weatherapp.libre

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.theme.ColorPalette

fun colourCurrentWeather(binding: ActivityMainBinding, palette: ColorPalette) {
    binding.globe.setColours(palette.globe)
    colourContent(binding.layoutCurrentWeather, palette)
    binding.tvPlaceTime.setTextColor(palette.textPrimary)
    colourOne(binding.cardHighTemp, palette.tempHigh, palette)
    colourOne(binding.cardLowTemp, palette.tempLow, palette)
}

/** For a view whose ground is a shape with a frame. */
fun View.colourGround(fill: Int, palette: ColorPalette) {
    (background.mutate() as GradientDrawable).apply {
        setColor(fill)
        setStroke(resources.getDimensionPixelSize(R.dimen.cell_stroke), palette.dividerColor)
    }
}

/** A value is bold and has the first colour of the text, what is around it the second. */
private fun colourContent(view: View, palette: ColorPalette) {
    if (view is LinedCells) view.lineColour = palette.dividerColor
    when {
        view is TextView -> view.setTextColor(readableOn(palette.background, if (view.typeface.isBold) palette.textPrimary else palette.textSecondary, palette.textPrimary))
        view is ImageView -> view.setColorFilter(palette.iconOnCard)
        view is ViewGroup -> (0 until view.childCount).forEach { colourContent(view.getChildAt(it), palette) }
        view.javaClass == View::class.java -> view.setBackgroundColor(palette.dividerColor)
    }
}

/** All of [part] in [colour]: the high and the low of the day. */
private fun colourOne(part: ViewGroup, colour: Int, palette: ColorPalette) {
    for (view in (0 until part.childCount).map(part::getChildAt)) when (view) {
        is TextView -> view.setTextColor(readableOn(palette.background, colour, palette.textPrimary))
        is ImageView -> view.setColorFilter(readableOn(palette.background, colour, palette.textPrimary, CONTROL_CONTRAST))
    }
}
