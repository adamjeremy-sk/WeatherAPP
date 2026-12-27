// Writes two times that share a line of a widget: side by side, or under each other when they are written with AM and PM.
package com.weatherapp.libre

import android.view.View
import android.widget.RemoteViews

/**
 * With [isStacked] both go into the view of the first, on two lines. Every property is set each time, because a widget
 * that is drawn again keeps what was not. A null text: there is no such time.
 */
fun RemoteViews.setTimePair(first: Int, second: Int, firstText: String?, secondText: String?, isStacked: Boolean) {
    val stacked = isStacked && firstText != null && secondText != null
    // Unbroken: in a narrow column a time is cut at its end and does not push the second one out
    val shownFirst = if (stacked) "${unbroken(firstText.orEmpty())}\n${unbroken(secondText.orEmpty())}" else firstText
    val shownSecond = secondText.takeUnless { stacked }
    setInt(first, "setMaxLines", if (stacked) 2 else 1)
    for ((id, text) in listOf(first to shownFirst, second to shownSecond)) {
        if (text != null) setTextViewText(id, text)
        setViewVisibility(id, if (text != null) View.VISIBLE else View.GONE)
    }
}
