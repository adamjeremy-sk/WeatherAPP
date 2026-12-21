package com.weatherapp.libre

import android.content.SharedPreferences

/** Stores the default place and the last-used place with all their fields. */
class SavedPlaceStore(private val prefs: SharedPreferences) {

    /**
     * The keys of one saved place. Coordinates and elevation are stored as Double raw bits;
     * the Float keys [lat] and [lon] are still written, as the fallback older versions read.
     */
    private class PlaceKeys(
        val name: String,
        val admin1: String,
        val country: String,
        val lat: String,
        val lon: String,
        val latBits: String,
        val lonBits: String,
        val elevationBits: String,
        val id: String,
        val countryCode: String
    )

    companion object {
        // Last Used Location Keys
        private const val KEY_LAST_NAME = "last_location_name"
        private const val KEY_LAST_ADMIN1 = "last_location_admin1"
        private const val KEY_LAST_COUNTRY = "last_location_country"
        private const val KEY_LAST_LAT = "last_location_lat"
        private const val KEY_LAST_LON = "last_location_lon"
        private const val KEY_LAST_LAT_BITS = "last_location_lat_bits"
        private const val KEY_LAST_LON_BITS = "last_location_lon_bits"
        private const val KEY_LAST_ELEVATION_BITS = "last_location_elevation_bits"
        private const val KEY_LAST_ID = "last_location_id"
        private const val KEY_LAST_COUNTRY_CODE = "last_location_country_code"

        // Fixed Default Location Keys
        private const val KEY_DEFAULT_NAME = "default_location_name"
        private const val KEY_DEFAULT_ADMIN1 = "default_location_admin1"
        private const val KEY_DEFAULT_COUNTRY = "default_location_country"
        private const val KEY_DEFAULT_LAT = "default_location_lat"
        private const val KEY_DEFAULT_LON = "default_location_lon"
        private const val KEY_DEFAULT_LAT_BITS = "default_location_lat_bits"
        private const val KEY_DEFAULT_LON_BITS = "default_location_lon_bits"
        private const val KEY_DEFAULT_ELEVATION_BITS = "default_location_elevation_bits"
        private const val KEY_DEFAULT_ID = "default_location_id"
        private const val KEY_DEFAULT_COUNTRY_CODE = "default_location_country_code"

        private val LAST_USED = PlaceKeys(
            KEY_LAST_NAME, KEY_LAST_ADMIN1, KEY_LAST_COUNTRY, KEY_LAST_LAT, KEY_LAST_LON,
            KEY_LAST_LAT_BITS, KEY_LAST_LON_BITS, KEY_LAST_ELEVATION_BITS, KEY_LAST_ID, KEY_LAST_COUNTRY_CODE
        )

        private val FIXED_DEFAULT = PlaceKeys(
            KEY_DEFAULT_NAME, KEY_DEFAULT_ADMIN1, KEY_DEFAULT_COUNTRY, KEY_DEFAULT_LAT, KEY_DEFAULT_LON,
            KEY_DEFAULT_LAT_BITS, KEY_DEFAULT_LON_BITS, KEY_DEFAULT_ELEVATION_BITS, KEY_DEFAULT_ID, KEY_DEFAULT_COUNTRY_CODE
        )
    }

    /** The saved last-used place, or null when none is saved. */
    fun readLastUsed(): LocationItem? = read(LAST_USED)

    fun writeLastUsed(location: LocationItem) {
        write(LAST_USED, location)
    }

    /** The saved fixed default place, or null when none is saved. */
    fun readFixedDefault(): LocationItem? = read(FIXED_DEFAULT)

    fun writeFixedDefault(location: LocationItem) {
        write(FIXED_DEFAULT, location)
    }

    // Reads every key from one snapshot and takes a value only when it has the expected type,
    // so a wrong-typed value falls back like a missing one; the typed getters would throw
    // ClassCastException instead.
    private fun read(keys: PlaceKeys): LocationItem? {
        val stored = prefs.all
        val name = stored[keys.name] as? String ?: return null
        val admin1 = stored[keys.admin1] as? String
        val country = stored[keys.country] as? String
        val latFloat = stored[keys.lat] as? Float
        val lonFloat = stored[keys.lon] as? Float
        val latFull = (stored[keys.latBits] as? Long)?.let { java.lang.Double.longBitsToDouble(it) }
        val lonFull = (stored[keys.lonBits] as? Long)?.let { java.lang.Double.longBitsToDouble(it) }

        // An older version installed over this one writes only the old keys and leaves the new ones
        // stale: a Float that disagrees with its full-precision value shows that. The place is then read
        // exactly as from an old file. A missing or wrong-typed Float key shows nothing.
        if (latFull == null || lonFull == null ||
            (latFloat != null && latFull.toFloat() != latFloat) ||
            (lonFloat != null && lonFull.toFloat() != lonFloat)
        ) {
            return LocationItem(
                name = name,
                admin1 = admin1,
                country = country,
                latitude = (latFloat ?: LocationPreferences.DEFAULT_OTTAWA.latitude.toFloat()).toDouble(),
                longitude = (lonFloat ?: LocationPreferences.DEFAULT_OTTAWA.longitude.toFloat()).toDouble()
            )
        }

        return LocationItem(
            id = stored[keys.id] as? Long ?: 0L,
            name = name,
            admin1 = admin1,
            country = country,
            countryCode = stored[keys.countryCode] as? String,
            latitude = latFull,
            longitude = lonFull,
            elevationMeters = (stored[keys.elevationBits] as? Long)?.let { java.lang.Double.longBitsToDouble(it) } ?: 0.0
        )
    }

    private fun write(keys: PlaceKeys, location: LocationItem) {
        prefs.edit()
            .putString(keys.name, location.name)
            .putString(keys.admin1, location.admin1)
            .putString(keys.country, location.country)
            .putFloat(keys.lat, location.latitude.toFloat())
            .putFloat(keys.lon, location.longitude.toFloat())
            .putLong(keys.latBits, java.lang.Double.doubleToRawLongBits(location.latitude))
            .putLong(keys.lonBits, java.lang.Double.doubleToRawLongBits(location.longitude))
            .putLong(keys.elevationBits, java.lang.Double.doubleToRawLongBits(location.elevationMeters))
            .putLong(keys.id, location.id)
            .putString(keys.countryCode, location.countryCode)
            .apply()
    }
}
