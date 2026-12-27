// The colours of the home-screen widgets for the chosen theme source, shared by the widgets and the preview in their settings.
package com.weatherapp.libre

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

/**
 * The palette for the phone's light look and the one for its dark look. They differ only for the "system" theme
 * source; every colour goes to the widget in both, so the launcher switches them without a redraw by the app.
 */
class WidgetPalettes(private val day: ColorPalette, private val night: ColorPalette, private val followsPhone: Boolean) {

    /** The palette the launcher shows now. The phone's setting, not the app's own light or dark choice. */
    fun forPhone(): ColorPalette {
        val uiMode = Resources.getSystem().configuration.uiMode
        return if (uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES) night else day
    }

    /** The natural light period, the moon phase and the selected tab. The light palette's primary is too pale for text. */
    fun accent(palette: ColorPalette): Int = if (followsPhone) palette.alertMinor else palette.primary

    fun selectedPillText(palette: ColorPalette): Int {
        val pill = accent(palette)
        val black = if (followsPhone) {
            ColorUtils.calculateContrast(Color.BLACK, pill) > ColorUtils.calculateContrast(Color.WHITE, pill)
        } else {
            ColorUtils.calculateLuminance(pill) > 0.5
        }
        return if (black) Color.BLACK else Color.WHITE
    }

    fun paint(remoteViews: RemoteViews, viewId: Int, method: String, color: (ColorPalette) -> Int) {
        remoteViews.setColorInt(viewId, method, color(day), color(night))
    }

    fun paintText(remoteViews: RemoteViews, viewId: Int, color: (ColorPalette) -> Int) {
        paint(remoteViews, viewId, "setTextColor", color)
    }
}

fun widgetPalettes(context: Context, widgetPrefs: WidgetPreferences, locationPreferences: LocationPreferences): WidgetPalettes {
    val mode = when (widgetPrefs.getWidgetThemeSource()) {
        WidgetPreferences.WIDGET_THEME_SOURCE_FOLLOW -> locationPreferences.getSavedThemeMode()
        WidgetPreferences.WIDGET_THEME_SOURCE_CUSTOM -> {
            val customMode = widgetPrefs.getWidgetCustomThemeMode()
            if (customMode == WidgetPreferences.WIDGET_THEME_UNSET) locationPreferences.getSavedThemeMode() else customMode
        }
        else -> return WidgetPalettes(BoutiqueThemeEngine.LIGHT_PALETTE, BoutiqueThemeEngine.DARK_PALETTE, followsPhone = true)
    }
    val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.resolveEffectiveTheme(mode, context))
    return WidgetPalettes(palette, palette, followsPhone = false)
}

/** Colours everything on a widget but the location tabs, which [bindTabPills] colours. */
fun bindWidgetColors(remoteViews: RemoteViews, layoutId: Int, palettes: WidgetPalettes, opacityPercent: Int) {
    val alpha = ((opacityPercent.coerceIn(1, 100) * 255) / 100).coerceIn(0, 255)
    palettes.paint(remoteViews, R.id.iv_widget_bg, "setColorFilter") { it.surfaceCard }
    remoteViews.setInt(R.id.iv_widget_bg, "setImageAlpha", alpha)

    palettes.paint(remoteViews, R.id.iv_widget_condition_icon, "setColorFilter") { it.iconOnCard }
    palettes.paintText(remoteViews, R.id.tv_widget_temp) { it.textPrimary }
    palettes.paintText(remoteViews, R.id.tv_widget_natural_light_period, palettes::accent)
    palettes.paintText(remoteViews, R.id.tv_widget_moon_phase, palettes::accent)

    val secondary = mutableListOf(
        R.id.tv_widget_condition, R.id.tv_widget_high_low, R.id.tv_widget_sunrise, R.id.tv_widget_sunset,
        R.id.tv_widget_moonrise, R.id.tv_widget_moonset
    )
    if (layoutId == R.layout.widget_layout_2x1) {
        secondary += R.id.tv_widget_moon_stage
    }
    if (layoutId == R.layout.widget_layout_4x2) {
        // The box drawable is translucent and the filter keeps its alpha.
        palettes.paint(remoteViews, R.id.iv_feature_bg, "setColorFilter") { it.textSecondary }
        secondary += listOf(
            R.id.tv_widget_lunar_timings, R.id.tv_widget_dark_sky_period, R.id.tv_widget_night_vis, R.id.tv_widget_solunar
        )
    }
    for (id in secondary) {
        palettes.paintText(remoteViews, id) { it.textSecondary }
    }
}
