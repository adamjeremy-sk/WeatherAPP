// Turns a message of the U.S. National Weather Service into the alert that the app shows, and says whether it is in force.
package com.weatherapp.libre.alerts.providers.nws

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.AlertTime
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.NWS_EMERGENCIES
import com.weatherapp.libre.alerts.models.UnifiedAlert
import java.time.Instant
import java.util.Locale

/**
 * An [alert] in force. [isWarning]: it says that the danger is there or about to be, which a watch only holds possible. [isRunningOut]: every
 * warning and watch in it will be allowed to expire.
 */
internal class NwsAlert(val alert: UnifiedAlert, val isWarning: Boolean, val isRunningOut: Boolean)

internal object NwsAlertReader {

    /** What the service still lists although it is over says so in its code or its urgency, or has passed its end. */
    private fun isOver(message: NwsMessage, now: Instant): Boolean {
        val isEnded = message.vtec.isNotEmpty() && message.vtec.all { it.isOver }
        val end = AlertTime.parseOrNull(message.ends)
        return isEnded || message.urgency.equals("Past", ignoreCase = true) || (end != null && !end.isAfter(now))
    }

    /** The alert of [message] at [location], or null when it is over at [now] or not meant for the public, such as a test. */
    fun read(message: NwsMessage, location: LocationItem, now: Instant): NwsAlert? {
        if (!message.status.equals("Actual", ignoreCase = true) || isOver(message, now)) return null
        val isWarning = isWarning(message)
        val alert = UnifiedAlert(
            id = message.id,
            source = AlertSource.NWS,
            locationLat = location.latitude,
            locationLon = location.longitude,
            severity = severityOf(message),
            eventNative = nameOf(message),
            headline = message.headline,
            description = message.description?.let(::joinWrappedLines),
            instruction = message.instruction?.let(::joinWrappedLines),
            onset = message.onset,
            expires = expiryOf(message, now),
            areaDesc = message.areaDesc,
            msgType = message.messageType ?: "Alert",
            references = message.names,
            sent = message.sent,
            isQuiet = !isWarning && !isWatch(message)
        )
        return NwsAlert(alert, isWarning, isRunningOut(message))
    }

    private fun isRunningOut(message: NwsMessage): Boolean {
        val announced = codesOf(message).filter { it.significance == NwsVtec.WARNING || it.significance == NwsVtec.WATCH }
        return announced.isNotEmpty() && announced.all { it.isRunningOut }
    }

    /** The codes of what goes on: a message may also say that another event is over. */
    private fun codesOf(message: NwsMessage): List<NwsVtec> = message.vtec.filter { !it.isOver }

    /**
     * When the event ends; null for one until further notice, as its code says. Without an end and such a code it is the time by which the
     * service wants to replace the message; when that has passed and the message is still listed, it holds until further notice too.
     */
    private fun expiryOf(message: NwsMessage, now: Instant): String? {
        if (AlertTime.parseOrNull(message.ends) != null) return message.ends
        if (codesOf(message).any { it.hasNoEnd }) return null
        return message.expires?.takeIf { AlertTime.parseOrNull(it)?.isAfter(now) == true }
    }

    /**
     * The events without a code that are announced beside the warnings and watches, as the service's list names them. By its definitions
     * (NWSI 10-518) they are a significant threat now or soon, and an evacuation. The others say what is no such threat by itself, whatever
     * their severity: a Local Area Emergency is often a missing person.
     */
    private val EMERGENCIES = setOf("civil emergency message", "evacuation immediate")

    /** By the significance in the event's codes; without a code by the event's name. */
    private fun isWarning(message: NwsMessage): Boolean {
        val codes = codesOf(message)
        if (codes.isNotEmpty()) return codes.any { it.significance == NwsVtec.WARNING }
        return endsIn(message.event, "Warning") || message.event.trim().lowercase(Locale.US) in EMERGENCIES
    }

    private fun isWatch(message: NwsMessage): Boolean {
        val codes = codesOf(message)
        return if (codes.isEmpty()) isWatch(message.event) else codes.any { it.significance == NwsVtec.WATCH }
    }

    /** Whether [event] is a watch by its name, which is all that the cache keeps of its kind. */
    fun isWatch(event: String): Boolean = endsIn(event, "Watch")

    private fun endsIn(event: String, word: String): Boolean = event.trim().substringAfterLast(' ').equals(word, ignoreCase = true)

    /** The highest damage threat of the warnings that have one (https://www.weather.gov/impacts/understanding). */
    private val HIGHEST_THREATS = mapOf(
        "tornado warning" to "CATASTROPHIC", "flash flood warning" to "CATASTROPHIC", "severe thunderstorm warning" to "DESTRUCTIVE"
    )

    private fun isHighestThreat(message: NwsMessage): Boolean {
        val highest = HIGHEST_THREATS[message.event.trim().lowercase(Locale.US)] ?: return false
        return message.damageThreats.any { it.trim().equals(highest, ignoreCase = true) }
    }

    /**
     * The event, or at the highest damage threat what the service calls it then. It has no such name for a thunderstorm: there it is the headline
     * of the office, unless that would read as an event of another kind, which the cache tells by its name.
     */
    private fun nameOf(message: NwsMessage): String {
        if (!isHighestThreat(message)) return message.event
        return NWS_EMERGENCIES[message.event.trim().lowercase(Locale.US)]
            ?: message.officeHeadline?.takeIf { it !in NWS_EMERGENCIES.values && !isWatch(it) }
            ?: message.event
    }

    private fun severityOf(message: NwsMessage): AlertSeverity {
        if (isHighestThreat(message)) return AlertSeverity.RED
        return when (message.severity?.trim()?.lowercase(Locale.US)) {
            "extreme" -> AlertSeverity.RED
            "severe" -> AlertSeverity.ORANGE
            "moderate" -> AlertSeverity.YELLOW
            "minor" -> AlertSeverity.INFO
            else -> AlertSeverity.UNKNOWN
        }
    }
}
