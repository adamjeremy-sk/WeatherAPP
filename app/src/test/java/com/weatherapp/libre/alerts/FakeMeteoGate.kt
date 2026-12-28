// A MeteoGate service for tests: it reads each request as the live service does and answers from recorded or made-up warnings.
package com.weatherapp.libre.alerts

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateApi
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateBasicProperties
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateCapArea
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateCapInfo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateCapParameter
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailedCap
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateFeature
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateFeatureCollection
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateGeometry
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLink
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateMetadata
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateShapeFile
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

/**
 * What the live service was seen to do on 2026-12-21 (docs/sources/meteogate-2026-12-21/README.md):
 * `datetime` means "sent within" by the message's own time, must be shorter than 24 hours and may end in the future; a
 * warning is listed from its `hubTime` on, and shown as superseded from its `supersededAt` on; `active` means
 * "in force within"; `language` is an exact tag; `awareness_level` is a list of exact spellings, separated by "|", and
 * a feature spelled otherwise is left out without a word; no result is HTTP 204; links are signed anew at every request.
 * A link with an unknown signature, or one older than [LINK_LIFE], answers 403.
 */
class FakeMeteoGate(private val nowMillis: () -> Long, private val pageSize: Int = 100) : MeteoGateApi {

    data class ListRequest(val country: String, val datetime: String, val active: String, val language: String?, val level: String?, val page: Int) {
        val sentFrom: Instant get() = Instant.parse(datetime.substringBefore('/'))
        val sentTo: Instant get() = Instant.parse(datetime.substringAfter('/'))
    }

    val listRequests = mutableListOf<ListRequest>()
    val shapeRequests = mutableListOf<String>()
    val messageRequests = mutableListOf<String>()

    /** An exception to throw instead of an answer to a listing request. */
    var listingError: (ListRequest) -> Exception? = { null }

    /** Changes the answer to a listing request, such as into an HTTP error. */
    var answer: (ListRequest, Response<MeteoGateFeatureCollection>) -> Response<MeteoGateFeatureCollection> = { _, normal -> normal }

    /** Exceptions to throw for a file, by the last part of its path, such as "a1.json" or "a1-0.geojson". */
    val fileErrors = mutableMapOf<String, Exception>()

    /** Ids of made-up warnings that are listed as active whatever their expiry says. */
    val alwaysActive = mutableSetOf<String>()

    private val features = mutableMapOf<String, MutableList<MeteoGateFeature>>()
    private val shapes = mutableMapOf<String, MeteoGateGeometry>()
    private val messages = mutableMapOf<String, MeteoGateDetailedCap>()
    private val signatures = mutableMapOf<String, Long>()

    fun forgetRequests() {
        listRequests.clear()
        shapeRequests.clear()
        messageRequests.clear()
    }

    override suspend fun getWarningsForCountry(
        countryCode: String,
        datetime: String,
        active: String,
        language: String?,
        awarenessLevel: String?,
        page: Int
    ): Response<MeteoGateFeatureCollection> {
        val request = ListRequest(countryCode, datetime, active, language, awarenessLevel, page)
        listRequests.add(request)
        listingError(request)?.let { throw it }
        return answer(request, list(request))
    }

    private fun list(request: ListRequest): Response<MeteoGateFeatureCollection> {
        val (country, _, active, language, level, page) = request
        val length = Duration.between(request.sentFrom, request.sentTo)
        if (length.isNegative || length >= Duration.ofHours(24)) return none()

        val found = features[country].orEmpty().filter { feature ->
            Instant.parse(feature.properties!!.hubTime!!).toEpochMilli() <= nowMillis() &&
                sentAt(feature) in request.sentFrom..request.sentTo &&
                (language == null || feature.properties!!.hubLanguage == language) &&
                (level == null || levelOf(feature) in level.split('|')) &&
                isActive(feature, active)
        }
        val onPage = found.drop((page - 1) * pageSize).take(pageSize).map(::asKnownNow)
        if (onPage.isEmpty()) return none()
        val signature = "s${signatures.size + 1}"
        signatures[signature] = nowMillis()
        return Response.success(
            MeteoGateFeatureCollection(
                features = onPage.map { feature ->
                    feature.copy(links = feature.links?.map { it.copy(href = "${it.href}?AWSAccessKeyId=test&Signature=$signature") })
                },
                metadata = MeteoGateMetadata(page, pageSize, found.size, (found.size + pageSize - 1) / pageSize)
            )
        )
    }

    override suspend fun getDetailedCapJson(url: String): MeteoGateDetailedCap {
        messageRequests.add(fileName(url))
        return messages[openLink(url)] ?: throw httpError(404)
    }

    override suspend fun getShape(url: String): MeteoGateShapeFile {
        shapeRequests.add(fileName(url))
        return MeteoGateShapeFile(shapes[openLink(url)] ?: throw httpError(404))
    }

