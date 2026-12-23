package com.weatherapp.libre.lunar

/**
 * Represents an observer location on Earth for astronomical calculations, of the Sun and of the Moon.
 *
 * @property latitudeDegrees Geodetic latitude in degrees (-90 to +90).
 * @property longitudeDegrees Longitude in degrees (-180 to +180), where East is positive and West is negative.
 * @property elevationMeters Observer elevation above sea level in meters (optional, default 0.0 m). It enters the
 * topocentric parallax only: rise and set are for a sea-level horizon.
 * @property pressureHpa Atmospheric pressure in hPa (optional, default 1013.25 hPa).
 * @property temperatureCelsius Temperature in degrees Celsius (optional, default 10.0 °C).
 */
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
