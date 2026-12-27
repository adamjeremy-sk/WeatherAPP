// Tests the table of the Canadian provinces against the recorded answers of the place search and against the names that the alerts know.
package com.weatherapp.libre

import com.weatherapp.libre.alerts.providers.EcccDatamart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CanadianProvinceTest {

    /** The number and name of the province of every Canadian place in the recordings in [language]. */
    private fun recorded(language: String): Set<Pair<Long, String>> =
        (GeocodingRecordings.PROVINCE_SEARCHES + "quebec" + "regina").flatMap { GeocodingRecordings.results("$it-$language") }
            .filter { it.get("country_code")?.asString == "CA" }
            .map { it.get("admin1_id").asLong to it.get("admin1").asString }.toSet()

    @Test
    fun theTableHasTheNumbersAndEnglishNamesOfTheRecordings() {
        assertEquals(recorded("en"), CanadianProvince.entries.map { it.admin1Id to it.englishName }.toSet())
    }

    @Test
    fun theNumbersAreTheSameInRussian() {
        val names = recorded("ru")
        assertEquals(CanadianProvince.entries.map { it.admin1Id }.toSet(), names.map { it.first }.toSet())
        assertEquals("One name for each", 13, names.size)
    }

    @Test
    fun theFrenchNameOfQuebecIsTheRecordedOne() {
        val quebec = GeocodingRecordings.results("quebec-fr").first()
        assertEquals(quebec.get("admin1").asString, CanadianProvince.entries.single { it.admin1Id == quebec.get("admin1_id").asLong }.frenchName)
    }

    @Test
    fun theAlertsKnowBothNamesOfEachProvince() {
        for (province in CanadianProvince.entries) for (name in listOf(province.englishName, province.frenchName)) {
            val place = LocationItem(name = "Оттава", admin1 = name, country = "Канада", countryCode = "CA", latitude = 45.0, longitude = -75.0)
            assertEquals(name, province.name, EcccDatamart.regionOf(place)?.province)
        }
    }

    /** Without a code no service would look for warnings; the number is enough to know that the place is in Canada. */
    @Test
    fun theNumberOfAProvinceTellsTheCountryWhenTheAnswerDoesNot() {
        for (code in listOf(null, "", " ")) {
            val result = GeocodingResult(1, "Regina", "Саскачеван", 6141242, null, code, 50.45, -104.62)
            assertEquals("Saskatchewan", regionToStore(result))
            assertEquals("CA", countryCodeToStore(result))
        }
        assertEquals("US", countryCodeToStore(GeocodingResult(1, "Regina", "New Mexico", 5481136, "United States", "US", 35.0, -106.0)))
        assertEquals(null, countryCodeToStore(GeocodingResult(1, "Régina", "Guyane", 6690605, null, null, 4.3, -52.1)))
    }

    @Test
    fun aFoundPlaceIsStoredWithTheCode() {
        val answer = """{"results": [{"id": 6119109, "name": "Regina", "latitude": 50.45, "longitude": -104.62, "admin1_id": 6141242, "admin1": "Саскачеван"}]}"""
        val place = GeocodingRecordings.searchAnswering(answer).single()
        assertEquals(listOf("CA", "Saskatchewan"), listOf(place.countryCode, place.admin1))
        assertEquals("SK", EcccDatamart.regionOf(place)?.province)
    }

    @Test
    fun anUnknownNumberKeepsTheNameAndReadsEveryOffice() {
        fun result(id: Long?, code: String) = GeocodingResult(1, "Оттава", "Онтарио", id, "Канада", code, 45.0, -75.0)
        assertEquals("Онтарио", regionToStore(result(null, "CA")))
        assertEquals("Онтарио", regionToStore(result(1, "CA")))
        assertEquals("The number of a province in another country", "Онтарио", regionToStore(result(6093943, "US")))

        val place = LocationItem(name = "Оттава", admin1 = "Онтарио", country = "Канада", countryCode = "CA", latitude = 45.0, longitude = -75.0)
        val region = EcccDatamart.regionOf(place)
        assertEquals(null, region?.province)
        assertTrue("${region?.offices}", region!!.offices.containsAll(listOf("CWTO", "CWUL", "CWWG", "CWVR", "CWHX", "CWNT")))
    }
}
