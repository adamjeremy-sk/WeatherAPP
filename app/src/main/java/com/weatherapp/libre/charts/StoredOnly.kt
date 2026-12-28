// Lets a part of the charts be read from what is stored alone, when a service did not answer, and notes how old that is.
package com.weatherapp.libre.charts

import java.io.IOException
import java.time.Instant
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** In the context of a call nothing is asked for: [DayCache] gives what it has, also what is due again. */
class StoredOnly : AbstractCoroutineContextElement(Key) {

    /** When the oldest of the files that were read was last brought up to date. */
    var asOf: Instant? = null
        private set

    fun note(fetchedAt: List<Instant>) {
        val newest = fetchedAt.maxOrNull() ?: throw IOException("Nothing is stored")
        asOf = minOf(asOf ?: newest, newest)
    }

    companion object Key : CoroutineContext.Key<StoredOnly>
}
