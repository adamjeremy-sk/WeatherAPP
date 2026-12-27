// Leaves out the less important parts of a widget where its letters are too large for its size, and gives long texts room, so that nothing is cut.
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import kotlin.math.abs

/** How wide and high in dp a widget usually is on a phone held upright, at least: 73 n - 16 by 118 m - 16 for n columns and m rows. */
private val usualSizes = mapOf(
    R.layout.widget_layout_4x2 to (276 to 220),
    R.layout.widget_layout_4x1 to (276 to 102),
    R.layout.widget_layout_2x1 to (130 to 102)
)

/**
 * How large the letters are for the room of the widget: 1 for the usual letters at the usual size, 2 for letters twice as
 * large or a widget half as wide or high. A launcher that does not tell the size counts as one with the usual size.
 */
fun crowding(context: Context, manager: AppWidgetManager, appWidgetId: Int, layoutId: Int): Float {
    val (usualWidth, usualHeight) = usualSizes[layoutId] ?: return 1f
    val options = manager.getAppWidgetOptions(appWidgetId)
    val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: usualWidth
    val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: usualHeight
    return context.resources.configuration.fontScale / minOf(width.toFloat() / usualWidth, height.toFloat() / usualHeight)
}

/**
 * The temperature, the weather and the high and low always stay. Of the smallest widget the Moon's name and the natural
 * light go first, then the times of the Sun and the Moon; of the others the times of the Sun and all of the Moon's column.
 */
fun RemoteViews.leaveOutWhatHasNoRoom(layoutId: Int, crowding: Float) {
    val hasRoomForTimes = crowding < CROWDED
    val hasRoomForTheMoon = if (layoutId == R.layout.widget_layout_2x1) crowding < 1.2f else hasRoomForTimes
    setViewVisibility(R.id.layout_widget_times, if (hasRoomForTimes) View.VISIBLE else View.GONE)
    setViewVisibility(R.id.layout_widget_moon, if (hasRoomForTheMoon) View.VISIBLE else View.GONE)
}

/**
 * The weather in words. On the wide widgets it has a third of the width, while the Moon stands there too: a long one has two lines. The break
 * is written into the text, so that a word that is too wide makes the letters smaller and is not broken.
 */
fun RemoteViews.setCondition(layoutId: Int, text: String, crowding: Float) {
    val hasAThird = layoutId != R.layout.widget_layout_2x1 && crowding < CROWDED
    val hasTwoLines = hasAThird && text.length > LONGEST_CONDITION_ON_A_LINE && ' ' in text
    val middle = text.indices.filter { text[it] == ' ' }.minByOrNull { abs(it - text.length / 2) }
    setTextViewText(R.id.tv_widget_condition, if (hasTwoLines && middle != null) text.replaceRange(middle, middle + 1, "\n") else text)
    setInt(R.id.tv_widget_condition, "setMaxLines", if (hasTwoLines) 2 else 1)
    if (layoutId != R.layout.widget_layout_2x1) {
        setViewLayoutHeight(R.id.tv_widget_condition, if (hasTwoLines) 2 * LINE_SP else LINE_SP, TypedValue.COMPLEX_UNIT_SP)
    }
}

/** The natural light of now. "Midnight sun" and "Polar night" are too long beside the Moon's percentage in some languages: that gives way. */
fun RemoteViews.setNaturalLight(layoutId: Int, name: String?) {
    val isAlone = name.orEmpty().length > LONGEST_LIGHT_BESIDE_THE_MOON
    if (name != null) setTextViewText(R.id.tv_widget_natural_light_period, name)
    setViewVisibility(R.id.tv_widget_natural_light_period, if (name != null) View.VISIBLE else View.GONE)
    setViewVisibility(R.id.tv_widget_moon_phase, if (isAlone) View.GONE else View.VISIBLE)
    val side = if (isAlone && layoutId == R.layout.widget_layout_2x1) Gravity.CENTER_HORIZONTAL else Gravity.END
    setInt(R.id.tv_widget_natural_light_period, "setGravity", side or Gravity.CENTER_VERTICAL)
}

/** From this [crowding] on the times and the Moon are left out. */
private const val CROWDED = 1.6f

private const val LONGEST_CONDITION_ON_A_LINE = 16
private const val LONGEST_LIGHT_BESIDE_THE_MOON = 15

/** The height of a `WidgetLine`. */
private const val LINE_SP = 13.5f
