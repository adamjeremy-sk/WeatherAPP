// Remembers that a chart was tapped once, after which the hint to do so is no longer needed under it.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.charts.ChartStore

/** In the folder of the charts, not among the settings: with the cache the hint comes back. Not for the main thread. */
class ChartHint(private val store: ChartStore) {

    fun wasFollowed(): Boolean = store.read(NAME) != null

    fun follow() = store.write(NAME, "")

    private companion object {
        /** Without the dot that the names of the places' files have, so that it stays when a place goes. */
        const val NAME = "tapped-once"
    }
}
