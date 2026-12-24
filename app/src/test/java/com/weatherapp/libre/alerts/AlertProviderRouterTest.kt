package com.weatherapp.libre.alerts

import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.routing.AlertProviderRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AlertProviderRouterTest {

    @Test
    fun testEuCountryCodesReturnMeteoAlarmProvider() {
        val providerDe = AlertProviderRouter.getProviderForCountryCode("DE")
        assertNotNull(providerDe)
        assertEquals(AlertSource.METEOALARM, providerDe?.source)

        val providerFr = AlertProviderRouter.getProviderForCountryCode("fr")
        assertNotNull(providerFr)
        assertEquals(AlertSource.METEOALARM, providerFr?.source)

        val providerIt = AlertProviderRouter.getProviderForCountryCode("IT")
        assertNotNull(providerIt)
        assertEquals(AlertSource.METEOALARM, providerIt?.source)
    }

    @Test
    fun testCanadaCountryCodeReturnsEcccProvider() {
        val providerCa = AlertProviderRouter.getProviderForCountryCode("CA")
        assertNotNull(providerCa)
        assertEquals(AlertSource.ECCC, providerCa?.source)

        val providerCan = AlertProviderRouter.getProviderForCountryCode("can")
        assertNotNull(providerCan)
        assertEquals(AlertSource.ECCC, providerCan?.source)
    }

    // The ISO 3166-1 codes of the United States and of its territories that have one of their own.
    @Test
    fun testUnitedStatesAndTerritoriesReturnNwsProvider() {
        for (code in listOf("US", "us", " US ", "PR", "GU", "VI", "AS", "MP")) {
            assertEquals(code, AlertSource.NWS, AlertProviderRouter.getProviderForCountryCode(code)?.source)
        }
    }

    @Test
    fun testUnsupportedCountryCodeReturnsNull() {
        assertNull(AlertProviderRouter.getProviderForCountryCode("AU"))
        assertNull(AlertProviderRouter.getProviderForCountryCode(null))
        assertNull(AlertProviderRouter.getProviderForCountryCode(""))
    }

    @Test
    fun testCountryCodeWhitespaceAndCasing() {
        val providerCaWithWhitespace = AlertProviderRouter.getProviderForCountryCode(" ca ")
        assertNotNull(providerCaWithWhitespace)
        assertEquals(AlertSource.ECCC, providerCaWithWhitespace?.source)

        val providerCaLowercase = AlertProviderRouter.getProviderForCountryCode("ca")
        assertNotNull(providerCaLowercase)
        assertEquals(AlertSource.ECCC, providerCaLowercase?.source)

        val providerUkWithWhitespace = AlertProviderRouter.getProviderForCountryCode("  uk  ")
        assertNotNull(providerUkWithWhitespace)
        assertEquals(AlertSource.METEOALARM, providerUkWithWhitespace?.source)

        val providerDeMixed = AlertProviderRouter.getProviderForCountryCode("  dE \t ")
        assertNotNull(providerDeMixed)
        assertEquals(AlertSource.METEOALARM, providerDeMixed?.source)
    }
}
