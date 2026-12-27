// Makes the list of recent places from what is saved, each place once, under its newest name.
package com.weatherapp.libre

import kotlin.math.abs

/** About 10 metres: more than a coordinate loses as a Float, and far less than the 0.003 between the nearest two recorded places. */
private const val SAME_PLACE_DEGREES = 0.0001

/** The app itself gives the ids up to this one, also to a tab that was saved without an id; those after it are the place search's. */
private const val LAST_ID_OF_THE_APP = 1006L

private const val MOST_PLACES = 4

/** About 10 kilometres: the app's own cities are up to 3 from where the place search has them, and have other ids. */
private const val SAME_NAME_DEGREES = 0.1

/**
 * Whether two saved places are one: by the coordinates or the id of the place search, since the name depends on the
 * language; and two with the same shown name when they are near each other.
 */
internal fun isSamePlace(a: LocationItem, b: LocationItem): Boolean =
    (a.id == b.id && a.id > LAST_ID_OF_THE_APP) || areWithin(SAME_PLACE_DEGREES, a, b) ||
        (a.displayName.equals(b.displayName, ignoreCase = true) && areWithin(SAME_NAME_DEGREES, a, b))

private fun areWithin(degrees: Double, a: LocationItem, b: LocationItem): Boolean =
    abs(a.latitude - b.latitude) <= degrees && abs(a.longitude - b.longitude) <= degrees

/** [default] first, then those of [saved], which has the newest first, and [lastUsed] if there is room. */
internal fun recentPlaces(default: LocationItem, saved: List<LocationItem>, lastUsed: LocationItem): List<LocationItem> {
    val places = mutableListOf(saved.find { isSamePlace(it, default) } ?: default)
    for (place in saved + lastUsed) if (places.none { isSamePlace(it, place) }) places.add(place)
    return places.take(MOST_PLACES)
}
