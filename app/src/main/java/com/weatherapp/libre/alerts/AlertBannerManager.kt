package com.weatherapp.libre.alerts

import android.util.Log
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.MainActivity
import com.weatherapp.libre.R
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.routing.AlertProviderRouter
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.databinding.SectionAlertBannerBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * Live in-app alert surface. Reads active alerts from GlobalAlertCache,
 * displaying single alerts directly or multi-alert summary banners.
 */
class AlertBannerManager(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val locationPreferences: LocationPreferences,
    private val now: () -> Instant = Instant::now
) {
    companion object {
        private const val TAG = "AlertBannerManager"
    }

    private data class DisplayAlert(
        val id: String,
        val sourceName: String,
        val event: String,
        val headline: String,
        val instruction: String?,
        val areaDesc: String?,
        val severityLevel: Int, // 4 = extreme/red, 3 = severe/orange, 2 = moderate/yellow, 1 = minor/info
        val sent: String?,
        val expires: String?,
        val isTestFixture: Boolean = false
    )

    private val bannerBinding = SectionAlertBannerBinding.bind(binding.layoutAlertBanner.root)

    /** The one update waiting for the next expiry, if any. */
    private var pendingRefresh: Job? = null

    /** Shows [currentLocation]'s active alerts now, and again just after the next of them expires (N-17). */
    fun updateAlertBanner(currentLocation: LocationItem) {
        val moment = now()
        showActiveAlerts(currentLocation, moment)

        // Also when the pending refresh itself got here: it has done its waiting, so cancelling it stops nothing.
        pendingRefresh?.cancel()
        pendingRefresh = GlobalAlertCache.nextExpiry(activity, currentLocation, moment)?.let { expiry ->
            activity.lifecycleScope.launch {
                // At most a day, then it looks again: the milliseconds to an absurdly late expiry do not fit a Long.
                delay(minOf(Duration.between(moment, expiry).plusSeconds(1), Duration.ofDays(1)).toMillis())
                updateAlertBanner(currentLocation)
            }
        }
    }

    /**
     * The area and, when the send time and the expiry can be shown, both times; "until further notice" is for an
     * alert that has no expiry at all.
     */
    private fun detailsText(alert: DisplayAlert): String? {
        val area = alert.areaDesc?.takeIf { it.isNotBlank() }?.let { activity.getString(R.string.alert_label_area, it) }
        val issued = timeText(alert.sent, withZone = false)
        val expires = if (alert.expires == null) {
            activity.getString(R.string.alert_until_further_notice)
        } else {
            timeText(alert.expires, withZone = true)
        }
        if (issued == null || expires == null) return area
        val times = activity.getString(R.string.alert_label_issued_expires, issued, expires)
        return if (area == null) times else "$area\n$times"
    }

    /** [text]'s moment on the phone's clock, or null when it cannot be read or shown. */
    private fun timeText(text: String?, withZone: Boolean): String? {
        val moment = AlertTime.parseOrNull(text) ?: return null
        return try {
            AlertTime.formatter(activity, withZone).format(moment.atZone(ZoneId.systemDefault()))
        } catch (e: DateTimeException) {
            Log.w(TAG, "An alert time is out of range", e)
            null
        }
    }

    private fun showActiveAlerts(currentLocation: LocationItem, moment: Instant) {
        val isAlertsEnabled = locationPreferences.getAlertConsentState() == LocationPreferences.ALERT_CONSENT_OPT_IN
        val activeDisplayAlerts = mutableListOf<DisplayAlert>()

        val isCanada = currentLocation.countryCode.equals("CA", ignoreCase = true) ||
                currentLocation.country.equals("Canada", ignoreCase = true)
        val countryCode = currentLocation.countryCode?.uppercase(Locale.US) ?: ""
        val isMeteoAlarmEligible = AlertProviderRouter.METEOALARM_COUNTRY_CODES.contains(countryCode)

        // Read active alerts from GlobalAlertCache for both Canadian and MeteoAlarm-eligible locations
        if (isAlertsEnabled && (isCanada || isMeteoAlarmEligible)) {
            val globalAlerts = GlobalAlertCache.readAlertsForLocation(activity, currentLocation, moment)
            val unDismissedGlobal = globalAlerts.filter { !locationPreferences.isAlertDismissed(it.id, currentLocation) }
            for (alert in unDismissedGlobal) {
                val level = when (alert.severity) {
                    AlertSeverity.RED -> 4
                    AlertSeverity.ORANGE -> 3
                    AlertSeverity.YELLOW -> 2
                    else -> 1
                }
                val sourceLabel = when (alert.source) {
                    AlertSource.METEOALARM -> activity.getString(R.string.source_meteoalarm)
                    AlertSource.ECCC -> activity.getString(R.string.source_eccc_protocol)
                    else -> alert.source.name
                }
                activeDisplayAlerts.add(
                    DisplayAlert(
                        id = alert.id,
                        sourceName = sourceLabel,
                        event = alert.eventNative,
                        headline = alert.headline
                            ?: activity.getString(R.string.alert_in_effect_for, alert.eventNative, currentLocation.displayName),
                        instruction = alert.instruction ?: alert.description,
                        areaDesc = alert.areaDesc ?: currentLocation.displayName,
                        severityLevel = level,
                        sent = alert.sent,
                        expires = alert.expires,
                        isTestFixture = alert.isTest
                    )
                )
            }
        }

        if (activeDisplayAlerts.isEmpty()) {
            binding.layoutAlertBanner.root.visibility = View.GONE
            return
        }

        binding.layoutAlertBanner.root.visibility = View.VISIBLE
        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        binding.layoutAlertBanner.root.setCardBackgroundColor(palette.surfaceCard)

        bannerBinding.tvAlertHeadline.setTextColor(palette.textPrimary)
        bannerBinding.tvAlertInstructions.setTextColor(palette.textSecondary)
        bannerBinding.tvAlertDetails.setTextColor(palette.textSecondary)
        bannerBinding.tvAlertSource.setTextColor(palette.textSecondary)

        if (activeDisplayAlerts.size == 1) {
            val alert = activeDisplayAlerts.first()
            val event = alert.event.uppercase(Locale.getDefault())
            bannerBinding.tvAlertHeaderTitle.text =
                if (alert.isTestFixture) activity.getString(R.string.alert_test_prefix, event) else "🚨 $event"
            bannerBinding.tvAlertHeadline.text = alert.headline

            if (!alert.instruction.isNullOrBlank()) {
                bannerBinding.tvAlertInstructions.visibility = View.VISIBLE
                bannerBinding.tvAlertInstructions.text = alert.instruction
            } else {
                bannerBinding.tvAlertInstructions.visibility = View.GONE
            }

            val details = detailsText(alert)
            if (details != null) {
                bannerBinding.tvAlertDetails.visibility = View.VISIBLE
                bannerBinding.tvAlertDetails.text = details
            } else {
                bannerBinding.tvAlertDetails.visibility = View.GONE
            }

            bannerBinding.tvAlertSource.text = alert.sourceName

            val severityColor = when (alert.severityLevel) {
                4 -> palette.alertExtreme
                3 -> palette.alertSevere
                2 -> palette.alertModerate
                else -> palette.alertMinor
            }

            binding.layoutAlertBanner.root.strokeColor = severityColor
            bannerBinding.tvAlertHeaderTitle.setTextColor(severityColor)
            bannerBinding.btnDismissAlert.setTextColor(severityColor)

            bannerBinding.btnDismissAlert.setOnClickListener {
                Log.d(TAG, "Dismissing alert")
                locationPreferences.dismissAlert(alert.id, currentLocation)
                updateAlertBanner(currentLocation)
            }

            binding.layoutAlertBanner.root.setOnClickListener {
                (activity as? MainActivity)?.settingsDialogManager?.showAlertLogScreen()
            }
        } else {
            // Multiple Active Alerts Summary View
            val alertCount = activeDisplayAlerts.size
            bannerBinding.tvAlertHeaderTitle.text = activity.getString(R.string.alert_banner_count, alertCount)
            bannerBinding.tvAlertHeadline.text = activity.getString(R.string.alert_banner_tap_details)
            bannerBinding.tvAlertInstructions.text = ""
            bannerBinding.tvAlertInstructions.visibility = View.GONE
            bannerBinding.tvAlertDetails.visibility = View.GONE
            bannerBinding.tvAlertSource.text = activity.getString(R.string.alert_banner_multiple_sources)

            val maxSeverityLevel = activeDisplayAlerts.maxOf { it.severityLevel }
            val severityColor = when (maxSeverityLevel) {
                4 -> palette.alertExtreme
                3 -> palette.alertSevere
                2 -> palette.alertModerate
                else -> palette.alertMinor
            }

            binding.layoutAlertBanner.root.strokeColor = severityColor
            bannerBinding.tvAlertHeaderTitle.setTextColor(severityColor)
            bannerBinding.btnDismissAlert.setTextColor(severityColor)

            bannerBinding.btnDismissAlert.setOnClickListener {
                val topAlert = activeDisplayAlerts.first()
                Log.d(TAG, "Dismissing top alert")
                locationPreferences.dismissAlert(topAlert.id, currentLocation)
                updateAlertBanner(currentLocation)
            }

            binding.layoutAlertBanner.root.setOnClickListener {
                (activity as? MainActivity)?.settingsDialogManager?.showAlertLogScreen()
            }
        }
    }
}