    private fun none(): Response<MeteoGateFeatureCollection> = Response.success(204, null as MeteoGateFeatureCollection?)

    /** The time in the message; the time of listing, which is a little later, when the message was not recorded. */
    private fun sentAt(feature: MeteoGateFeature): Instant =
        messages[linkTo(feature, "json")]?.sent?.let { OffsetDateTime.parse(it).toInstant() } ?: Instant.parse(feature.properties!!.hubTime!!)

    /** Without what happens to the warning later. */
    private fun asKnownNow(feature: MeteoGateFeature): MeteoGateFeature {
        val supersededAt = feature.properties?.supersededAt ?: return feature
        if (Instant.parse(supersededAt).toEpochMilli() <= nowMillis()) return feature
        return feature.copy(properties = feature.properties!!.copy(supersededAt = null, supersededByAlertId = null))
    }

    /** The level in the feature's message; null, which no filter names, when the message was not recorded. */
    private fun levelOf(feature: MeteoGateFeature): String? =
        messages[linkTo(feature, "json")]?.info?.firstOrNull()?.parameter?.firstOrNull { it.valueName == "awareness_level" }?.value

    /** In force at some time of [active]; a warning whose message was not recorded was listed as active, and counts as such. */
    private fun isActive(feature: MeteoGateFeature, active: String): Boolean {
        if (feature.properties?.alertId in alwaysActive) return true
        val info = messages[linkTo(feature, "json")]?.info?.firstOrNull() ?: return true
        val from = Instant.parse(active.substringBefore('/'))
        val to = Instant.parse(active.substringAfter('/'))
        val startsInTime = info.onset?.let { !OffsetDateTime.parse(it).toInstant().isAfter(to) } ?: true
        val endsInTime = info.expires?.let { !OffsetDateTime.parse(it).toInstant().isBefore(from) } ?: true
        return startsInTime && endsInTime
    }

    private fun openLink(url: String): String {
        fileErrors[fileName(url)]?.let { throw it }
        val signedAt = signatures[url.substringAfter("Signature=", "")] ?: throw httpError(403)
        if (nowMillis() - signedAt > LINK_LIFE) throw httpError(403)
        return url.substringBefore('?')
    }

    private fun linkTo(feature: MeteoGateFeature, rel: String): String? = feature.links?.firstOrNull { it.rel == rel }?.href

    private fun fileName(url: String): String = url.substringBefore('?').substringAfterLast('/')

    /** Serves the responses recorded for [country] on 2026-12-21. */
    fun addRecorded(country: String, pages: Int) {
        for (page in 1..pages) {
            val listed = gson.fromJson(resource("${country}_page$page.json"), MeteoGateFeatureCollection::class.java).features!!
            features.getOrPut(country) { mutableListOf() }.addAll(listed)
            for (feature in listed) {
                val message = linkTo(feature, "json")!!
                resource("${country}_${fileName(message)}")?.let { messages[message] = gson.fromJson(it, MeteoGateDetailedCap::class.java) }
                val shape = linkTo(feature, "geometry")!!
                resource("${country}_${fileName(shape)}")?.let { shapes[shape] = gson.fromJson(it, MeteoGateShapeFile::class.java).geometry!! }
            }
        }
    }

    /**
     * Adds a made-up warning with one area. With a [box] the listing shows only the box and [shape] is behind the
     * link; without one the listing shows [shape] itself. Both are GeoJSON coordinates.
     */
    fun addWarning(
        id: String,
        sentMillis: Long,
        shape: String = square(13.0, 52.0, 14.0, 53.0),
        shapeType: String = "Polygon",
        box: String? = null,
        languages: List<String> = listOf("en"),
        country: String = "DE",
        expiresMillis: Long = sentMillis + 10 * 24 * 3_600_000L,
        msgType: String = "Alert",
        area: Int = 0,
        level: String = "3; Orange; Severe",
        references: String? = null,
        listedMillis: Long = sentMillis,
        type: String? = null,
        identifier: String = "cap.$id",
        onsetMillis: Long? = null,
        sender: String = "sender@test",
        hasExpiry: Boolean = true,
        senderName: String? = null
    ) {
        val messageLink = "https://files.test/warnings/$id.json"
        val shapeLink = "https://files.test/features/$id-$area.geojson"
        val exact = MeteoGateGeometry(shapeType, JsonParser.parseString(shape))
        for ((index, language) in languages.withIndex()) {
            features.getOrPut(country) { mutableListOf() }.add(
                MeteoGateFeature(
                    id = "$id-$area-$language",
                    properties = MeteoGateBasicProperties(
                        countryCode = country,
                        hubTime = Instant.ofEpochMilli(listedMillis).toString(),
                        alertId = id,
                        geometryType = if (box == null) "polygon" else "bbox",
                        hubLanguage = language,
                        indexInfo = index,
                        indexArea = area,
                        indexFeature = 0
                    ),
                    links = listOf(MeteoGateLink("json", "application/json", messageLink)) +
                        if (box == null) emptyList() else listOf(MeteoGateLink("geometry", "application/geo+json", shapeLink)),
                    geometry = if (box == null) exact else MeteoGateGeometry("Polygon", JsonParser.parseString(box))
                )
            )
        }
        if (box != null) shapes[shapeLink] = exact
        messages[messageLink] = MeteoGateDetailedCap(
            identifier = identifier,
            sender = sender,
            sent = Instant.ofEpochMilli(sentMillis).toString(),
            msgType = msgType,
            references = references,
            info = languages.map { language ->
                MeteoGateCapInfo(
                    language = language,
                    event = "Wind ($language)",
                    headline = "Warning $identifier",
                    senderName = senderName,
                    onset = onsetMillis?.let { Instant.ofEpochMilli(it).toString() },
                    expires = if (hasExpiry) Instant.ofEpochMilli(expiresMillis).toString() else null,
                    parameter = listOf(MeteoGateCapParameter("awareness_level", level)) +
                        listOfNotNull(type?.let { MeteoGateCapParameter("awareness_type", it) }),
                    area = (0..area).map { MeteoGateCapArea(areaDesc = "Area $it") }
                )
            }
        )
    }

