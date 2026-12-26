// Official alerts for places in the United States and its territories, from the National Weather Service (NWS).
package com.weatherapp.libre.alerts.providers.nws

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.io.IOException
import java.time.Clock

/**
 * One request with the coordinates of the place; the service finds the zones and shapes that hold it.
 *
 * [heldAlerts] gives the alerts that the phone holds for a place, those that expired in this sync too: a listing says only what
 * is in force, so what has ended is what is held and not listed ([NwsChains]). [waitBeforeAskingAgain] is the pause before an
 * empty listing is asked for once more; it gets its milliseconds.
 */
class NwsProvider(
    private val heldAlerts: (LocationItem) -> List<UnifiedAlert>,
    httpClient: OkHttpClient = NwsClient.newHttpClient(),
    private val clock: Clock = Clock.systemUTC(),
    private val waitBeforeAskingAgain: suspend (Long) -> Unit = { delay(it) }
) : AlertProvider {

    override val source: AlertSource = AlertSource.NWS

    private val client = NwsClient(httpClient)

    override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult = try {
        var listing = client.listing(location.latitude, location.longitude)
        // One empty answer by mistake would end every warning, and the next listing would announce them all again.
        if (listing.isEmpty && held(location).any { GlobalAlertCache.isAlertActive(it.expires, clock.instant()) }) {
            waitBeforeAskingAgain(PAUSE_MILLIS)
            listing = client.listing(location.latitude, location.longitude, isFresh = true)
        }
        val now = clock.instant()
        val inForce = listing.messages.mapNotNull { NwsAlertReader.read(it, location, now) }
        if (inForce.isEmpty() && !listing.isComplete) throw IOException("No alert in the list could be read")
        AlertFetchResult.Success(NwsChains.combine(inForce, held(location), listing.isComplete))
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        AlertFetchResult.Failure(e)
    } catch (e: RuntimeException) {
        // Nothing here should throw one, but it would end the sync for the places of every other service too.
        AlertFetchResult.Failure(e)
    }

    /** Without the made-up alerts of the test menu, which no listing has. */
    private fun held(location: LocationItem): List<UnifiedAlert> = heldAlerts(location).filter { it.source == AlertSource.NWS && !it.isTest }

    private companion object {
        /** Well over the 5 seconds for which the caches of the service may keep an answer ("max-age=5, s-maxage=5", seen 2026-12-24). */
        const val PAUSE_MILLIS = 12_000L
    }
}
