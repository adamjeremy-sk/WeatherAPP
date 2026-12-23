// The colour of a settings screen's title on its header: black or white, whichever reads on that background.
package com.weatherapp.libre.settings

import android.graphics.Color

internal fun getAaaTitleColor(bgColor: Int): Int {
    val r = Color.red(bgColor) / 255.0
    val g = Color.green(bgColor) / 255.0
    val b = Color.blue(bgColor) / 255.0

    val rs = if (r <= 0.03928) r / 12.92 else Math.pow((r + 0.055) / 1.055, 2.4)
    val gs = if (g <= 0.03928) g / 12.92 else Math.pow((g + 0.055) / 1.055, 2.4)
    val bs = if (b <= 0.03928) b / 12.92 else Math.pow((b + 0.055) / 1.055, 2.4)

    val luminance = 0.2126 * rs + 0.7152 * gs + 0.0722 * bs
    return if (luminance > 0.4) Color.BLACK else Color.WHITE
}
