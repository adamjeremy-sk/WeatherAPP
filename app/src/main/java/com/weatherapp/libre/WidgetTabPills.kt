// Fills the location tab pills of the 4x2 and 4x1 widgets: name, colours, screen reader description and tap action.
package com.weatherapp.libre

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.weatherapp.theme.ColorPalette

private val pillFrameIds = intArrayOf(R.id.btn_widget_tab_0, R.id.btn_widget_tab_1, R.id.btn_widget_tab_2, R.id.btn_widget_tab_3)
private val pillBgIds = intArrayOf(R.id.iv_pill_bg_0, R.id.iv_pill_bg_1, R.id.iv_pill_bg_2, R.id.iv_pill_bg_3)
private val pillTextIds = intArrayOf(R.id.tv_pill_text_0, R.id.tv_pill_text_1, R.id.tv_pill_text_2, R.id.tv_pill_text_3)

fun bindTabPills(
    context: Context,
    remoteViews: RemoteViews,
    locationPreferences: LocationPreferences,
    palette: ColorPalette,
    appWidgetId: Int,
    providerComponent: ComponentName,
    activeTab: Int
) {
    val tabCount = locationPreferences.getTabCount()
    for (i in 0 until 4) {
        if (i < tabCount) {
            val tabLoc = locationPreferences.getTabLocation(i)
            val isSelected = (i == activeTab)

            remoteViews.setTextViewText(pillTextIds[i], tabLoc.name)
            remoteViews.setViewVisibility(pillFrameIds[i], View.VISIBLE)
            // Set on every tab: a redraw reuses the views, so an old "selected" must be overwritten.
            val description = if (isSelected) context.getString(R.string.cd_widget_tab_selected, tabLoc.name) else tabLoc.name
            remoteViews.setContentDescription(pillFrameIds[i], description)

            val pillBgColor = if (isSelected) palette.primary else palette.surfaceCardSecondary
            remoteViews.setInt(pillBgIds[i], "setColorFilter", pillBgColor)

            val pillTextColor = if (isSelected) {
                if (ColorUtils.calculateLuminance(palette.primary) > 0.5) Color.BLACK else Color.WHITE
            } else {
                palette.textSecondary
            }
            remoteViews.setTextColor(pillTextIds[i], pillTextColor)

            val switchIntent = Intent().apply {
                component = providerComponent
                action = WeatherWidgetProvider.ACTION_WIDGET_SWITCH_TAB
                data = Uri.parse("weatherwidget://tab/$appWidgetId/$i")
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(WeatherWidgetProvider.EXTRA_TAB_INDEX, i)
            }

            val switchPendingIntent = PendingIntent.getBroadcast(
                context,
                (appWidgetId * 100) + i,
                switchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            remoteViews.setOnClickPendingIntent(pillFrameIds[i], switchPendingIntent)
        } else {
            remoteViews.setViewVisibility(pillFrameIds[i], View.GONE)
        }
    }
}
