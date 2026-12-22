package com.weatherapp.libre

import java.time.Instant

/** Which sun phase a [SolarPhaseDetail] is; the shown texts are chosen by it. */
enum class SolarPhaseKind {
    NIGHT_MORNING,
    ASTRONOMICAL_TWILIGHT_MORNING,
    NAUTICAL_TWILIGHT_MORNING,
    BLUE_HOUR_MORNING,
    CIVIL_TWILIGHT_MORNING,
    SUNRISE,
    GOLDEN_HOUR_MORNING,
    DAYTIME,
    GOLDEN_HOUR_EVENING,
    SUNSET,
    CIVIL_TWILIGHT_EVENING,
    BLUE_HOUR_EVENING,
    NAUTICAL_TWILIGHT_EVENING,
    ASTRONOMICAL_TWILIGHT_EVENING,
    NIGHT_EVENING,
    MIDNIGHT_SUN,
    POLAR_NIGHT
}

/** [name] is an internal English key and is never shown; use [getDisplayName] and [SolarPhaseText]. */
data class SolarPhaseDetail(
    val stepIndex: Int,
    val name: String,
    val kind: SolarPhaseKind,
    val iconEmoji: String,
    val timeRangeText: String,
    val durationText: String,
    val isCurrentActivePhase: Boolean = false,
    val startInstant: Instant? = null,
    val endInstant: Instant? = null
)

fun SolarPhaseDetail.getDisplayName(context: android.content.Context): String {
    return when (kind) {
        SolarPhaseKind.NIGHT_MORNING, SolarPhaseKind.NIGHT_EVENING -> context.getString(R.string.phase_night)
        SolarPhaseKind.ASTRONOMICAL_TWILIGHT_MORNING, SolarPhaseKind.ASTRONOMICAL_TWILIGHT_EVENING ->
            context.getString(R.string.phase_astronomical_twilight)
        SolarPhaseKind.NAUTICAL_TWILIGHT_MORNING, SolarPhaseKind.NAUTICAL_TWILIGHT_EVENING ->
            context.getString(R.string.phase_nautical_twilight)
        SolarPhaseKind.BLUE_HOUR_MORNING, SolarPhaseKind.BLUE_HOUR_EVENING -> context.getString(R.string.phase_blue_hour)
        SolarPhaseKind.CIVIL_TWILIGHT_MORNING, SolarPhaseKind.CIVIL_TWILIGHT_EVENING ->
            context.getString(R.string.phase_civil_twilight)
        SolarPhaseKind.SUNRISE -> context.getString(R.string.phase_sunrise)
        SolarPhaseKind.GOLDEN_HOUR_MORNING, SolarPhaseKind.GOLDEN_HOUR_EVENING -> context.getString(R.string.phase_golden_hour)
        SolarPhaseKind.DAYTIME -> context.getString(R.string.phase_daytime)
        SolarPhaseKind.SUNSET -> context.getString(R.string.phase_sunset)
        SolarPhaseKind.MIDNIGHT_SUN -> context.getString(R.string.phase_midnight_sun)
        SolarPhaseKind.POLAR_NIGHT -> context.getString(R.string.phase_polar_night)
    }
}
