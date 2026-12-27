// Writes two times that belong together on a widget, each on its own line, and leaves out the one that there is not.
package com.weatherapp.libre

import android.view.View
import android.widget.RemoteViews

/** A null text: there is no such time. The visibility is set each time, because a widget that is drawn again keeps it. */
fun RemoteViews.setTimePair(first: Int, second: Int, firstText: String?, secondText: String?) {
    for ((id, text) in listOf(first to firstText, second to secondText)) {
        if (text != null) setTextViewText(id, text)
        setViewVisibility(id, if (text != null) View.VISIBLE else View.GONE)
    }
}
