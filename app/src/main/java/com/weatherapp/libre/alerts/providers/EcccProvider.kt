package com.weatherapp.libre.alerts.providers

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.annotation.Keep
import com.google.gson.Gson
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.AlertMatcher
import com.weatherapp.libre.alerts.CapXmlParser
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.CapAlert
import com.weatherapp.libre.alerts.models.UnifiedAlert
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import kotlin.coroutines.resumeWithException
import java.io.IOException
import java.net.URI
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

interface EcccMemoStore {
    fun get(key: String): EcccMemoEntry?
    fun put(key: String, entry: EcccMemoEntry)
    fun clear()

    /** The alerts of the matched entries that are still remembered and whose key starts with [keyPrefix]. */
    fun matchedAlerts(keyPrefix: String): List<UnifiedAlert>
}

@Keep
data class EcccMemoEntry(
    val matched: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val alert: UnifiedAlert? = null
)

class InMemoryEcccMemoStore : EcccMemoStore {
    private val memoMap = ConcurrentHashMap<String, EcccMemoEntry>()

    override fun get(key: String): EcccMemoEntry? {
        val entry = memoMap[key] ?: return null
        if (System.currentTimeMillis() - entry.timestamp > 48 * 3600 * 1000L) {
            memoMap.remove(key)
            return null
        }
        return entry
    }

    override fun put(key: String, entry: EcccMemoEntry) {
        purgeOldEntries()
        memoMap[key] = entry
    }

    override fun clear() {
        memoMap.clear()
    }

    override fun matchedAlerts(keyPrefix: String): List<UnifiedAlert> =
        memoMap.keys.filter { it.startsWith(keyPrefix) }.mapNotNull { key -> get(key)?.takeIf { it.matched }?.alert }

    private fun purgeOldEntries() {
        val now = System.currentTimeMillis()
        val cutoff = 48 * 3600 * 1000L
        memoMap.entries.removeIf { now - it.value.timestamp > cutoff }
    }
}

object DefaultEcccMemoStore : EcccMemoStore {
    private val memoryStore = InMemoryEcccMemoStore()
    private var prefs: SharedPreferences? = null
    private val gson = Gson()

    fun init(context: Context) {
        synchronized(this) {
            if (prefs == null) {
                try {
                    val appCtx = context.applicationContext ?: context
                    prefs = appCtx.getSharedPreferences("eccc_memo_prefs", Context.MODE_PRIVATE)
                    loadFromPrefs()
                    EcccFolderMemo.shared.useCacheDir(appCtx.cacheDir)
                } catch (e: Exception) {
                    Log.w("EcccProvider", "ECCC memos not set up on disk (${e.javaClass.simpleName})")
                }
            }
        }
    }

    private fun loadFromPrefs() {
        val p = prefs ?: return
        val now = System.currentTimeMillis()
        val cutoff = 48 * 3600 * 1000L
        for ((k, v) in p.all) {
            if (k.startsWith("eccc_memo_")) {
                try {
                    val json = v as? String ?: continue
                    val entry = gson.fromJson(json, EcccMemoEntry::class.java)
                    if (now - entry.timestamp <= cutoff) {
                        memoryStore.put(k, entry)
                    }
                } catch (e: Exception) {
                    Log.w("EcccProvider", "Corrupted ECCC memo entry left out (${e.javaClass.simpleName})")
                }
            }
        }
    }

    override fun get(key: String): EcccMemoEntry? {
        return memoryStore.get(key)
    }

    override fun put(key: String, entry: EcccMemoEntry) {
        memoryStore.put(key, entry)
        val p = prefs ?: return
        try {
            val json = gson.toJson(entry)
            p.edit().putString(key, json).apply()
            purgePrefsOldEntries()
        } catch (e: Exception) {
            Log.w("EcccProvider", "Failed to persist ECCC memo entry", e)
        }
    }

    override fun clear() {
        memoryStore.clear()
        prefs?.edit()?.clear()?.apply()
    }

    override fun matchedAlerts(keyPrefix: String): List<UnifiedAlert> = memoryStore.matchedAlerts(keyPrefix)

    private fun purgePrefsOldEntries() {
        val p = prefs ?: return
        val now = System.currentTimeMillis()
        val cutoff = 48 * 3600 * 1000L
        val editor = p.edit()
        var changed = false
        for ((k, v) in p.all) {
            if (k.startsWith("eccc_memo_")) {
                try {
                    val json = v as? String ?: continue
                    val entry = gson.fromJson(json, EcccMemoEntry::class.java)
                    if (now - entry.timestamp > cutoff) {
                        editor.remove(k)
                        changed = true
                    }
                } catch (e: Exception) {
                    editor.remove(k)
                    changed = true
                }
            }
        }
        if (changed) editor.apply()
    }
}

