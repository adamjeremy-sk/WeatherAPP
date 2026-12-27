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
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.databinding.SectionAlertBannerBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/**
 * Live in-app alert surface. Reads active alerts from GlobalAlertCache,
 * displaying single alerts directly or multi-alert summary banners.
 * A tap opens the [AlertDetailsScreen], which follows every update of the banner.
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

    private val bannerBinding = SectionAlertBannerBinding.bind(binding.layoutAlertBanner.root)

    /** The one update waiting for the next expiry, if any. */
    private var pendingRefresh: Job? = null

    /** Told of every update, after it is drawn. */
    var onUpdated: (LocationItem, List<DisplayAlert>) -> Unit = { _, _ -> }

    /** The place of the last update. */
    private var shownLocation: LocationItem? = null

    private val detailsScreen = AlertDetailsScreen(
        activity, locationPreferences,
        trackDialog = { dialog -> (activity as? MainActivity)?.settingsDialogManager?.trackDialog(dialog) },
        onDismissAlert = { id -> shownLocation?.let { dismiss(id, it) } },
        onCacheChanged = { shownLocation?.let(::updateAlertBanner) }
    )

    /** Shows [currentLocation]'s active alerts now, and again just after the next of them expires (N-17). */
    fun updateAlertBanner(currentLocation: LocationItem) {
        val moment = now()
        shownLocation = currentLocation
        val alerts = DisplayAlert.activeAt(activity, locationPreferences, currentLocation, moment)
        showOnBanner(alerts, currentLocation)
        detailsScreen.update(alerts)
        onUpdated(currentLocation, alerts)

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

    private fun showOnBanner(alerts: List<DisplayAlert>, currentLocation: LocationItem) {
        // The most severe one comes first and gives the banner its colour.
        val first = alerts.firstOrNull()
        if (first == null) {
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

        val severityColor = first.colorIn(palette)
        binding.layoutAlertBanner.root.strokeColor = severityColor
        bannerBinding.tvAlertHeaderTitle.setTextColor(severityColor)
        bannerBinding.btnDismissAlert.setTextColor(severityColor)

        if (alerts.size == 1) showOne(first) else showSummary(alerts)

        // With several, each is dismissed where it can be read.
        bannerBinding.btnDismissAlert.visibility = if (alerts.size == 1) View.VISIBLE else View.GONE
        bannerBinding.btnDismissAlert.setOnClickListener { dismiss(first.id, currentLocation) }
        binding.layoutAlertBanner.root.setOnClickListener { detailsScreen.show(alerts) }
    }

    private fun showOne(alert: DisplayAlert) {
        bannerBinding.tvAlertHeaderTitle.text = alert.title
        bannerBinding.tvAlertHeadline.text = alert.headline

        // One of the two: the description is left to the details screen when there are instructions.
        val text = alert.instruction ?: alert.description
        bannerBinding.tvAlertInstructions.visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
        bannerBinding.tvAlertInstructions.text = text

        val details = listOfNotNull(alert.area, alert.times).joinToString("\n")
        bannerBinding.tvAlertDetails.visibility = if (details.isEmpty()) View.GONE else View.VISIBLE
        bannerBinding.tvAlertDetails.text = details

        bannerBinding.tvAlertSource.text = alert.source
    }

    /** How many there are; an emergency among them is named above that. */
    private fun showSummary(alerts: List<DisplayAlert>) {
        val emergencies = alerts.filter { it.isEmergency }.map { it.title }.distinct()
        val count = activity.resources.getQuantityString(R.plurals.alert_banner_count, alerts.size, alerts.size)
        val tapDetails = activity.getString(R.string.alert_banner_tap_details)
        val hasEmergency = emergencies.isNotEmpty()
        bannerBinding.tvAlertHeaderTitle.text = if (hasEmergency) emergencies.joinToString("\n") else count
        bannerBinding.tvAlertHeadline.text = if (hasEmergency) count else tapDetails
        bannerBinding.tvAlertInstructions.text = if (hasEmergency) tapDetails else ""
        bannerBinding.tvAlertInstructions.visibility = if (hasEmergency) View.VISIBLE else View.GONE
        bannerBinding.tvAlertDetails.visibility = View.GONE
        bannerBinding.tvAlertSource.text =
            alerts.map { it.source }.distinct().singleOrNull() ?: activity.getString(R.string.alert_banner_multiple_sources)
    }

    private fun dismiss(alertId: String, location: LocationItem) {
        Log.d(TAG, "Dismissing alert")
        locationPreferences.dismissAlert(alertId, location)
        updateAlertBanner(location)
    }
}
