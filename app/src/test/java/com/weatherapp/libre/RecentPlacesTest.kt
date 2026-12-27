// Tests that a place stands once in the list of recent places, whatever language its name was found in, and that no two places are taken for one.
package com.weatherapp.libre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecentPlacesTest {

    private val preferences = LocationPreferences(RuntimeEnvironment.getApplication())

    private fun recorded(file: String): LocationItem = GeocodingRecordings.search(file).first()

    private fun shownNames(): List<String> = preferences.getRecentLocations().map { it.name }

    @Test
    fun aPlaceFoundInAnotherLanguageStandsOnceUnderItsNewestName() {
        for (file in listOf("regina-en", "moskva-ru", "regina-ru")) preferences.saveLastUsedLocation(recorded(file))
        assertEquals(listOf("Реджайна", "Москва"), shownNames())

        preferences.saveLastUsedLocation(recorded("regina-fr"))
        assertEquals(listOf("Régina", "Москва"), shownNames())
    }

    /** As a version before this one may have left them, the newest first. */
    @Test
    fun aListThatHasThePlaceTwiceShowsItOnce() {
        val (russian, english) = recorded("regina-ru") to recorded("regina-en")
        val saved = listOf(russian, recorded("moskva-ru"), english)
        assertEquals(listOf("Реджайна", "Москва"), recentPlaces(default = russian, saved = saved, lastUsed = russian).map { it.name })
        assertEquals("The newest name, also of the place that is always first", listOf("Реджайна", "Москва"), recentPlaces(english, saved, russian).map { it.name })
    }

    @Test
    fun placesWithTheSameNameAreTwo() {
        val here = LocationItem(id = 20_001L, name = "Springfield", admin1 = "Ohio", latitude = 39.92, longitude = -83.81)
        val there = here.copy(id = 20_002L, latitude = 41.0, longitude = -81.0)
        preferences.saveLastUsedLocation(here)
        preferences.saveLastUsedLocation(there)
        assertEquals(listOf(20_002L, 20_001L), preferences.getRecentLocations().map { it.id })
    }

    /** The app's own Toronto and Halifax are not quite where the place search has them, and have other ids. */
    @Test
    fun aCityOfTheAppAndTheSameOneFromTheSearchAreOne() {
        val ownToronto = LocationItem(id = 1004L, name = "Toronto", admin1 = "Ontario", country = "Canada", latitude = 43.6532, longitude = -79.3832)
        for ((own, file) in listOf(ownToronto to "prov1-en", LocationPreferences.DEFAULT_HALIFAX to "prov3-en")) {
            val found = recorded(file)
            assertTrue(own.name, isSamePlace(own, found) && isSamePlace(found, own))
            assertEquals(listOf(found), recentPlaces(default = found, saved = listOf(found, own), lastUsed = found))
        }
    }

    @Test
    fun theSameShownNameIsOnePlaceOnlyNearby() {
        val laval = LocationItem(name = "Laval", admin1 = "Quebec", latitude = 45.6, longitude = -73.7)
        assertTrue(isSamePlace(laval, laval.copy(name = "LAVAL", latitude = 45.69, longitude = -73.61)))
        assertFalse(isSamePlace(laval, laval.copy(latitude = 45.71)))
        assertFalse(isSamePlace(laval, laval.copy(longitude = -73.81)))
        assertFalse("Another region is another shown name", isSamePlace(laval, laval.copy(admin1 = "Ontario", latitude = 45.61)))
        assertFalse("Another name", isSamePlace(laval, laval.copy(name = "Laval-Ouest", latitude = 45.61)))
    }

    @Test
    fun theSameCoordinatesOrTheSameIdAreTheSamePlace() {
        val regina = recorded("regina-en")
        assertTrue(isSamePlace(regina, recorded("regina-ru")))
        assertTrue("Saved without an id", isSamePlace(regina, regina.copy(id = 0L, name = "x")))
        assertTrue("Rounded to a Float", isSamePlace(regina, regina.copy(id = 0L, latitude = regina.latitude.toFloat().toDouble(), longitude = regina.longitude.toFloat().toDouble())))
        assertTrue("Its place was corrected", isSamePlace(regina, regina.copy(latitude = regina.latitude + 0.01)))
        assertFalse(isSamePlace(regina.copy(id = 0L), regina.copy(id = 0L, name = "x", latitude = regina.latitude + 0.001)))
        assertFalse(isSamePlace(regina.copy(id = 0L), regina.copy(id = 0L, name = "x", longitude = regina.longitude + 0.001)))
    }

    /** The app gives 1000 to 1006 itself, also to a tab that was saved without an id, so they do not say which place it is. */
    @Test
    fun anIdOfTheAppsOwnIsNoProof() {
        val paris = LocationItem(id = 1002L, name = "Paris", latitude = 48.85, longitude = 2.35)
        assertFalse(isSamePlace(paris, LocationPreferences.DEFAULT_MONTREAL))
        assertTrue(isSamePlace(LocationPreferences.DEFAULT_MONTREAL, LocationPreferences.DEFAULT_MONTREAL.copy(name = "Монреаль")))
    }

    /** The nearest two in the recordings are 0.003 degrees apart. */
    @Test
    fun noTwoRecordedPlacesAreTakenForOne() {
        val places = (GeocodingRecordings.PROVINCE_SEARCHES + "quebec" + "regina").flatMap { GeocodingRecordings.search("$it-en") }.distinctBy { it.id }
        for ((number, place) in places.withIndex()) for (other in places.drop(number + 1)) assertFalse("${place.name}, ${other.name}", isSamePlace(place, other))
    }

    @Test
    fun atMostFourAreShownAndTheLastUsedOneFillsTheList() {
        val places = (1..6).map { LocationItem(id = 30_000L + it, name = "P$it", latitude = it.toDouble(), longitude = 0.0) }
        for (place in places) preferences.saveLastUsedLocation(place)
        assertEquals(listOf("P6", "P5", "P4", "P3"), shownNames())
        assertEquals(listOf("P1", "P2"), recentPlaces(places[0], emptyList(), places[1]).map { it.name })
    }
}
