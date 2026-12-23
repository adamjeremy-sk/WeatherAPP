package com.weatherapp.libre.alerts.providers

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateAlertReader
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateApi
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateAttempts
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateClient
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateCountryListings
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailMemo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateEndings
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateListing
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateListingClient
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateListingMerge
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateListingStore
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLiveLinks
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLocationCheck
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateReplacements
import com.weatherapp.libre.alerts.routing.AlertProviderRouter
import com.weatherapp.libre.alerts.utils.CountryCodeMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.Locale

/**
 * Official warnings of European countries, from MeteoGate: lists the warnings of the location's country, then
 * keeps those whose exact area holds the location.
 *
 * [defaultApi] is called during a fetch, never at construction: if it throws, that must fail
 * one location, not the whole sync.
 * [detailMemo] keeps fetched warning details for a few hours; the default is shared by every
 * tab and sync of the process. [nowMillis] is the only clock. The listing of each country is kept in
 * [cacheDirectory]; a caller that passes its own [api] has none unless it passes one, so that made-up
 * warnings never reach the app's cache. [liveLinks] and [attempts] are shared by the tabs of a sync, like the memo.
 */
class MeteoAlarmProvider(
    private val api: MeteoGateApi? = null,
    private val defaultApi: () -> MeteoGateApi = { MeteoGateClient.api },
    private val detailMemo: MeteoGateDetailMemo = MeteoGateDetailMemo.shared,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val cacheDirectory: File? = if (api == null) MeteoGateListingStore.appCacheDirectory() else null,
    private val liveLinks: MeteoGateLiveLinks = MeteoGateLiveLinks.shared,
    private val phoneLanguage: () -> String = { Locale.getDefault().language },
    private val attempts: MeteoGateAttempts = if (api == null) MeteoGateAttempts.shared else MeteoGateAttempts()
) : AlertProvider {

    override val source: AlertSource = AlertSource.METEOALARM

    override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult {
        return try {
            val rawCountryCode = resolveCountryCode(location)
                ?: return AlertFetchResult.Success(emptyList())

            val targetCountryCode = if (rawCountryCode == "GB") "UK" else rawCountryCode

            if (!AlertProviderRouter.METEOALARM_COUNTRY_CODES.contains(targetCountryCode) &&
                !AlertProviderRouter.METEOALARM_COUNTRY_CODES.contains(rawCountryCode)) {
                return AlertFetchResult.Success(emptyList())
            }

            val meteoGateApi = api ?: defaultApi()
            syncLock.withLock { alertsAt(location, targetCountryCode, meteoGateApi) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AlertFetchResult.Failure(e)
        }
    }

    /** Success with the alerts found; Failure when none was found and something could not be fetched or read. */
    private suspend fun alertsAt(location: LocationItem, country: String, meteoGateApi: MeteoGateApi): AlertFetchResult {
        val now = nowMillis()
        val listings = MeteoGateCountryListings(
            MeteoGateListingClient(meteoGateApi), MeteoGateListingStore(cacheDirectory),
            MeteoGateListingMerge(liveLinks, detailMemo), attempts, nowMillis
        )
        suspend fun check(listing: MeteoGateListing) = MeteoGateLocationCheck(
            meteoGateApi, detailMemo, liveLinks, location.latitude, location.longitude, now
        ).check(listing)

        var current = listings.current(country, now)
        var checked = check(current.listing)
        if (checked.needsFreshLinks && !current.isFull) {
            current = listings.listInFull(country, now, checked.listing)
            checked = check(current.listing)
        } else if (!current.isFull) {
            suspend fun recheck() {
                val sent = checked.hits.mapNotNull { hit -> MeteoGateReplacements.sentAt(hit.message)?.toEpochMilli() }
                listings.recheck(country, checked.listing, sent, now)?.let { checked = check(it) }
            }
            recheck()
            if (current.failure == null) listings.seekSuccessors(country, checked, now)?.let {
                current = it
                checked = check(it.listing)
                recheck()
            }
        }
        if (checked.listing != current.listing) listings.keep(country, checked.listing)

        fun read(hits: List<MeteoGateLocationCheck.Hit>, areEnded: Boolean) = hits.mapNotNull { hit ->
            MeteoGateAlertReader.read(hit.message, hit.areas, location, phoneLanguage(), now, areEnded)
                ?.let {
                    MeteoGateEndings.Entry(
                        hit.alertId, it, hit.message,
                        listedMillis = hit.areas.mapNotNull { area -> area.listedMillis }.minOrNull(),
                        endedMillis = hit.areas.mapNotNull { area -> area.endedMillis }.minOrNull()
                    )
                }
        }.distinctBy { it.alert.id }
        val failure = current.failure ?: checked.failure
        val alerts = MeteoGateEndings.combine(
            read(checked.hits, areEnded = false), read(checked.ended, areEnded = true), checked.successors,
            isIncomplete = failure != null, hasEarlier = current.hasEarlier
        )
        return if (alerts.isEmpty() && failure != null) AlertFetchResult.Failure(failure) else AlertFetchResult.Success(alerts)
    }

    private fun resolveCountryCode(location: LocationItem): String? {
        val directCode = location.countryCode?.trim()
        if (!directCode.isNullOrBlank()) {
            return directCode.uppercase(Locale.US)
        }

        val countryName = location.country?.trim()
        if (!countryName.isNullOrBlank()) {
            if (countryName.length == 2 && countryName.all { it.isLetter() }) {
                return countryName.uppercase(Locale.US)
            }
            val mappedCode = CountryCodeMapper.getIsoCodeForCountryName(countryName)
            if (!mappedCode.isNullOrBlank()) {
                return mappedCode.uppercase(Locale.US)
            }
        }

        return null
    }

    private companion object {
        /** One location at a time, so that two syncs at once share one listing instead of each making its own. */
        val syncLock = Mutex()
    }
}
