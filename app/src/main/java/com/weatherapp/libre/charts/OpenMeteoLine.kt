// The line for Open-Meteo, whose server refuses more than a few requests together: one at a time, those of the archive after all others.
package com.weatherapp.libre.charts

import com.weatherapp.libre.net.OpenMeteoTraffic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class OpenMeteoLine {

    private val turn = Mutex()
    private val expected = MutableStateFlow(0)

    /** Around all that a part wants of the forecast services, from before its first request on: until it ends the archive waits. */
    suspend fun <T> expecting(work: suspend () -> T): T {
        expected.update { it + 1 }
        try {
            return work()
        } finally {
            expected.update { it - 1 }
        }
    }

    val inTurn = object : Turn {
        override suspend fun <T> take(send: suspend () -> T): T = turn.withLock { send() }
    }

    /** For a heavy request: it is sent when nobody else wants anything, the main page neither. */
    val last = object : Turn {
        override suspend fun <T> take(send: suspend () -> T): T {
            while (true) {
                OpenMeteoTraffic.awaitNone()
                expected.first { it == 0 }
                if (!OpenMeteoTraffic.isUnderWay && turn.tryLock()) {
                    try {
                        return send()
                    } finally {
                        turn.unlock()
                    }
                }
                turn.withLock { }
            }
        }
    }
}
