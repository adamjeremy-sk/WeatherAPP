// Finds the warnings that a later message replaces or cancels.
package com.weatherapp.libre.alerts.providers.meteoalarm

import java.time.DateTimeException
import java.time.Instant
import java.time.OffsetDateTime

object MeteoGateReplacements {

    /** The message identifiers in a CAP references field: "sender,identifier,sent", separated by spaces. */
    fun referencedIds(references: String?): List<String> =
        references?.trim()?.split("\\s+".toRegex())?.mapNotNull { token ->
            val parts = token.split(",")
            if (parts.size >= 2 && parts[1].isNotBlank()) parts[1].trim()
            else if (token.isNotBlank()) token.trim()
            else null
        }?.distinct() ?: emptyList()

    /**
     * The links of the messages in [known] that another of them refers to, each with the link of that one. Only a
     * message sent later replaces another, so two that name each other never both go.
     */
    fun replacedLinks(known: Map<String, MeteoGateDetailedCap>): Map<String, String> {
        val replaced = mutableMapOf<String, String>()
        for ((newerLink, newer) in known) {
            val ids = referencedIds(newer.references)
            if (ids.isEmpty()) continue
            for ((link, older) in known) if (older.identifier in ids && isLater(newer, older)) replaced[link] = newerLink
        }
        return replaced
    }

    /** True only when both sending times can be read. */
    fun isLater(newer: MeteoGateDetailedCap, older: MeteoGateDetailedCap): Boolean {
        val newerSent = sentAt(newer) ?: return false
        val olderSent = sentAt(older) ?: return false
        return newerSent.isAfter(olderSent)
    }

    fun sentAt(message: MeteoGateDetailedCap): Instant? = instantOf(message.sent)

    /** A time of the service, which may carry an offset; null when there is none or it cannot be read. */
    fun instantOf(time: String?): Instant? = try {
        time?.let { OffsetDateTime.parse(it).toInstant() }
    } catch (e: DateTimeException) {
        null
    }
}
