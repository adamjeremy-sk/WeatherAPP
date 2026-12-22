package com.weatherapp.libre.solar

/** A place on Earth. [elevationMeters] enters the topocentric parallax only: rise and set are for a sea-level horizon. */
data class Observer(
    val latitudeDegrees: Double,
    val longitudeDegrees: Double,
    val elevationMeters: Double = 0.0,
    val pressureHpa: Double = 1013.25,
    val temperatureCelsius: Double = 10.0,
) {
    init {
        require((latitudeDegrees in -90.0..90.0)) { "Latitude must be between -90.0 and 90.0 degrees." }
        require((longitudeDegrees in -180.0..180.0)) { "Longitude must be between -180.0 and 180.0 degrees." }
    }
}
