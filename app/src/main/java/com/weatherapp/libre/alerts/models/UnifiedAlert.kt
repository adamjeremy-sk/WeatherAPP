package com.weatherapp.libre.alerts.models

import androidx.annotation.Keep

@Keep
data class UnifiedAlert(
    val id: String,
    val source: AlertSource,
    val locationLat: Double,
    val locationLon: Double,
    val severity: AlertSeverity,
    val eventNative: String,
    val headline: String?,
    val description: String?,
    val instruction: String?,
    val onset: String?,
    val expires: String?,
    val areaDesc: String?,
    val msgType: String = "Alert",
    val references: List<String> = emptyList(),
    val sent: String? = null,
    val isTest: Boolean = false,
    val chainKey: String? = null,
    /** Shown in the app only and never as a notification, such as an advisory of the NWS; false in entries older than the field. */
    val isQuiet: Boolean = false,
    /** The service that issued a warning of MeteoAlarm, in its own words; null for the others, without one, and in entries older than the field. */
    val senderName: String? = null
)

@Keep
enum class AlertSource { ECCC, METEOALARM, NWS, BOM }

@Keep
enum class AlertSeverity { UNKNOWN, INFO, YELLOW, ORANGE, RED }
