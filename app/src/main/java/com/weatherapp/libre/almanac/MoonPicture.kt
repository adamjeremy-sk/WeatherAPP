// The moon of a lunar calendar row: the disc in a dark tone, on it the lit part in gold, and an outline.
package com.weatherapp.libre.almanac

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import androidx.annotation.DrawableRes
import androidx.core.graphics.ColorUtils
import com.weatherapp.libre.R
import com.weatherapp.libre.lunar.LunarPhaseCategory
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

/** The colours of the moon under one theme. */
data class MoonColours(val lit: Int, val dark: Int, val outline: Int)

/** WCAG 2.2, 1.4.11: the lit part against the dark part. */
private const val MINIMUM_CONTRAST = 3.0

/** The shape of the whole disc. The drawing of the new moon is that shape. */
@DrawableRes
private val WHOLE_DISC = R.drawable.ic_moon_new

/** The shape of the lit part, or null when nothing is lit. */
@DrawableRes
fun litPartOfMoon(phase: LunarPhaseCategory): Int? = when (phase) {
    LunarPhaseCategory.NEW -> null
    LunarPhaseCategory.WAXING_CRESCENT -> R.drawable.ic_moon_waxing_crescent
    LunarPhaseCategory.FIRST_QUARTER -> R.drawable.ic_moon_first_quarter
    LunarPhaseCategory.WAXING_GIBBOUS -> R.drawable.ic_moon_waxing_gibbous
    LunarPhaseCategory.FULL -> WHOLE_DISC // not ic_moon_full, which is a ring
    LunarPhaseCategory.WANING_GIBBOUS -> R.drawable.ic_moon_waning_gibbous
    LunarPhaseCategory.LAST_QUARTER -> R.drawable.ic_moon_last_quarter
    LunarPhaseCategory.WANING_CRESCENT -> R.drawable.ic_moon_waning_crescent
}

/**
 * One light gold under every theme, on the theme's divider colour or another dark tone of it, and
 * around the disc an outline in the secondary text colour, which shows the shape on every card.
 */
fun moonColours(palette: ColorPalette): MoonColours {
    val lit = BoutiqueThemeEngine.DARK_PALETTE.goldenHourPrimary
    val dark = listOf(palette.dividerColor, palette.backgroundLight).firstOrNull {
        ColorUtils.calculateLuminance(it) < ColorUtils.calculateLuminance(lit) &&
            ColorUtils.calculateContrast(lit, it) >= MINIMUM_CONTRAST
    } ?: palette.textPrimary
    return MoonColours(lit, dark, outline = palette.textSecondary)
}

fun moonPicture(context: Context, phase: LunarPhaseCategory, palette: ColorPalette): Drawable {
    val colours = moonColours(palette)
    fun layer(@DrawableRes shape: Int, colour: Int): Drawable =
        requireNotNull(context.getDrawable(shape)).mutate().apply { setTint(colour) }

    val disc = if (phase == LunarPhaseCategory.FULL) null else layer(WHOLE_DISC, colours.dark)
    val lit = litPartOfMoon(phase)?.let { layer(it, colours.lit) }
    val outline = layer(R.drawable.ic_moon_outline, colours.outline)
    return LayerDrawable(listOfNotNull(disc, lit, outline).toTypedArray())
}
