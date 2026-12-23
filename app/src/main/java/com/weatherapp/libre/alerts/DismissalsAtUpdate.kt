// Tells which dismissals of warnings outlive an update of the app: those whose warning is still stored for their place.
package com.weatherapp.libre.alerts

import android.content.Context
import com.weatherapp.libre.alerts.cache.GlobalAlertCache

/**
 * The stored warnings are read once, when this is made. A dismissal is named here as in its settings key, without the
 * prefix: `<lat>_<lon>_<id>`, with the coordinates written as in [GlobalAlertCache.cacheKey].
 */
class DismissalsAtUpdate(context: Context) {

    private val idsByPlace: Map<String, Set<String>?> =
        GlobalAlertCache.storedIds(context).mapKeys { (key, _) -> key.removePrefix(GlobalAlertCache.ENTRY_PREFIX) + "_" }

    /** Also when the place's entry is damaged: what it held is not known. */
    fun isKept(dismissal: String): Boolean =
        idsByPlace.any { (place, ids) -> dismissal.startsWith(place) && (ids == null || dismissal.removePrefix(place) in ids) }
}
