// Counts the forecast requests to Open-Meteo that are under way, so that a heavy request can wait for them.
package com.weatherapp.libre.net

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

object OpenMeteoTraffic {
    private val underWay = MutableStateFlow(0)

    val isUnderWay: Boolean get() = underWay.value > 0

    suspend fun <T> counted(request: suspend () -> T): T {
        underWay.update { it + 1 }
        try {
            return request()
        } finally {
            underWay.update { it - 1 }
        }
    }

    /** Returns when none is under way. */
    suspend fun awaitNone() {
        underWay.first { it == 0 }
    }
}
