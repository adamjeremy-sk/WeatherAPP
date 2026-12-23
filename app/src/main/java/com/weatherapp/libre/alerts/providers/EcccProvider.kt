package com.weatherapp.libre.alerts.providers

import android.util.Log
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.CapXmlParser
import com.weatherapp.libre.alerts.HttpStatusException
import com.weatherapp.libre.alerts.errorName
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.CapAlert
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.net.await
import com.weatherapp.libre.net.sharedHttpClient
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit

class EcccProvider(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val memoStore: EcccMemoStore = DefaultEcccMemoStore,
    private val clock: Clock = Clock.systemUTC(),
    private val folderMemo: EcccFolderMemo = EcccFolderMemo(),
    private val phoneLanguage: () -> String = { Locale.getDefault().language }
) : AlertProvider {

    override val source: AlertSource = AlertSource.ECCC

    companion object {
        private val CAP_FILE_LINK = Regex("""href=["']([^"']+\.(?:cap|xml))["']""", RegexOption.IGNORE_CASE)
        private val HOUR_FOLDER_LINK = Regex("""href=["'](\d{2}/?)["']""")

        private fun defaultHttpClient(): OkHttpClient {
            return sharedHttpClient.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .callTimeout(60, TimeUnit.SECONDS)
                .build()
        }
    }

    override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult {
        return try {
            val region = EcccDatamart.regionOf(location) ?: return AlertFetchResult.Success(emptyList())
            val now = ZonedDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
            val failures = mutableListOf<Exception>()

            val capXmlUrls = try {
                collectCapXmlUrls(region, now, failures).distinctBy { it.substringAfterLast("/") }
            } finally {
                folderMemo.save(clock.instant())
            }
            val matchedAlerts = mutableListOf<UnifiedAlert>()
            val language = EcccAlertReader.textLanguage(phoneLanguage())
            val placeKey = "${region.memoOffice}_${location.latitude}_${location.longitude}_"
            fun memoPrefixIn(textLanguage: String) = "${EcccMemoStore.KEY_PREFIX}${textLanguage}_$placeKey"
            val memoPrefix = memoPrefixIn(language)

            for (capUrl in capXmlUrls) {
                val filename = capUrl.substringAfterLast("/")
                val memoKey = "$memoPrefix$filename"

                val cachedEntry = memoStore.get(memoKey)
                if (cachedEntry != null) {
                    if (cachedEntry.matched && cachedEntry.alert != null) {
                        if (matchedAlerts.none { it.id == cachedEntry.alert.id }) {
                            matchedAlerts.add(cachedEntry.alert)
                        }
                    }
                    continue
                }

                try {
                    // An unreadable file is not memoized, so the next sync reads it again.
                    val capAlert = readCapFile(capUrl) ?: continue

                    val alert = EcccAlertReader.read(capAlert, location, language)
                    memoStore.put(memoKey, EcccMemoEntry(matched = alert != null, alert = alert))
                    if (alert != null && matchedAlerts.none { it.id == alert.id }) matchedAlerts.add(alert)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failures.add(e)
                }
            }

            val firstFailure = failures.firstOrNull()
            if (firstFailure != null) {
                // "No alerts" may only be said when every folder and file could be read.
                if (matchedAlerts.isEmpty()) return AlertFetchResult.Failure(firstFailure)
                // The message that ended a warning may be in what could not be read: without it, the older
                // "in effect" message would bring the warning back. So what earlier syncs read takes part too, also in the
                // phone's former language, and what 0.9.0 read: its keys have no language, and its tests count no more.
                val remembered = (listOf(language) + EcccAlertReader.TEXT_LANGUAGES).flatMap { memoStore.matchedAlerts(memoPrefixIn(it)) } +
                    memoStore.matchedAlerts("${EcccMemoStore.KEY_PREFIX}$placeKey").filter { !it.isTest }
                for (known in remembered) if (matchedAlerts.none { it.id == known.id }) matchedAlerts.add(known)
                Log.w("EcccProvider", "ECCC sync incomplete: ${failures.size} request(s) failed, the first with ${errorName(firstFailure)}")
            }
            AlertFetchResult.Success(matchedAlerts)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AlertFetchResult.Failure(e)
        }
    }

    /** An answer of the server; [serverTime] is its Date header, [redirected] true when another address gave it. */
    private class Answer(val code: Int, val body: String?, val serverTime: Instant?, val redirected: Boolean)

    /** Asks for [url]; throws when there is no complete answer. */
    private suspend fun get(url: String): Answer = httpClient.newCall(Request.Builder().url(url).build()).await { response ->
        val serverTime = response.headers.getDate("Date")?.toInstant()
        Answer(response.code, response.body?.string(), serverTime, response.priorResponse != null)
    }

    /** The alert in the CAP file at [capUrl], shared between the tabs; null when the file cannot be read. */
    private suspend fun readCapFile(capUrl: String): CapAlert? {
        val askedAt = clock.instant()
        folderMemo.capFile(capUrl, askedAt)?.let { return it }
        val answer = get(capUrl)
        if (answer.code == 404) {
            // The listing that names the file is out of date: without this, every sync would fail while it is used.
            folderMemo.forgetFoldersWith(capUrl.substringAfterLast("/"), askedAt)
            folderMemo.save(askedAt)
        }
        if (answer.code !in 200..299) {
            throw HttpStatusException(answer.code)
        }
        return parseCapOrNull(answer.body)
            ?.also { folderMemo.putCapFile(capUrl, it, askedAt) }
    }

    /**
     * What the folder at [url] lists, nothing when it does not exist (404: nothing filed there); throws when it
     * cannot be read. [hourEnd] is the end of an hour folder's hour, null for a day folder.
     */
    private suspend fun listFolder(url: String, hourEnd: Instant? = null): EcccFolderListing {
        // The time before the request: a file may be filed while the answer is under way.
        val askedAt = clock.instant()
        folderMemo.listing(url, askedAt)?.let { return it }
        val answer = get(url)
        if (answer.code == 404) {
            return EcccFolderListing().also { folderMemo.share(url, it, askedAt) }
        }
        if (answer.code !in 200..299) {
            throw HttpStatusException(answer.code)
        }
        val page = answer.body.orEmpty()
        val listing = EcccFolderListing(
            files = CAP_FILE_LINK.findAll(page).map { it.groupValues[1] }.toList(),
            hours = HOUR_FOLDER_LINK.findAll(page).map { it.groupValues[1].removeSuffix("/") }.distinct().toList()
        )
        if (answer.code != 200) return listing
        folderMemo.share(url, listing, askedAt)
        // Remembered only when the hour is finished by both clocks: the phone's may run fast. A page from another
        // address, or one without the folder's title, may be a notice instead of the listing.
        if (hourEnd != null && !answer.redirected && isListingOf(url, page) &&
            answer.serverTime != null && EcccFolderMemo.isFinished(hourEnd, answer.serverTime)
        ) {
            folderMemo.remember(url, listing.files, hourEnd, askedAt)
        }
        return listing
    }

    /**
     * Whether [page] is the server's whole listing of [url]: its title is "Index of" and the path, without the last
     * slash, and it has its end, which a page cut short by a clean close has not.
     */
    private fun isListingOf(url: String, page: String): Boolean =
        "Index of ${URI(url).path.removeSuffix("/")}" in page && page.trimEnd().endsWith("</html>", ignoreCase = true)

    /** The alert in a CAP file, or null when the file is empty, cut off or unreadable. */
    private fun parseCapOrNull(xml: String?): CapAlert? {
        val capAlert = try {
            xml?.let { CapXmlParser.parse(it) }
        } catch (e: Exception) {
            Log.w("EcccProvider", "Failed to parse an ECCC CAP file (${errorName(e)})")
            null
        }
        if (capAlert == null) {
            Log.w("EcccProvider", "No alert could be read from an ECCC CAP file, the next sync tries again")
        }
        return capAlert
    }

    /** Lists the CAP files that may concern [region]; what could not be listed is added to [failures]. */
    private suspend fun collectCapXmlUrls(
        region: EcccDatamart.Region,
        now: ZonedDateTime,
        failures: MutableList<Exception>
    ): List<String> {
        val fileUrls = mutableListOf<String>()
        val cutoff = now.minusHours(24)

        val today = now.toLocalDate()
        val folders = listOf(today, today.minusDays(1)).flatMap { date ->
            EcccDatamart.folderUrls(region, date).map { date to it }
        }
        for ((date, regionUrl) in folders) {
            try {
                val dayFolder = listFolder(regionUrl)

                // Direct CAP/XML files in region directory (if any)
                for (path in dayFolder.files) {
                    val fullUrl = if (path.startsWith("http")) path else "$regionUrl${path.removePrefix("/")}"
                    fileUrls.add(fullUrl)
                }

                // Hourly subdirectories (e.g., "00/", "01/", ..., "23/")
                for (hh in dayFolder.hours) {
                    val hour = hh.toIntOrNull()?.takeIf { it in 0..23 } ?: continue
                    val folderTime = date.atTime(hour, 0).atZone(ZoneOffset.UTC)
                    val folderEnd = folderTime.plusHours(1)

                    // Filter hourly folders within 24 hours from current UTC time
                    if (folderEnd.isBefore(cutoff) || folderTime.isAfter(now)) {
                        continue
                    }

                    val hourUrl = "$regionUrl$hh/"
                    try {
                        for (path in listFolder(hourUrl, folderEnd.toInstant()).files) {
                            val fullUrl = if (path.startsWith("http")) path else "$hourUrl${path.removePrefix("/")}"
                            fileUrls.add(fullUrl)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failures.add(e)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures.add(e)
            }
        }

        return fileUrls.distinct().filter { EcccDatamart.mayConcern(region, it) }
    }
}
