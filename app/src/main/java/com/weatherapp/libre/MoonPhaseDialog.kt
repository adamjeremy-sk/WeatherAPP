// The dialog that a tap on the Moon opens: its phase, distance, rise and set, and the phases to come.
package com.weatherapp.libre

import android.content.res.ColorStateList
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.weatherapp.libre.lunar.LunarCalculator
import com.weatherapp.libre.lunar.MoonEventType
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.lunar.getEmoji
import com.weatherapp.libre.lunar.getNameRes
import com.weatherapp.theme.ColorPalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

class MoonPhaseDialog(private val activity: AppCompatActivity, private val locationPreferences: LocationPreferences) {

    fun show(targetInstant: Instant, location: LocationItem, observer: Observer, zoneId: ZoneId, cloudCover: Map<Instant, Double>?) {
        if (activity.isFinishing || activity.isDestroyed) return

        val currMoonInfo = LunarCalculator.phaseAt(targetInstant)
        val formatted = LunarCalculator.formatPhaseDisplay(currMoonInfo, activity)

        val startUtc = Instant.now()
        val endUtc = startUtc.plus(30, ChronoUnit.DAYS)
        val upcomingPhases = LunarCalculator.phaseEventsBetween(startUtc, endUtc)

        val formatter = DateTimeFormatter.ofPattern(activity.getString(R.string.date_pattern_short_time), Locale.getDefault())
        val upcomingLines = upcomingPhases.take(4).map { ev ->
            val localTimeStr = AstroDisplayTime.nearestMinute(ev.instantUtc).atZone(zoneId).format(formatter)
            val phaseNameStr = "${ev.type.getEmoji()} ${activity.getString(ev.type.getNameRes())}"
            "• $phaseNameStr: $localTimeStr"
        }

        val todayDate = targetInstant.atZone(zoneId).toLocalDate()
        val moonEvents = LunarCalculator.moonEventsForLocalDate(todayDate, zoneId, observer)

        fun eventText(type: MoonEventType, noneRes: Int): String {
            val event = moonEvents.find { it.type == type } ?: return activity.getString(noneRes)
            val time = AstroDisplayTime.nearestMinute(event.instantUtc).atZone(zoneId).format(formatter)
            return "$time (${event.azimuthDegrees.toInt()}° ${UnitUtils.getDegreesToCompass(activity, event.azimuthDegrees)})"
        }

        val lines = mutableListOf(
            activity.getString(R.string.moon_phase_label, formatted.phaseNameWithEmoji),
            activity.getString(R.string.moon_illumination_label, formatted.illuminationText),
            activity.getString(R.string.moon_age_label, String.format(Locale.US, "%.1f", currMoonInfo.ageDays)),
            activity.getString(R.string.moon_distance_label, String.format(Locale.US, "%,.0f", currMoonInfo.geocentricDistanceKm)),
            "",
            activity.getString(R.string.moonrise_label, eventText(MoonEventType.MOONRISE, R.string.moon_no_rise)),
            activity.getString(R.string.moonset_label, eventText(MoonEventType.MOONSET, R.string.moon_no_set))
        )

        val atmosphericLines = atmosphericLines(todayDate, location, zoneId, cloudCover)
        if (atmosphericLines.isNotEmpty()) {
            lines.add("")
            lines.addAll(atmosphericLines)
        }

        lines.add("")
        lines.add(activity.getString(R.string.upcoming_moon_phases_label))

        open((lines + upcomingLines).joinToString("\n"))
    }

    /** The halos and moonbows that are likely that night, or that none is. */
    private fun atmosphericLines(date: LocalDate, location: LocationItem, zoneId: ZoneId, cloudCover: Map<Instant, Double>?): List<String> {
        val dayData = com.weatherapp.libre.almanac.MoonAlmanacManager.getMoonAlmanac(
            startDate = date,
            daysForward = 1,
            location = location,
            zoneId = zoneId,
            hourlyCloudCoverMap = cloudCover
        ).firstOrNull() ?: return emptyList()

        fun line(probability: Double, threshold: Double, textRes: Int): String? =
            if (probability > threshold) activity.getString(textRes, kotlin.math.round(probability * 100).toInt()) else null

        return listOfNotNull(
            line(dayData.moonbowProbability, 0.6, R.string.lunar_moonbow_likely),
            line(dayData.haloProbability, 0.6, R.string.lunar_halo_possible),
            line(dayData.coronaProbability, 0.6, R.string.lunar_corona_possible),
            line(dayData.parseleneProbability, 0.5, R.string.lunar_parselene_possible)
        ).ifEmpty { listOf(activity.getString(R.string.lunar_atmospheric_unlikely_single)) }
    }

    private fun open(message: String) {
        val palette = ColorPalette.forMode(locationPreferences.getThemeMode(), activity)
        val density = activity.resources.displayMetrics.density

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(activity.getString(R.string.title_current_moon_phase))
            .setMessage(message)
            .setPositiveButton(activity.getString(R.string.btn_close), null)
            .create()

        dialog.setOnShowListener {
            val shapeDrawable = com.google.android.material.shape.MaterialShapeDrawable(
                com.google.android.material.shape.ShapeAppearanceModel.builder()
                    .setAllCornerSizes(16 * density)
                    .build()
            ).apply {
                fillColor = ColorStateList.valueOf(palette.surfaceCard)
            }
            dialog.window?.setBackgroundDrawable(shapeDrawable)

            dialog.findViewById<android.widget.TextView>(androidx.appcompat.R.id.alertTitle)?.setTextColor(palette.textPrimary)
            dialog.findViewById<android.widget.TextView>(android.R.id.message)?.setTextColor(palette.textPrimary)
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)?.setTextColor(palette.brandPrimary)
        }

        dialog.show()
    }
}
