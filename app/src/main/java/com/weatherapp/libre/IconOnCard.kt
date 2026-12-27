// The one rule for the colour of a condition icon on a card, in the app and on the widgets.
package com.weatherapp.libre

import androidx.core.graphics.ColorUtils
import com.weatherapp.theme.ColorPalette

/** What WCAG 2.1 (1.4.11) asks of a picture that carries meaning. */
private const val LEAST_CONTRAST = 3.0

/**
 * [ColorPalette.brandPrimary] where it has 3:1 against both kinds of card, else [ColorPalette.textSecondary]: the icon
 * of the current weather stands on [ColorPalette.surfaceCardSecondary] or on [ColorPalette.surfaceCard].
 */
val ColorPalette.iconOnCard: Int
    get() {
        val isSeen = listOf(surfaceCard, surfaceCardSecondary)
            .all { ColorUtils.calculateContrast(brandPrimary, it) >= LEAST_CONTRAST }
        return if (isSeen) brandPrimary else textSecondary
    }
