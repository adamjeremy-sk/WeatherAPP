// Turns a MeteoGate warning message into the alert that the app shows at a location.
package com.weatherapp.libre.alerts.providers.meteoalarm

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.NO_EVENT_NAME
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert

object MeteoGateAlertReader {

    private const val LONGEST_SENDER_NAME = 120

    /**
     * The alert of [message] at [location], which [areas] hold, from the block that [MeteoGateInfoChoice] picks. Null for a
     * green warning, one of unknown level, and one that expired by [nowMillis], unless it is a Cancel. [isEnded] is for a
     * warning that is over: it is read like a Cancel, and the caller makes one of it.
     */
    fun read(
        message: MeteoGateDetailedCap,
        areas: List<MeteoGateArea>,
        location: LocationItem,
        phoneLanguage: String,
        nowMillis: Long,
        isEnded: Boolean = false
    ): UnifiedAlert? {
        val choice = MeteoGateInfoChoice.choose(message, areas, phoneLanguage, nowMillis) ?: return null
        val info = choice.info
        // A Cancel is never shown: GlobalAlertCache needs it to end the warnings it refers to, whatever its level and expiry.
        val endsSomething = isEnded || message.msgType.equals("Cancel", ignoreCase = true)
        val severity = MeteoGateInfoChoice.severityOf(info) ?: if (endsSomething) AlertSeverity.UNKNOWN else return null
        if (!endsSomething && MeteoGateInfoChoice.hasExpired(info, nowMillis)) return null

        val eventName = info.event ?: info.headline ?: NO_EVENT_NAME
        val areaName = areaName(info, choice.area.indexArea) ?: location.displayName
        return UnifiedAlert(
            id = message.identifier ?: choice.area.alertId,
            source = AlertSource.METEOALARM,
            locationLat = location.latitude,
            locationLon = location.longitude,
            severity = severity,
            eventNative = eventName,
            // Null when there is none: the screen and the notification have words of their own for that, in the app's language.
            headline = info.headline,
            description = info.description,
            instruction = info.instruction,
            onset = info.onset,
            expires = info.expires,
            areaDesc = areaName,
            msgType = message.msgType ?: "Alert",
            references = MeteoGateReplacements.referencedIds(message.references),
            sent = message.sent,
            isTest = false,
            senderName = info.senderName?.trim()?.takeIf { it.isNotEmpty() }?.let(::cutAtAWord)
        )
    }

    /** [name] as it is, or up to its last whole word and "…" when it is longer than [LONGEST_SENDER_NAME]. */
    private fun cutAtAWord(name: String): String {
        if (name.length <= LONGEST_SENDER_NAME) return name
        val room = LONGEST_SENDER_NAME - 1
        val start = name.take(room)
        return (if (name[room].isWhitespace()) start else start.substringBeforeLast(' ')).trimEnd() + "…"
    }

    /** The name of the area numbered [index], or of the only area; never that of another area. */
    private fun areaName(info: MeteoGateCapInfo, index: Int?): String? {
        val areas = info.area.orEmpty()
        val area = index?.let(areas::getOrNull) ?: areas.singleOrNull()
        return area?.areaDesc?.takeIf { it.isNotBlank() }
    }
}
