// The one rule for the colour of an icon on a card or on the page, in the app and on the widgets.
package com.weatherapp.libre

import androidx.core.graphics.ColorUtils
import com.weatherapp.theme.ColorPalette

/**
 * [ColorPalette.brandPrimary] where it has 3:1 against both kinds of card, else [ColorPalette.textSecondary]: the icon
 * of the current weather stands on [ColorPalette.surfaceCardSecondary] or on [ColorPalette.surfaceCard].
 */
val ColorPalette.iconOnCard: Int
    get() {
        val isSeen = listOf(surfaceCard, surfaceCardSecondary)
            .all { ColorUtils.calculateContrast(brandPrimary, it) >= CONTROL_CONTRAST }
        return if (isSeen) brandPrimary else textSecondary
    }
