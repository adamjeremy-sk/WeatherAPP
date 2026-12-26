// What the U.S. National Weather Service answers for a place: its messages, read from the GeoJSON.
package com.weatherapp.libre.alerts.providers.nws

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import java.io.IOException

/**
 * A message as it was sent. [names] are the ids of the earlier messages that it follows, also of those whose own time was
 * over when it was sent: the service lists these apart, and a phone that was offline may know no other.
 */
internal data class NwsMessage(
    val id: String,
    val status: String,
    val event: String,
    val messageType: String?,
    val severity: String?,
    val urgency: String?,
    val headline: String?,
    val description: String?,
    val instruction: String?,
    val areaDesc: String?,
    val sent: String?,
    val onset: String?,
    val expires: String?,
    val ends: String?,
    val vtec: List<NwsVtec>,
    val damageThreats: List<String>,
    /** The line in capitals that the office puts above its text, which only some messages have. */
    val officeHeadline: String?,
    val names: List<String>
)

/** The [messages] for a place, over ones and tests too. [isComplete] is false when there was one that could not be read. */
internal class NwsListing(val messages: List<NwsMessage>, val isComplete: Boolean) {

    /** Whether the service listed nothing at all. */
    val isEmpty: Boolean get() = messages.isEmpty() && isComplete

    companion object {
        /** Throws an [IOException] when [json] is no list of alerts. */
        fun parse(json: String): NwsListing {
            val root = try {
                JsonParser.parseString(json)
            } catch (e: JsonParseException) {
                throw IOException("The answer is no JSON", e)
            }
            val features = (root as? JsonObject)?.get("features") as? JsonArray ?: throw IOException("The answer has no list of alerts")
            val messages = features.map(::messageOrNull)
            return NwsListing(messages.filterNotNull().distinctBy { it.id }, isComplete = null !in messages)
        }

        private fun messageOrNull(feature: JsonElement): NwsMessage? {
            val properties = (feature as? JsonObject)?.get("properties") as? JsonObject ?: return null
            val parameters = properties.get("parameters") as? JsonObject ?: JsonObject()
            return NwsMessage(
                id = properties.text("id") ?: return null,
                status = properties.text("status") ?: return null,
                event = properties.text("event") ?: return null,
                messageType = properties.text("messageType"),
                severity = properties.text("severity"),
                urgency = properties.text("urgency"),
                headline = properties.text("headline"),
                description = properties.text("description"),
                instruction = properties.text("instruction"),
                areaDesc = properties.text("areaDesc"),
                sent = properties.text("sent"),
                onset = properties.text("onset"),
                expires = properties.text("expires"),
                ends = properties.text("ends"),
                vtec = parameters.texts("VTEC").mapNotNull(NwsVtec::parseOrNull),
                damageThreats = parameters.keySet().filter { it.endsWith("DamageThreat") }.flatMap { parameters.texts(it) },
                officeHeadline = parameters.texts("NWSheadline").firstOrNull()?.trim()?.takeIf { it.isNotEmpty() },
                names = (referencedIds(properties) + expiredIds(parameters)).distinct()
            )
        }

        private fun referencedIds(properties: JsonObject): List<String> =
            (properties.get("references") as? JsonArray)?.mapNotNull { (it as? JsonObject)?.text("identifier") }.orEmpty()

        /** Each text holds "sender,id,time" for every message, with spaces between them. */
        private fun expiredIds(parameters: JsonObject): List<String> =
            parameters.texts("expiredReferences").flatMap { it.trim().split(Regex("\\s+")) }.mapNotNull { it.split(",").getOrNull(1) }

        private fun JsonObject.text(name: String): String? = (get(name) as? JsonPrimitive)?.asString?.takeIf { it.isNotBlank() }

        private fun JsonObject.texts(name: String): List<String> =
            (get(name) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.asString }.orEmpty()
    }
}
