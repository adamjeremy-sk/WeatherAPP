// Tests that places are searched in the app's language, and that what the app decides by a name does not change with it: the province, the alert service and the model for China.
package com.weatherapp.libre

import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.providers.EcccDatamart
import com.weatherapp.libre.alerts.routing.AlertProviderRouter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaceSearchLanguageTest {

    private val before: Locale = Locale.getDefault()

    @After
    fun languageAsBefore() = Locale.setDefault(before)

    private fun <T> inLanguage(tag: String, block: () -> T): T {
        Locale.setDefault(Locale.forLanguageTag(tag))
        return block()
    }

    private fun languageSentOn(tag: String): String? = inLanguage(tag) {
        var language: String? = null
        GeocodingRecordings.search("regina-en") { language = it.queryParameter("language") }
        language
    }

    @Test
    fun theSearchSendsTheTwoLettersOfTheAppsLanguage() {
        val tags = listOf("en-CA", "fr-CA", "de-DE", "es-MX", "pt-BR", "pt-PT", "ru-RU", "zh-Hans-CN")
        assertEquals(listOf("en", "fr", "de", "es", "pt", "pt", "ru", "zh"), tags.map(::languageSentOn))
    }

    /** Java and Android have called it "in"; the service knows "id". */
    @Test
    fun indonesianIsSentAsId() {
        assertEquals(listOf("id", "id"), listOf("id-ID", "in-ID").map(::languageSentOn))
    }

    @Test
    fun aLanguageWithoutATwoLetterCodeIsSearchedInEnglish() {
        assertEquals("en", languageSentOn("fil-PH"))
        assertEquals("en", languageSentOn("und"))
    }

    @Test
    fun nothingButTheLanguageOfTheRequestChanges() {
        fun address(tag: String) = inLanguage(tag) {
            var url = ""
            GeocodingRecordings.search("moskva-ru", query = " Москва ") { url = it.toString() }
            url
        }
        val inEnglish = address("en")
        assertEquals(
            "https://geocoding-api.open-meteo.com/v1/search?name=%D0%9C%D0%BE%D1%81%D0%BA%D0%B2%D0%B0&count=10&language=en&format=json", inEnglish
        )
        assertEquals(inEnglish.replace("language=en", "language=ru"), address("ru"))
    }

    @Test
    fun namesComeInTheAppsLanguage() = inLanguage("ru") {
        val moscow = GeocodingRecordings.search("moskva-ru").first()
        assertEquals(listOf("Москва", "Москва", "Россия", "RU"), listOf(moscow.name, moscow.admin1, moscow.country, moscow.countryCode))
    }

    // The province of a Canadian place

    private fun regionsIn(language: String, recordings: List<String>): Map<Long, String?> = inLanguage(language) {
        recordings.flatMap { GeocodingRecordings.search(it) }.filter { it.countryCode == "CA" }
            .associate { it.id to EcccDatamart.regionOf(it)?.province }
    }

    @Test
    fun aPlaceHasTheSameProvinceInRussianAsInEnglish() {
        val searches = GeocodingRecordings.PROVINCE_SEARCHES + "quebec" + "regina"
        val english = regionsIn("en", searches.map { "$it-en" })
        assertEquals("All 13 provinces and territories", 13, english.values.filterNotNull().toSet().size)
        assertTrue("A place without a province: $english", english.values.none { it == null })

        val russian = regionsIn("ru", searches.map { "$it-ru" })
        assertTrue("Only ${(english.keys intersect russian.keys).size} places compared", (english.keys intersect russian.keys).size >= 40)
        assertEquals(english.filterKeys { it in russian }, russian.filterKeys { it in english })
        assertTrue("A place without a province: $russian", russian.values.none { it == null })
    }

    @Test
    fun saskatchewanAndQuebecAreKnownInEveryLanguage() {
        for (language in listOf("en", "fr", "de", "es", "id", "pt", "ru")) {
            assertEquals(language, setOf("SK"), regionsIn(language, listOf("regina-$language")).values.toSet())
        }
        for (language in listOf("en", "fr", "pt", "ru")) {
            assertEquals(language, setOf("QC"), regionsIn(language, listOf("quebec-$language")).values.toSet())
        }
    }

    @Test
    fun theStoredProvinceHasItsFrenchNameOnAFrenchPhoneAndElseTheEnglishOne() {
        fun province(language: String, file: String) = inLanguage(language) { GeocodingRecordings.search(file).first { it.countryCode == "CA" }.admin1 }

        assertEquals("Québec", province("fr", "quebec-fr"))
        assertEquals("Colombie-Britannique", province("fr", "prov6-ru"))
        assertEquals("Nouvelle-Écosse", province("fr-CA", "prov3-ru"))
        assertEquals("Quebec", province("en", "quebec-en"))
        assertEquals("Quebec", province("pt", "quebec-pt"))
        assertEquals("Newfoundland and Labrador", province("ru", "prov10-ru"))
    }

    @Test
    fun placesElsewhereKeepTheNameOfTheirRegion() {
        val regions = inLanguage("de") { GeocodingRecordings.search("regina-de") }.filter { it.countryCode != "CA" }.map { it.admin1 }
        assertEquals(GeocodingRecordings.results("regina-de").drop(1).map { it.get("admin1").asString }, regions)
    }

    // The model for China, and the service of the warnings

    private fun isChina(place: LocationItem): Boolean = LocationPreferences(RuntimeEnvironment.getApplication()).isChinaLocation(place)

    @Test
    fun aPlaceIsInChinaByItsCountryCode() {
        val places = inLanguage("ru") { GeocodingRecordings.search("shanghai-ru") }
        assertEquals("Китай", places.first().country)
        for (place in places) assertEquals("${place.name}, ${place.country}", place.countryCode == "CN", isChina(place))
    }

    @Test
    fun aSavedPlaceWithoutACodeIsInChinaByItsNameAsBefore() {
        val place = LocationItem(name = "Shanghai", latitude = 31.2, longitude = 121.5)
        for (name in listOf("China", " china ", "CN", "PRC", "People's Republic of China")) assertTrue(name, isChina(place.copy(country = name)))
        for (name in listOf(null, "", "Canada", "Taiwan")) assertEquals(name, false, isChina(place.copy(country = name)))
        assertEquals("The code comes before the name", false, isChina(place.copy(country = "South China", countryCode = "US")))
    }

    @Test
    fun everyRecordedPlaceHasACodeSoNoServiceIsChosenByATranslatedName() {
        val files = (GeocodingRecordings.PROVINCE_SEARCHES + "quebec" + "regina" + "shanghai" + "moskva").map { "$it-ru" }
        val places = inLanguage("ru") { files.flatMap { GeocodingRecordings.search(it) } }
        assertEquals(emptyList<String>(), places.filter { it.countryCode.isNullOrBlank() }.map { it.name })
        val sources = places.groupBy({ it.countryCode }, { AlertProviderRouter.sourceForCountryCode(it.countryCode) }).mapValues { it.value.toSet() }
        assertEquals(setOf(AlertSource.ECCC), sources["CA"])
        assertEquals(setOf(AlertSource.NWS), sources["US"])
        assertEquals(setOf(AlertSource.METEOALARM), sources["IT"])
    }
}
