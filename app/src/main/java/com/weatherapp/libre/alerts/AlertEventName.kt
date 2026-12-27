// The name of a warning as the app shows it.
package com.weatherapp.libre.alerts

import android.content.Context
import com.weatherapp.libre.R

/** Stands in an alert for the name of its event when the service sent none. A name for the code: [eventNameShown] has the words for it. */
internal const val NO_EVENT_NAME = "Weather Alert"

/** What the service calls the event [stored] in an alert or in the log, or words of the app's own when it has no name. */
internal fun eventNameShown(context: Context, stored: String): String =
    if (stored == NO_EVENT_NAME) context.getString(R.string.alert_event_unnamed) else stored
