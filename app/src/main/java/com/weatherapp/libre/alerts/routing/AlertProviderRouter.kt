package com.weatherapp.libre.alerts.routing

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import com.weatherapp.libre.alerts.providers.EcccFolderMemo
import com.weatherapp.libre.alerts.providers.EcccProvider
import com.weatherapp.libre.alerts.providers.MeteoAlarmProvider
import com.weatherapp.libre.alerts.providers.nws.NwsProvider
import java.util.Locale

object AlertProviderRouter {

    val METEOALARM_COUNTRY_CODES: Set<String> = setOf(
        "AT", "BA", "BE", "BG", "CH", "CY", "CZ", "DE", "DK",
        "EE", "ES", "FI", "FR", "GB", "GR", "HR", "HU", "IE", "IS",
        "IT", "LT", "LU", "LV", "ME", "MK", "MT", "NL", "NO", "PL",
        "PT", "RO", "RS", "SE", "SI", "SK", "UK"
    )

    /** The United States and the territories with a code of their own: Puerto Rico, Guam, the Virgin Islands, American Samoa, the Northern Marianas. */
    private val NWS_COUNTRY_CODES: Set<String> = setOf("US", "PR", "GU", "VI", "AS", "MP")

    /** The service whose alerts the app has for [countryCode], or null when there is none. */
    fun sourceForCountryCode(countryCode: String?): AlertSource? {
        val cleanCode = countryCode?.trim()?.uppercase(Locale.US) ?: return null
        return when {
            cleanCode == "CA" || cleanCode == "CAN" -> AlertSource.ECCC
            METEOALARM_COUNTRY_CODES.contains(cleanCode) -> AlertSource.METEOALARM
            NWS_COUNTRY_CODES.contains(cleanCode) -> AlertSource.NWS
            else -> null
        }
    }

    /** [heldAlerts] gives the alerts that the phone holds for a place; without it the provider of the NWS cannot tell which have ended. */
    fun getProviderForCountryCode(
        countryCode: String?,
        heldAlerts: (LocationItem) -> List<UnifiedAlert> = { emptyList() }
    ): AlertProvider? = when (sourceForCountryCode(countryCode)) {
        AlertSource.ECCC -> EcccProvider(folderMemo = EcccFolderMemo.shared)
        AlertSource.METEOALARM -> MeteoAlarmProvider()
        AlertSource.NWS -> NwsProvider(heldAlerts)
        AlertSource.BOM, null -> null
    }
}