    /** One info block of a warning: its language, its level, the area that it alone names, and its expiry, a day after the sending when null. */
    class Block(val language: String, val level: String, val shape: String, val expiresMillis: Long? = null)

    /** Adds a made-up warning whose blocks each have an area number 0 of their own. */
    fun addBlocks(id: String, sentMillis: Long, blocks: List<Block>, country: String = "DE") {
        for ((index, block) in blocks.withIndex()) {
            addWarning(id, sentMillis, shape = block.shape, languages = listOf(block.language), country = country)
            val listed = features.getValue(country)
            listed[listed.lastIndex] = listed.last().let { it.copy(properties = it.properties!!.copy(indexInfo = index)) }
        }
        val link = "https://files.test/warnings/$id.json"
        messages[link] = messages.getValue(link).copy(
            info = blocks.mapIndexed { index, block ->
                MeteoGateCapInfo(
                    language = block.language,
                    event = "Block $index (${block.language})",
                    expires = Instant.ofEpochMilli(block.expiresMillis ?: (sentMillis + 24 * 3_600_000L)).toString(),
                    parameter = listOf(MeteoGateCapParameter("awareness_level", block.level)),
                    area = listOf(MeteoGateCapArea(areaDesc = "Area of block $index"))
                )
            }
        )
    }

    /** Lists the warning [id] as in force again. */
    fun reinstate(id: String, country: String = "DE") {
        features.getValue(country).replaceAll { feature ->
            if (feature.properties!!.alertId != id) feature
            else feature.copy(properties = feature.properties!!.copy(supersededAt = null, supersededByAlertId = null))
        }
    }

    /** Marks every feature of the warning [id], or only its area [area], as replaced, by the warning [by] if the service says so. */
    fun supersede(id: String, by: String? = null, country: String = "DE", area: Int? = null) {
        features.getValue(country).replaceAll { feature ->
            if (feature.properties!!.alertId != id || (area != null && feature.properties!!.indexArea != area)) feature
            else feature.copy(properties = feature.properties!!.copy(supersededAt = Instant.ofEpochMilli(nowMillis()).toString(), supersededByAlertId = by))
        }
    }

    companion object {
        /** How long the fake honours a signature. How long the live service does is not known. */
        const val LINK_LIFE: Long = 12 * 60_000L

        /** Inside [square]'s default place in [addWarning]. */
        val BERLIN = LocationItem(id = 1L, name = "Berlin", country = "Germany", countryCode = "DE", latitude = 52.52, longitude = 13.405)
        val MUNICH = LocationItem(id = 2L, name = "Munich", country = "Germany", countryCode = "DE", latitude = 48.1351, longitude = 11.582)

        private val gson = Gson()

        /** The text of a recorded response, or null when it was not recorded. */
        fun resource(name: String): String? =
            FakeMeteoGate::class.java.getResourceAsStream("/meteogate/$name")?.use { it.reader(Charsets.UTF_8).readText() }

        fun ring(west: Double, south: Double, east: Double, north: Double): String =
            "[[$west,$south],[$east,$south],[$east,$north],[$west,$north],[$west,$south]]"

        /** The coordinates of a GeoJSON Polygon without holes. */
        fun square(west: Double, south: Double, east: Double, north: Double): String = "[${ring(west, south, east, north)}]"

        fun httpError(code: Int): HttpException = HttpException(Response.error<Any>(code, "".toResponseBody(null)))
    }
}
