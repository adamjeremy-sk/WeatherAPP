// The warnings that the main screen shows for a place, with their texts ready to be shown on the banner and on the details screen.
package com.weatherapp.libre.alerts

import android.content.Context
import android.util.Log
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.models.isEmergency
import com.weatherapp.libre.alerts.models.level
import com.weatherapp.libre.alerts.routing.AlertProviderRouter
import com.weatherapp.libre.alerts.utils.CountryCodeMapper
import com.weatherapp.theme.ColorPalette
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

data class DisplayAlert(
    val id: String,
    val event: String,
    /** The event in capitals, with the warning sign or, for a made-up alert, the word TEST. */
    val title: String,
    val headline: String,
    val instruction: String?,
    val description: String?,
    val area: String?,
    val severity: AlertSeverity,
    val isEmergency: Boolean,
    val source: String,
    /** MeteoAlarm asks for a note and a link under its warnings. */
    val isFromMeteoAlarm: Boolean,
    /** The service that issued a warning of MeteoAlarm; null for the others, and when it is not known. */
    val issuer: String?,
    /** When it was issued and when it expires; null when one of the two cannot be told. */
    val times: String?,
    /** When it was issued, for a warning from MeteoAlarm whose end cannot be read; null for all others. */
    val issuedOnly: String?,
    /** When it expires, or null when that cannot be told. */
    val expiry: String?,
    /** How serious it is: more than its [severity] for an emergency. */
    val level: Int,
    /** The ids by which another message of the same warning can be known. */
    val names: Set<String>,
    /** Shown in the app only, never as a notification. */
    val isQuiet: Boolean
) {
    fun colorIn(palette: ColorPalette): Int = when (severity) {
        AlertSeverity.RED -> palette.alertExtreme
        AlertSeverity.ORANGE -> palette.alertSevere
        AlertSeverity.YELLOW -> palette.alertModerate
        else -> palette.alertMinor
    }

    companion object {
        private const val TAG = "DisplayAlert"

        /** The warnings of [location] in force at [moment] that were not dismissed, the most serious first and of those the latest; none without the user's consent. */
        fun activeAt(context: Context, preferences: LocationPreferences, location: LocationItem, moment: Instant): List<DisplayAlert> {
            if (preferences.getAlertConsentState() != LocationPreferences.ALERT_CONSENT_OPT_IN || !hasAlertService(location)) return emptyList()
            return GlobalAlertCache.readAlertsForLocation(context, location, moment)
                .filter { !preferences.isAlertDismissed(it.id, location) }
                .sortedWith(compareByDescending<UnifiedAlert> { it.level }.thenByDescending { AlertTime.parseOrNull(it.sent) ?: Instant.MIN })
                .map { of(it, location, context) }
        }

        private fun hasAlertService(location: LocationItem): Boolean =
            listOf(location.countryCode, CountryCodeMapper.getIsoCodeForCountryName(location.country))
                .any { AlertProviderRouter.sourceForCountryCode(it) != null }

        private fun of(alert: UnifiedAlert, location: LocationItem, context: Context): DisplayAlert {
            val name = eventNameShown(context, alert.eventNative)
            val event = name.uppercase(Locale.getDefault())
            val issued = timeText(context, alert.sent, withZone = false)
            val expires = timeText(context, alert.expires, withZone = true)
            return DisplayAlert(
                id = alert.id,
                event = name,
                title = if (alert.isTest) context.getString(R.string.alert_test_prefix, event) else "🚨 $event",
                headline = alert.headline ?: context.getString(R.string.alert_in_effect_for, name, placeOf(alert, location)),
                instruction = alert.instruction,
                description = alert.description,
                area = (alert.areaDesc ?: location.displayName).takeIf { it.isNotBlank() }?.let { context.getString(R.string.alert_label_area, it) },
                severity = alert.severity,
                isEmergency = alert.isEmergency,
                source = when (alert.source) {
                    AlertSource.METEOALARM -> context.getString(R.string.source_meteoalarm)
                    AlertSource.ECCC -> context.getString(R.string.source_eccc_protocol)
                    AlertSource.NWS -> context.getString(R.string.source_nws)
                    else -> alert.source.name
                },
                isFromMeteoAlarm = alert.source == AlertSource.METEOALARM,
                issuer = alert.senderName?.takeIf { alert.source == AlertSource.METEOALARM }?.let { context.getString(R.string.alert_label_issued_by, it) },
                times = when {
                    issued == null -> null
                    alert.expires == null -> context.getString(R.string.alert_label_issued_no_end, issued)
                    else -> expires?.let { context.getString(R.string.alert_label_issued_expires, issued, it) }
                },
                issuedOnly = issued?.takeIf { alert.source == AlertSource.METEOALARM && alert.expires != null && expires == null }
                    ?.let { context.getString(R.string.alert_label_issued, it) },
                // "Until further notice" is for an alert that has no expiry at all.
                expiry = if (alert.expires == null) {
                    context.getString(R.string.alert_in_effect_until_further_notice)
                } else {
                    expires?.let { context.getString(R.string.alert_label_expires, it) }
                },
                level = alert.level,
                names = namesOf(alert),
                isQuiet = alert.isQuiet
            )
        }

        /** What a warning without a headline is said to be for: with MeteoAlarm the area, with the others the place itself. */
        private fun placeOf(alert: UnifiedAlert, location: LocationItem): String =
            alert.areaDesc?.takeIf { alert.source == AlertSource.METEOALARM } ?: location.displayName

        /** Without the messages that one of the NWS names: a warning names its watch, and the key of the chain says what it follows. */
        private fun namesOf(alert: UnifiedAlert): Set<String> =
            setOf(alert.id, GlobalAlertCache.chainKeyOf(alert)) + if (alert.source == AlertSource.NWS) emptyList() else alert.references

        /** [text]'s moment on the phone's clock, or null when it cannot be read or shown. */
        private fun timeText(context: Context, text: String?, withZone: Boolean): String? {
            val moment = AlertTime.parseOrNull(text) ?: return null
            return try {
                AlertTime.formatter(context, withZone).format(moment.atZone(ZoneId.systemDefault()))
            } catch (e: DateTimeException) {
                Log.w(TAG, "An alert time is out of range (${errorName(e)})")
                null
            }
        }
    }
}
