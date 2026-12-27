// Turns an ECCC CAP message into the alert that the app shows at a place, with its texts in the language of the phone.
package com.weatherapp.libre.alerts.providers

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.AlertMatcher
import com.weatherapp.libre.alerts.CapInfoChoice
import com.weatherapp.libre.alerts.NO_EVENT_NAME
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.CapAlert
import com.weatherapp.libre.alerts.models.CapInfo
import com.weatherapp.libre.alerts.models.UnifiedAlert
import java.util.Locale

/**
 * Every ECCC message says the same in English and in French, in a block each. Which block counts at the place, how
 * severe it is and whether it has ended is always decided on the same blocks, the English ones and any part that has no
 * English ([CapInfoChoice]); only then the texts are taken from the block that says the same in the phone's language, if
 * there is one.
 */
internal object EcccAlertReader {

    /** The languages of ECCC, by the first part of their tags. */
    val TEXT_LANGUAGES = listOf("en", "fr")

    /** The language of the texts on a phone set to [phoneLanguage]. */
    fun textLanguage(phoneLanguage: String): String = if (phoneLanguage.equals("fr", ignoreCase = true)) "fr" else "en"

    /** The alert of [message] at [location], or null when it does not concern the place or is no actual warning, such as a test. */
    fun read(message: CapAlert, location: LocationItem, language: String): UnifiedAlert? {
        if (!message.isActual) return null
        val match = AlertMatcher.matchesLocation(message, location)
        val info = match.matchedInfo ?: return null
        val shown = translationOf(info, message, language) ?: info
        val areaIndex = info.areaList.indexOfFirst { it === match.matchedArea }

        return UnifiedAlert(
            id = message.identifier,
            source = AlertSource.ECCC,
            locationLat = location.latitude,
            locationLon = location.longitude,
            severity = severityOf(info),
            eventNative = shown.event.ifBlank { shown.headline ?: NO_EVENT_NAME },
            // Null when there is none: the screen and the notification have a text of their own for that, in both languages.
            headline = shown.headline?.takeIf { it.isNotBlank() },
            description = shown.description,
            instruction = shown.instruction,
            onset = info.onset?.toString(),
            expires = info.expires?.toString(),
            areaDesc = shown.areaList.getOrNull(areaIndex)?.areaDesc ?: location.displayName,
            // ECCC ends a warning with an Update; as a Cancel it makes GlobalAlertCache drop the chain.
            msgType = if (info.isEnded) "Cancel" else message.msgType,
            references = referencedIds(message.references),
            sent = message.sent.toString(),
            isTest = message.isTestFixture
        )
    }

    /**
     * The block of [message] that says the same as [info] in [language]; null when [info] is in that language already or
     * no block matches it. The blocks may come in another order, so the one at the same place among its own is only the
     * first to be looked at.
     */
    private fun translationOf(info: CapInfo, message: CapAlert, language: String): CapInfo? {
        if (isIn(language, info)) return null
        val candidates = message.translations.filter { isIn(language, it) }
        val sameNumber = candidates.getOrNull(message.infoList.indexOfFirst { it === info })
        return (listOfNotNull(sameNumber) + candidates).firstOrNull { saysTheSame(it, info) }
    }

    private fun isIn(language: String, info: CapInfo): Boolean = info.language.trim().startsWith(language, ignoreCase = true)

    private fun saysTheSame(a: CapInfo, b: CapInfo): Boolean =
        a.isEnded == b.isEnded && a.severity.equals(b.severity, ignoreCase = true) && a.expires == b.expires &&
            a.areaList.map(CapInfoChoice::codesOf) == b.areaList.map(CapInfoChoice::codesOf)

    private fun referencedIds(references: String?): List<String> {
        if (references.isNullOrBlank()) return emptyList()
        return references.trim().split("\\s+".toRegex()).mapNotNull { token ->
            val parts = token.split(",")
            if (parts.size >= 2 && parts[1].isNotBlank()) {
                parts[1].trim()
            } else if (token.isNotBlank()) {
                token.trim()
            } else null
        }.distinct()
    }

    private fun severityOf(info: CapInfo): AlertSeverity = when (info.severity.lowercase(Locale.US).trim()) {
        "extreme" -> AlertSeverity.RED
        "severe" -> AlertSeverity.ORANGE
        "moderate" -> AlertSeverity.YELLOW
        else -> AlertSeverity.UNKNOWN
    }
}