class EcccProvider(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val memoStore: EcccMemoStore = DefaultEcccMemoStore,
    private val clock: Clock = Clock.systemUTC(),
    private val folderMemo: EcccFolderMemo = EcccFolderMemo()
) : AlertProvider {

    override val source: AlertSource = AlertSource.ECCC

    companion object {
        private val CAP_FILE_LINK = Regex("""href=["']([^"']+\.(?:cap|xml))["']""", RegexOption.IGNORE_CASE)
        private val HOUR_FOLDER_LINK = Regex("""href=["'](\d{2}/?)["']""")

        private fun defaultHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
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
            val memoPrefix = "eccc_memo_${region.memoOffice}_${location.latitude}_${location.longitude}_"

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

                    val matchResult = AlertMatcher.matchesLocation(capAlert, location)
                    if (matchResult.isMatched) {
                        val unifiedAlert = mapCapAlertToUnifiedAlert(capAlert, location, matchResult)
                        memoStore.put(memoKey, EcccMemoEntry(matched = true, alert = unifiedAlert))
                        if (unifiedAlert != null && matchedAlerts.none { it.id == unifiedAlert.id }) {
                            matchedAlerts.add(unifiedAlert)
                        }
                    } else {
                        memoStore.put(memoKey, EcccMemoEntry(matched = false))
                    }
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
                // "in effect" message would bring the warning back. So what earlier syncs read takes part too.
                for (known in memoStore.matchedAlerts(memoPrefix)) {
                    if (matchedAlerts.none { it.id == known.id }) matchedAlerts.add(known)
                }
                Log.w("EcccProvider", "ECCC sync incomplete: ${failures.size} request(s) failed", firstFailure)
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
    private suspend fun get(url: String): Answer = suspendCancellableCoroutine { continuation ->
        val call = httpClient.newCall(Request.Builder().url(url).build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    if (continuation.isActive) {
                        // A body that breaks off must resume the sync, not hang it.
                        continuation.resumeWith(runCatching {
                            val serverTime = resp.headers.getDate("Date")?.toInstant()
                            Answer(resp.code, resp.body?.string(), serverTime, resp.priorResponse != null)
                        })
                    }
                }
            }

            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            }
        })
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
            throw IOException("HTTP ${answer.code} fetching $capUrl")
        }
        return parseCapOrNull(capUrl.substringAfterLast("/"), answer.body)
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
            throw IOException("HTTP ${answer.code} fetching $url")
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
    private fun parseCapOrNull(filename: String, xml: String?): CapAlert? {
        val capAlert = try {
            xml?.let { CapXmlParser.parse(it) }
        } catch (e: Exception) {
            Log.w("EcccProvider", "Failed to parse ECCC CAP file $filename", e)
            null
        }
        if (capAlert == null) {
            Log.w("EcccProvider", "No alert could be read from ECCC CAP file $filename, the next sync tries again")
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

    private fun mapCapAlertToUnifiedAlert(
        capAlert: CapAlert,
        location: LocationItem,
        matchResult: AlertMatcher.MatchResult
    ): UnifiedAlert? {
        val matchedAreaDesc = matchResult.matchedAreaDesc
        val info = matchResult.matchedInfo ?: capAlert.infoList.firstOrNull() ?: return null
        val severity = parseCapSeverity(info.severity)

        val eventName = info.event.ifBlank { info.headline ?: "Weather Alert" }
        val headlineText = info.headline ?: "$eventName in effect for ${matchedAreaDesc ?: location.displayName}"

        val referencedIds = parseCapReferences(capAlert.references)

        return UnifiedAlert(
            id = capAlert.identifier,
            source = AlertSource.ECCC,
            locationLat = location.latitude,
            locationLon = location.longitude,
            severity = severity,
            eventNative = eventName,
            headline = headlineText,
            description = info.description,
            instruction = info.instruction,
            onset = info.onset?.toString(),
            expires = info.expires?.toString(),
            areaDesc = matchedAreaDesc ?: info.areaList.firstOrNull()?.areaDesc ?: location.displayName,
            // ECCC ends a warning with an Update; as a Cancel it makes GlobalAlertCache drop the chain.
            msgType = if (info.isEnded) "Cancel" else capAlert.msgType,
            references = referencedIds,
            sent = capAlert.sent.toString(),
            isTest = capAlert.isTestFixture
        )
    }

    private fun parseCapReferences(referencesStr: String?): List<String> {
        if (referencesStr.isNullOrBlank()) return emptyList()
        return referencesStr.trim().split("\\s+".toRegex()).mapNotNull { token ->
            val parts = token.split(",")
            if (parts.size >= 2 && parts[1].isNotBlank()) {
                parts[1].trim()
            } else if (token.isNotBlank()) {
                token.trim()
            } else null
        }.distinct()
    }

    private fun parseCapSeverity(severityStr: String?): AlertSeverity {
        return when (severityStr?.lowercase(Locale.US)?.trim()) {
            "extreme" -> AlertSeverity.RED
            "severe" -> AlertSeverity.ORANGE
            "moderate" -> AlertSeverity.YELLOW
            "minor" -> AlertSeverity.UNKNOWN
            else -> AlertSeverity.UNKNOWN
        }
    }
}
