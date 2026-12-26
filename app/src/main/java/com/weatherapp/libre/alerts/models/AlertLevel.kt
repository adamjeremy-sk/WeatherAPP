// How serious an alert is: its severity, and above the highest one an emergency of the U.S. National Weather Service.
package com.weatherapp.libre.alerts.models

/**
 * The service's names for a warning with the highest damage threat, by its event (https://www.weather.gov/impacts/understanding). Its reader
 * puts them into [UnifiedAlert.eventNative], where the cache keeps them.
 */
internal val NWS_EMERGENCIES = mapOf("tornado warning" to "TORNADO EMERGENCY", "flash flood warning" to "FLASH FLOOD EMERGENCY")

/** Only of the NWS: an alert of another service is as serious as its severity says, whatever its event is called. */
internal val UnifiedAlert.isEmergency: Boolean get() = source == AlertSource.NWS && eventNative in NWS_EMERGENCIES.values

/** What decides whether an alert has become more serious. A Tornado Warning is of the highest severity from the start, so that alone does not tell. */
internal val UnifiedAlert.level: Int get() = levelOf(severity, isEmergency)

internal fun levelOf(severity: AlertSeverity, isEmergency: Boolean): Int = if (isEmergency) AlertSeverity.entries.size else severity.ordinal
