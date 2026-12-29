// Lets a part of the charts be read from what is stored alone, when a service did not answer, and notes how old that is.
package com.weatherapp.libre.charts

import java.io.IOException
import java.time.Instant
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** In the context of a call nothing is asked for: it gets what is stored, also what is due again. */
class StoredOnly : AbstractCoroutineContextElement(Key) {

    /** When the oldest of the files that were read was last brought up to date. */
    var asOf: Instant? = null
        private set

    /** Whether something is not stored or is due again, so that without this there would be a request. */
    var isDue: Boolean = false
        private set

    fun note(fetchedAt: List<Instant>, isDue: Boolean) {
        if (isDue) this.isDue = true
        val newest = fetchedAt.maxOrNull() ?: throw IOException("Nothing is stored")
        asOf = minOf(asOf ?: newest, newest)
    }

    companion object Key : CoroutineContext.Key<StoredOnly>
}
