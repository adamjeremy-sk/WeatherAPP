// Gives the hero part and the tiles of the current weather the look of the rows of the main page, in the colours of the theme.
package com.weatherapp.libre

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.theme.ColorPalette

fun colourCurrentWeather(binding: ActivityMainBinding, palette: ColorPalette) {
    colourPart(binding.layoutHeroSection, palette.surfaceCard, palette.iconOnCard, palette)
    val tiles = binding.root.findViewById<ViewGroup>(R.id.layoutWeatherDetailsContainer)
    for (tile in (0 until tiles.childCount).map(tiles::getChildAt)) when (tile.id) {
        R.id.cardHighTemp -> colourPart(tile, palette.tempHighBg, palette.tempHigh, palette, textColour = palette.tempHigh)
        R.id.cardLowTemp -> colourPart(tile, palette.tempLowBg, palette.tempLow, palette, textColour = palette.tempLow)
        else -> colourPart(tile, palette.surfaceCard, palette.iconOnCard, palette)
    }
}

/** For a view whose ground is a shape with a frame. */
fun View.colourGround(fill: Int, palette: ColorPalette) {
    (background.mutate() as GradientDrawable).apply {
        setColor(fill)
        setStroke(resources.getDimensionPixelSize(R.dimen.cell_stroke), palette.dividerColor)
    }
}

/** The value of a part is bold and has the first colour of the text, what is around it the second; or all has [textColour]. */
private fun colourPart(part: View, fill: Int, iconColour: Int, palette: ColorPalette, textColour: Int? = null) {
    part.colourGround(fill, palette)
    colourContent(part, fill, iconColour, palette, textColour)
}

private fun colourContent(view: View, fill: Int, iconColour: Int, palette: ColorPalette, textColour: Int?) {
    when (view) {
        is TextView -> {
            val colour = textColour ?: if (view.typeface.isBold) palette.textPrimary else palette.textSecondary
            view.setTextColor(readableOn(fill, colour, palette.textPrimary))
        }
        is ImageButton -> view.setColorFilter(readableOn(fill, iconColour, palette.textPrimary, CONTROL_CONTRAST))
        is ImageView -> view.setColorFilter(iconColour)
        is ViewGroup -> (0 until view.childCount).forEach { colourContent(view.getChildAt(it), fill, iconColour, palette, textColour) }
    }
}
