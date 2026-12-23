package com.weatherapp.libre.almanac

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.util.Log
import android.widget.Toast
import com.weatherapp.libre.AstroDisplayTime
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.lunar.EclipseType
import com.weatherapp.libre.lunar.LunarCalculator
import java.time.ZoneId
import kotlin.math.roundToInt

object CalendarIntentHelper {

    /** [zoneId] is the place's zone: an event without an instant of its own begins at its noon. */
    fun launchCalendarEvent(context: Context, day: MoonAlmanacDay, zoneId: ZoneId) {
        val prefs = LocationPreferences(context)
        val leadMins = prefs.getLunarReminderLeadTimeMinutes()

        val leadStr = when (leadMins) {
            60 -> context.getString(R.string.lead_time_1_hour)
            720 -> context.getString(R.string.lead_time_12_hours)
            2880 -> context.getString(R.string.lead_time_48_hours)
            else -> context.getString(R.string.lead_time_24_hours)
        }

        val eventTitle = if (day.eclipseInfo != null) {
            when (day.eclipseInfo.type) {
                EclipseType.TOTAL -> context.getString(R.string.eclipse_total)
                EclipseType.PARTIAL -> context.getString(R.string.eclipse_partial)
                EclipseType.PENUMBRAL -> context.getString(R.string.eclipse_penumbral)
            }
        } else {
            val formattedPhase = LunarCalculator.formatPhaseDisplay(day.primaryPhase)
            formattedPhase.phaseNameWithEmoji
        }

        val pct = (day.primaryPhase.illuminationFraction * 100).roundToInt().coerceIn(0, 100)
        val eventDesc = context.getString(R.string.calendar_event_desc_format, pct, leadStr)

        val start = day.eclipseInfo?.peakInstant
            ?: day.exactPhasePeakTime
            ?: day.date.atTime(12, 0).atZone(zoneId).toInstant()
        val startMillis = AstroDisplayTime.nearestMinute(start).toEpochMilli()

        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, eventTitle)
            putExtra(CalendarContract.Events.DESCRIPTION, eventDesc)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMillis + 3600000L) // 1 hour duration
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w("CalendarIntentHelper", "No calendar app to open the event")
            Toast.makeText(context, R.string.toast_no_calendar_app, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.w("CalendarIntentHelper", "Calendar event not opened (${e.javaClass.simpleName})")
        }
    }
}
