// Proves that EcccDatamart names the right folders and LAND files for every province and territory.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.providers.EcccDatamart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EcccDatamartTest {

    private class Row(val name: String, val code: String, vararg val offices: String)

    // Gate R1.6 table: the offices read from the province codes of 352 CAP files on dd.weather.gc.ca
    // (20261115 to 20261215); CWEG from the office list of ECCC's "Alerts on MSC Datamart" page.
    private val table = listOf(
        Row("Ontario", "ON", "CWTO"),
        Row("Quebec", "QC", "CWUL"),
        Row("Manitoba", "MB", "CWWG"),
        Row("Saskatchewan", "SK", "CWWG"),
        Row("Alberta", "AB", "CWWG", "CWEG"),
        Row("British Columbia", "BC", "CWVR"),
        Row("Yukon", "YT", "CWVR"),
        Row("Northwest Territories", "NT", "CWNT"),
        Row("Nunavut", "NU", "CWNT"),
        Row("Nova Scotia", "NS", "CWHX"),
        Row("New Brunswick", "NB", "CWHX"),
        Row("Prince Edward Island", "PE", "CWHX"),
        Row("Newfoundland and Labrador", "NL", "CWHX", "CYQX")
    )

    private val everyOffice = listOf("CWTO", "CWUL", "CWWG", "CWEG", "CWVR", "CWNT", "CWHX", "CYQX")

    private fun place(
        name: String = "Somewhere",
        admin1: String? = null,
        country: String? = "Canada",
        countryCode: String? = "CA"
    ) = LocationItem(
        name = name,
        admin1 = admin1,
        country = country,
        countryCode = countryCode,
        latitude = 0.0,
        longitude = 0.0
    )

    private fun regionOfProvince(admin1: String): EcccDatamart.Region =
        EcccDatamart.regionOf(place(admin1 = admin1))!!

    private fun inLand(file: String) = "https://dd.weather.gc.ca/20260101/WXO-DD/alerts/cap/20260101/LAND/00/$file"

    @Test
    fun ontarioQuebecAndAlbertaReadTheirRealOfficeFirst() {
        assertEquals("CWTO", regionOfProvince("Ontario").offices.first())
        assertEquals("CWUL", regionOfProvince("Quebec").offices.first())
        assertEquals("CWWG", regionOfProvince("Alberta").offices.first())
    }

    @Test
    fun everyProvinceAndTerritoryIsKnownByItsEnglishName() {
        assertEquals(13, table.size)
        for (row in table) {
            val region = regionOfProvince(row.name)
            assertEquals(row.name, row.code, region.province)
            assertEquals(row.name, row.offices.toList(), region.offices)
        }
    }

    @Test
    fun everyProvinceAndTerritoryIsKnownByItsCode() {
        for (row in table) {
            val region = regionOfProvince(row.code)
            assertEquals(row.code, row.code, region.province)
            assertEquals(row.code, row.offices.toList(), region.offices)
        }
    }

    @Test
    fun frenchNamesAndTheTwoExtraKeysAreKnown() {
        val names = mapOf(
            "Québec" to "QC",
            "Colombie-Britannique" to "BC",
            "Territoires du Nord-Ouest" to "NT",
            "Nouvelle-Écosse" to "NS",
            "Nouveau-Brunswick" to "NB",
            "Île-du-Prince-Édouard" to "PE",
            "Terre-Neuve-et-Labrador" to "NL",
            "PEI" to "PE",
            "Newfoundland" to "NL"
        )
        for ((name, code) in names) {
            assertEquals(name, code, regionOfProvince(name).province)
        }
    }

    @Test
    fun caseSurroundingSpacesAndAccentsDoNotMatter() {
        assertEquals("AB", regionOfProvince("alberta").province)
        assertEquals("AB", regionOfProvince("  ALBERTA ").province)
        assertEquals("AB", regionOfProvince("ab").province)
        assertEquals("QC", regionOfProvince("QUÉBEC").province)
        assertEquals("QC", regionOfProvince("Québec").province)
        assertEquals("NS", regionOfProvince("nouvelle-ecosse").province)
        assertEquals("PE", regionOfProvince("ile-du-prince-edouard").province)
    }

    @Test
    fun displayNameIsComparedPartByPartNeverAsASubstring() {
        val edmonton = EcccDatamart.regionOf(place(name = "Edmonton"))
        val yukon = EcccDatamart.regionOf(place(name = "Yukon"))
        val edmontonWithoutCountry = EcccDatamart.regionOf(place(name = "Edmonton", country = null, countryCode = null))
        val torontoWithCode = EcccDatamart.regionOf(place(name = "Toronto, ON", country = null, countryCode = null))

        assertNotEquals("ON", edmonton?.province)
        assertNull(edmonton?.province)
        assertEquals("YT", yukon?.province)
        assertNull(edmontonWithoutCountry)
        assertEquals("ON", torontoWithCode?.province)
    }

    @Test
    fun canadianLocationWithAnUnknownProvinceReadsEveryOffice() {
        val byCode = EcccDatamart.regionOf(place(admin1 = "Atlantis", country = null, countryCode = "ca"))
        val byName = EcccDatamart.regionOf(place(admin1 = null, country = "Canada", countryCode = null))

        for (region in listOf(byCode, byName)) {
            assertNull(region!!.province)
            assertEquals(everyOffice, region.offices)
            assertEquals("CA", region.memoOffice)
        }
    }

    @Test
    fun aLocationOutsideCanadaHasNoRegion() {
        val us = "United States"
        assertNull(EcccDatamart.regionOf(place("New York", "New York", us, "US")))
        // A town in California whose name is also a province.
        assertNull(EcccDatamart.regionOf(place("Ontario", "California", us, "US")))
    }

    @Test
    fun memoOfficeIsTheFirstOffice() {
        assertEquals("CWWG", regionOfProvince("Alberta").memoOffice)
        assertEquals("CWHX", regionOfProvince("Newfoundland and Labrador").memoOffice)
    }

    @Test
    fun folderAddressesNameTheOfficesThenLandUnderTheDate() {
        assertEquals(
            listOf(
                "https://dd.weather.gc.ca/20261211/WXO-DD/alerts/cap/20261211/CWWG/",
                "https://dd.weather.gc.ca/20261211/WXO-DD/alerts/cap/20261211/CWEG/",
                "https://dd.weather.gc.ca/20261211/WXO-DD/alerts/cap/20261211/LAND/"
            ),
            EcccDatamart.folderUrls(regionOfProvince("Alberta"), LocalDate.of(2026, 12, 11))
        )
        assertEquals(
            listOf(
                "https://dd.weather.gc.ca/20260105/WXO-DD/alerts/cap/20260105/CWTO/",
                "https://dd.weather.gc.ca/20260105/WXO-DD/alerts/cap/20260105/LAND/"
            ),
            EcccDatamart.folderUrls(regionOfProvince("Ontario"), LocalDate.of(2026, 1, 5))
        )
    }

    @Test
    fun landFileOfAnotherProvinceIsSkipped() {
        val albertaFile = inLand("T_ABCN00_C_LAND_201608041521_0615296639.cap")

        assertTrue(EcccDatamart.mayConcern(regionOfProvince("Alberta"), albertaFile))
        assertFalse(EcccDatamart.mayConcern(regionOfProvince("Ontario"), albertaFile))
    }

    @Test
    fun landFileWithAWaterBodyCodeIsKeptForEveryRegion() {
        // ECCC's page describes these codes only for WATR, so one in LAND is unexpected and must be read.
        for (code in listOf("GL", "PC", "AT", "AC")) {
            for (row in table) {
                val file = inLand("T_${code}CN00_C_LAND_201608041521_0615296639.cap")
                assertTrue("$code ${row.name}", EcccDatamart.mayConcern(regionOfProvince(row.name), file))
            }
        }
    }

    @Test
    fun landFileWithAnUnrecognizedHeaderIsKeptForEveryRegion() {
        val otherHeader = inLand("T_WECN11_C_LAND_202601010000_0000000001.cap")
        val otherCode = inLand("T_ZZCN00_C_LAND_202601010000_0000000001.cap")

        for (row in table) {
            assertTrue(row.name, EcccDatamart.mayConcern(regionOfProvince(row.name), otherHeader))
            assertTrue(row.name, EcccDatamart.mayConcern(regionOfProvince(row.name), otherCode))
        }
    }

    @Test
    fun noLandFileIsSkippedWhenTheProvinceIsUnknown() {
        val anywhere = EcccDatamart.regionOf(place(admin1 = null))!!

        for (row in table) {
            assertTrue(
                row.name,
                EcccDatamart.mayConcern(anywhere, inLand("T_${row.code}CN00_C_LAND_201608041521_0615296639.cap"))
            )
        }
    }

    @Test
    fun filesOutsideLandAreNeverSkipped() {
        val folder = "https://dd.weather.gc.ca/20260101/WXO-DD/alerts/cap/20260101/CWWG/00/"

        assertTrue(
            EcccDatamart.mayConcern(regionOfProvince("Alberta"), "${folder}T_ONCN00_C_LAND_201608041521_0615296639.cap")
        )
    }
}
