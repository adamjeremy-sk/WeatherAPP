package com.weatherapp.libre

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Tests that the default place and the last-used place keep every field at full precision,
 * keep the old Float keys as a fallback, and still read places saved as Float by older versions.
 *
 * Uses Robolectric's real SharedPreferences: a wrong-typed value makes its typed getters throw
 * ClassCastException, which the in-memory fake would hide by returning the default.
 * Key names are written as literal strings on purpose: they are what is stored on the phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SavedPlaceStoreTest {

    private lateinit var raw: SharedPreferences
    private lateinit var prefs: LocationPreferences

    private val ottawa = LocationItem(
        id = 42, name = "Ottawa", admin1 = "Ontario", country = "Canada", countryCode = "CA",
        latitude = 45.4215, longitude = -75.6972, elevationMeters = 70.0
    )

    private val calgary = LocationItem(
        id = 7, name = "Calgary", admin1 = "Alberta", country = "Canada", countryCode = "CA",
        latitude = 51.0447, longitude = -114.0719, elevationMeters = 1045.0
    )

    /** What an old Float-only save of Ottawa reads back as: id 0, no country code, elevation 0.0. */
    private val ottawaFromFloat = LocationItem(
        name = "Ottawa", admin1 = "Ontario", country = "Canada",
        latitude = 45.4215f.toDouble(), longitude = (-75.6972f).toDouble()
    )

    /** What an old Float-only save of Calgary reads back as: id 0, no country code, elevation 0.0. */
    private val calgaryFromFloat = LocationItem(
        name = "Calgary", admin1 = "Alberta", country = "Canada",
        latitude = 51.0447f.toDouble(), longitude = (-114.0719f).toDouble()
    )

    /** What an older version's save of Regina reads back as: id 0, no country code, elevation 0.0. */
    private val reginaFromFloat = LocationItem(
        name = "Regina", admin1 = "Saskatchewan", country = "Canada",
        latitude = 50.4452f.toDouble(), longitude = (-104.6189f).toDouble()
    )

    /** A place with no admin1, country or country code. */
    private val reginaWithNulls = LocationItem(
        id = 9, name = "Regina", latitude = 50.4452, longitude = -104.6189, elevationMeters = 577.0
    )

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        // The prefs file LocationPreferences opens.
        raw = context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
        raw.edit().clear().commit()
        prefs = LocationPreferences(context)
    }

    private fun writeOldOttawaAsLastUsed(): SharedPreferences.Editor =
        raw.edit()
            .putString("last_location_name", "Ottawa")
            .putString("last_location_admin1", "Ontario")
            .putString("last_location_country", "Canada")
            .putFloat("last_location_lat", 45.4215f)
            .putFloat("last_location_lon", -75.6972f)

    private fun writeOldCalgaryAsDefault(): SharedPreferences.Editor =
        raw.edit()
            .putString("default_location_name", "Calgary")
            .putString("default_location_admin1", "Alberta")
            .putString("default_location_country", "Canada")
            .putFloat("default_location_lat", 51.0447f)
            .putFloat("default_location_lon", -114.0719f)

    // a. round trip: every field, every Double bit-equal (data class equality)

    @Test
    fun lastUsedPlace_roundTripKeepsEveryField() {
        prefs.saveLastUsedLocation(ottawa)

        assertEquals(ottawa, prefs.getLastUsedLocation())
    }

    @Test
    fun fixedDefaultPlace_roundTripKeepsEveryField() {
        prefs.saveFixedDefaultLocation(calgary)

        assertEquals(calgary, prefs.getFixedDefaultLocation())
    }

    // b. the old Float keys are still written, as Float, so older versions still read a place

    @Test
    fun lastUsedPlace_saveKeepsOldFloatKeys() {
        prefs.saveLastUsedLocation(ottawa)

        assertEquals(45.4215f, raw.all["last_location_lat"])
        assertEquals(-75.6972f, raw.all["last_location_lon"])
    }

    @Test
    fun fixedDefaultPlace_saveKeepsOldFloatKeys() {
        prefs.saveFixedDefaultLocation(calgary)

        assertEquals(51.0447f, raw.all["default_location_lat"])
        assertEquals(-114.0719f, raw.all["default_location_lon"])
    }

    // c. migration: a file with only the old keys reads back as today

    @Test
    fun lastUsedPlace_oldFloatOnlyFileReadsAsToday() {
        writeOldOttawaAsLastUsed().commit()

        assertEquals(ottawaFromFloat, prefs.getLastUsedLocation())
    }

    @Test
    fun fixedDefaultPlace_oldFloatOnlyFileReadsAsToday() {
        writeOldCalgaryAsDefault().commit()

        assertEquals(calgaryFromFloat, prefs.getFixedDefaultLocation())
    }

    // d. a wrong-typed value falls back and never throws

    @Test
    fun lastUsedPlace_stringUnderLatBitsFallsBackToFloat() {
        writeOldOttawaAsLastUsed()
            .putString("last_location_lat_bits", "45.4215")
            .commit()

        assertEquals(ottawaFromFloat, prefs.getLastUsedLocation())
    }

    @Test
    fun fixedDefaultPlace_wrongTypesUnderNewKeysFallBack() {
        writeOldCalgaryAsDefault()
            .putString("default_location_lat_bits", "51.0447")
            .putInt("default_location_lon_bits", 1)
            .putString("default_location_elevation_bits", "1045.0")
            .putString("default_location_id", "7")
            .putLong("default_location_country_code", 1L)
            .commit()

        assertEquals(calgaryFromFloat, prefs.getFixedDefaultLocation())
    }

    // e. the fallbacks are unchanged

    @Test
    fun nothingSaved_bothPlacesAreDefaultOttawa() {
        assertEquals(LocationPreferences.DEFAULT_OTTAWA, prefs.getLastUsedLocation())
        assertEquals(LocationPreferences.DEFAULT_OTTAWA, prefs.getFixedDefaultLocation())
    }

    @Test
    fun fixedDefaultPlace_notSavedFallsBackToLastUsed() {
        prefs.saveLastUsedLocation(ottawa)

        assertEquals(prefs.getLastUsedLocation(), prefs.getFixedDefaultLocation())
    }

    // A wrong-typed old Float key falls back like a missing one and never throws

    @Test
    fun lastUsedPlace_stringUnderOldLatKeyFallsBackLikeMissingKey() {
        raw.edit()
            .putString("last_location_name", "Regina")
            .putString("last_location_admin1", "Saskatchewan")
            .putString("last_location_country", "Canada")
            .putString("last_location_lat", "50.4452")
            .putFloat("last_location_lon", -104.6189f)
            .commit()

        val expected = reginaFromFloat.copy(latitude = LocationPreferences.DEFAULT_OTTAWA.latitude.toFloat().toDouble())
        assertEquals(expected, prefs.getLastUsedLocation())
    }

    // An older version installed over this one writes only the old keys and leaves the new ones stale

    @Test
    fun lastUsedPlace_olderVersionSaveIgnoresStaleNewKeys() {
        prefs.saveLastUsedLocation(ottawa)
        raw.edit()
            .putString("last_location_name", "Regina")
            .putString("last_location_admin1", "Saskatchewan")
            .putString("last_location_country", "Canada")
            .putFloat("last_location_lat", 50.4452f)
            .putFloat("last_location_lon", -104.6189f)
            .commit()

        assertEquals(reginaFromFloat, prefs.getLastUsedLocation())
    }

    @Test
    fun fixedDefaultPlace_olderVersionSaveIgnoresStaleNewKeys() {
        prefs.saveFixedDefaultLocation(calgary)
        raw.edit()
            .putString("default_location_name", "Regina")
            .putString("default_location_admin1", "Saskatchewan")
            .putString("default_location_country", "Canada")
            .putFloat("default_location_lat", 50.4452f)
            .putFloat("default_location_lon", -104.6189f)
            .commit()

        assertEquals(reginaFromFloat, prefs.getFixedDefaultLocation())
    }

    @Test
    fun lastUsedPlace_olderVersionSaveWithSameLatitudeIgnoresStaleNewKeys() {
        prefs.saveLastUsedLocation(ottawa)
        writeOldOttawaAsLastUsed()
            .putFloat("last_location_lon", -104.6189f)
            .commit()

        assertEquals(ottawaFromFloat.copy(longitude = (-104.6189f).toDouble()), prefs.getLastUsedLocation())
    }

    // A missing or wrong-typed old Float key does not make the full-precision keys stale

    @Test
    fun fixedDefaultPlace_missingOldLatKeyStillReadsComplete() {
        prefs.saveFixedDefaultLocation(calgary)
        raw.edit().remove("default_location_lat").commit()

        assertEquals(calgary, prefs.getFixedDefaultLocation())
    }

    @Test
    fun fixedDefaultPlace_stringUnderOldLatKeyStillReadsComplete() {
        prefs.saveFixedDefaultLocation(calgary)
        raw.edit().putString("default_location_lat", "51.0447").commit()

        assertEquals(calgary, prefs.getFixedDefaultLocation())
    }

    @Test
    fun fixedDefaultPlace_stringUnderOldLonKeyStillReadsComplete() {
        prefs.saveFixedDefaultLocation(calgary)
        raw.edit().putString("default_location_lon", "-114.0719").commit()

        assertEquals(calgary, prefs.getFixedDefaultLocation())
    }

    // One damaged key costs only its own field

    @Test
    fun fixedDefaultPlace_wrongTypeUnderElevationLosesOnlyElevation() {
        prefs.saveFixedDefaultLocation(calgary)
        raw.edit().putString("default_location_elevation_bits", "1045.0").commit()

        assertEquals(calgary.copy(elevationMeters = 0.0), prefs.getFixedDefaultLocation())
    }

    @Test
    fun fixedDefaultPlace_wrongTypeUnderIdLosesOnlyId() {
        prefs.saveFixedDefaultLocation(calgary)
        raw.edit().putString("default_location_id", "7").commit()

        assertEquals(calgary.copy(id = 0L), prefs.getFixedDefaultLocation())
    }

    @Test
    fun fixedDefaultPlace_wrongTypeUnderCountryCodeLosesOnlyCountryCode() {
        prefs.saveFixedDefaultLocation(calgary)
        raw.edit().putLong("default_location_country_code", 1L).commit()

        assertEquals(calgary.copy(countryCode = null), prefs.getFixedDefaultLocation())
    }

    // Wrong types under the other old keys never throw

    @Test
    fun lastUsedPlace_stringUnderOldLonKeyFallsBackLikeMissingKey() {
        writeOldOttawaAsLastUsed()
            .putString("last_location_lon", "-75.6972")
            .commit()

        val expected = ottawaFromFloat.copy(longitude = LocationPreferences.DEFAULT_OTTAWA.longitude.toFloat().toDouble())
        assertEquals(expected, prefs.getLastUsedLocation())
    }

    @Test
    fun bothPlaces_intUnderNameKeyReadsAsNotSaved() {
        prefs.saveLastUsedLocation(calgary)
        prefs.saveFixedDefaultLocation(calgary)
        raw.edit()
            .putInt("last_location_name", 1)
            .putInt("default_location_name", 1)
            .commit()

        assertEquals(LocationPreferences.DEFAULT_OTTAWA, prefs.getLastUsedLocation())
        assertEquals(LocationPreferences.DEFAULT_OTTAWA, prefs.getFixedDefaultLocation())
    }

    // The new key names and value types, as stored on the phone

    private fun assertNewKeysHold(prefix: String, place: LocationItem) {
        val stored = raw.all
        assertEquals(java.lang.Double.doubleToRawLongBits(place.latitude), stored[prefix + "lat_bits"])
        assertEquals(java.lang.Double.doubleToRawLongBits(place.longitude), stored[prefix + "lon_bits"])
        assertEquals(java.lang.Double.doubleToRawLongBits(place.elevationMeters), stored[prefix + "elevation_bits"])
        assertEquals(place.id, stored[prefix + "id"])
        assertEquals(place.countryCode, stored[prefix + "country_code"])
    }

    @Test
    fun lastUsedPlace_saveWritesTheNewKeys() {
        prefs.saveLastUsedLocation(ottawa)

        assertNewKeysHold("last_location_", ottawa)
    }

    @Test
    fun fixedDefaultPlace_saveWritesTheNewKeys() {
        prefs.saveFixedDefaultLocation(calgary)

        assertNewKeysHold("default_location_", calgary)
    }

    // The two places do not share keys, and a second save leaves nothing of the first

    @Test
    fun bothPlaces_savedTogetherReadBackExactly() {
        prefs.saveLastUsedLocation(ottawa)
        prefs.saveFixedDefaultLocation(calgary)

        assertEquals(ottawa, prefs.getLastUsedLocation())
        assertEquals(calgary, prefs.getFixedDefaultLocation())
    }

    @Test
    fun lastUsedPlace_saveWithNullFieldsReplacesTheFullSave() {
        prefs.saveLastUsedLocation(ottawa)
        prefs.saveLastUsedLocation(reginaWithNulls)

        assertEquals(reginaWithNulls, prefs.getLastUsedLocation())
    }

    @Test
    fun fixedDefaultPlace_saveWithNullFieldsReplacesTheFullSave() {
        prefs.saveFixedDefaultLocation(calgary)
        prefs.saveFixedDefaultLocation(reginaWithNulls)

        assertEquals(reginaWithNulls, prefs.getFixedDefaultLocation())
    }

    // No screen sets these any more, but what a phone has stored still says where the app starts.

    @Test
    fun aStoredDefaultStartPlaceIsStillWhereTheAppStarts() {
        writeOldCalgaryAsDefault().putInt("app_startup_mode", 1).commit()
        prefs.saveLastUsedLocation(ottawa)

        assertEquals(calgaryFromFloat, prefs.getInitialLocation())
    }

    @Test
    fun withoutAStoredStartModeTheAppStartsAtTheLastUsedPlace() {
        writeOldCalgaryAsDefault().commit()
        prefs.saveLastUsedLocation(ottawa)

        assertEquals(ottawa, prefs.getInitialLocation())
    }
}
