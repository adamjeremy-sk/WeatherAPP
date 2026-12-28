// Lets several services answer for one part of the charts, each for itself: one that fails takes only its own values away.
package com.weatherapp.libre.charts

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import java.io.IOException

internal class Answers {

    private var failure: Exception? = null
    private var hasNew = false

    /** Something is missing, or older than it could be. */
    val hasFailures: Boolean get() = failure != null

    /** What [get] gives; when its service does not answer, what is stored of it, else null. */
    suspend fun <T : Any> ask(get: suspend () -> T?): T? = try {
        get()?.also { hasNew = true }
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        note(e)
        stored(get)
    } catch (e: RuntimeException) {
        // An answer that is not what the service documents
        note(e)
        stored(get)
    }

    private fun note(e: Exception) {
        if (failure == null) failure = e
        Log.w("ChartsRepository", "A source of the charts failed (${e.javaClass.simpleName})")
    }

    private suspend fun <T : Any> stored(get: suspend () -> T?): T? {
        // Then it was already asked for what is stored
        if (currentCoroutineContext()[StoredOnly] != null) return null
        return try {
            withContext(StoredOnly()) { get() }
        } catch (e: IOException) {
            null
        }
    }

    /** Where a service failed and no other one had anything, the part has failed: what is old then comes with its age. */
    fun throwIfNothingCame() {
        if (!hasNew) failure?.let { throw it }
    }
}
