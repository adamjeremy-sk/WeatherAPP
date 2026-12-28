// The screen with the full text of every warning in force at the shown place, opened by a tap on the alert banner.
package com.weatherapp.libre.alerts

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.style.URLSpan
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.UrlConfig
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.databinding.DialogAlertDetailsBinding
import com.weatherapp.libre.databinding.SectionAlertBannerBinding
import com.weatherapp.libre.databinding.SectionMeteoalarmNoteBinding
import com.weatherapp.libre.settings.getAaaTitleColor
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

/**
 * [trackDialog] puts the dialog on the stack of the app's screens. [onDismissAlert] gets the id of a warning that the
 * user dismisses; [onCacheChanged] is called when a sync changes the stored warnings while the screen is open. The
 * caller answers both with [update].
 */
class AlertDetailsScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit,
    private val onDismissAlert: (id: String) -> Unit,
    private val onCacheChanged: () -> Unit
) {

    /** The open screen: its window, its views and the warnings on it. */
    private class Open(val dialog: Dialog, val views: DialogAlertDetailsBinding, val palette: ColorPalette) {
        var alerts: List<DisplayAlert> = emptyList()
    }

    private var open: Open? = null

    /** Opens the screen with [alerts], in this order; nothing happens when it is open already. */
    fun show(alerts: List<DisplayAlert>) {
        if (open != null || alerts.isEmpty() || activity.isFinishing || activity.isDestroyed) return

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val views = DialogAlertDetailsBinding.inflate(activity.layoutInflater)
        val dialog = FollowingDialog()
        dialog.setContentView(views.root)
        styleHeader(views, palette)
        views.btnBack.setOnClickListener { dialog.dismiss() }

        open = Open(dialog, views, palette)
        update(alerts)
        trackDialog(dialog)
        dialog.show()
    }

    /** Shows [alerts] on the open screen instead of what is there, and closes it when there are none. */
    fun update(alerts: List<DisplayAlert>) {
        val open = open ?: return
        if (alerts.isEmpty()) return open.dialog.dismiss()
        if (alerts == open.alerts) return
        open.alerts = alerts
        open.views.layoutAlertDetails.removeAllViews()
        for (alert in alerts) addCard(open, alert)
    }

    private fun styleHeader(views: DialogAlertDetailsBinding, palette: ColorPalette) {
        val titleColor = getAaaTitleColor(palette.surfaceCard)
        views.root.setBackgroundColor(palette.backgroundLight)
        views.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        views.cardHeader.strokeColor = palette.dividerColor
        views.btnBack.setColorFilter(titleColor)
        views.tvHeaderTitle.setTextColor(titleColor)
    }

    /** One warning, on a card like the banner's. */
    private fun addCard(open: Open, alert: DisplayAlert) {
        val card = SectionAlertBannerBinding.inflate(activity.layoutInflater, open.views.layoutAlertDetails, true)
        val color = alert.colorIn(open.palette)
        card.root.setCardBackgroundColor(open.palette.surfaceCard)
        card.root.strokeColor = color
        card.tvAlertHeaderTitle.setTextColor(color)
        ControlColours(open.palette).colourAll(card.btnDismissAlert)
        card.btnDismissAlert.setTextColor(color)
        card.tvAlertHeadline.setTextColor(open.palette.textPrimary)
        for (view in listOf(card.tvAlertInstructions, card.tvAlertDetails, card.tvAlertSource)) view.setTextColor(open.palette.textSecondary)

        card.tvAlertHeaderTitle.text = alert.title
        card.tvAlertHeadline.text = alert.headline
        card.tvAlertSource.text = listOfNotNull(alert.source, alert.issuer).joinToString("\n")

        val instructions = alert.instruction?.takeIf { it.isNotBlank() }?.let { "${activity.getString(R.string.alert_label_instructions)}\n$it" }
        val description = alert.description?.takeIf { it.isNotBlank() }?.let { "${activity.getString(R.string.alert_label_description)}\n$it" }
        val body = listOfNotNull(instructions, description).joinToString("\n\n")
        card.tvAlertInstructions.text = body
        card.tvAlertInstructions.visibility = if (body.isEmpty()) View.GONE else View.VISIBLE

        val details = listOfNotNull(alert.area, alert.times ?: alert.issuedOnly ?: alert.expiry).joinToString("\n")
        card.tvAlertDetails.text = details
        card.tvAlertDetails.visibility = if (details.isEmpty()) View.GONE else View.VISIBLE

        if (alert.isFromMeteoAlarm) addMeteoAlarmNote(card, open.palette)

        card.btnDismissAlert.contentDescription = activity.getString(R.string.cd_dismiss_alert, alert.event)
        card.btnDismissAlert.setOnClickListener { onDismissAlert(alert.id) }
    }

    /** What MeteoAlarm's terms ask for under its warnings: its disclaimer, with the address of its website as a link. */
    private fun addMeteoAlarmNote(card: SectionAlertBannerBinding, palette: ColorPalette) {
        val note = SectionMeteoalarmNoteBinding.inflate(activity.layoutInflater, card.tvAlertSource.parent as ViewGroup, true)
        note.tvMeteoAlarmNoteTitle.setTextColor(palette.textSecondary)
        note.tvMeteoAlarmNote.setTextColor(palette.textSecondary)
        note.tvMeteoAlarmNote.setLinkTextColor(palette.textPrimary)

        val text = SpannableString(activity.getString(R.string.meteoalarm_disclaimer))
        val address = Uri.parse(UrlConfig.URL_METEOALARM).host.orEmpty()
        for (found in Regex.fromLiteral(address).findAll(text)) {
            text.setSpan(URLSpan(UrlConfig.URL_METEOALARM), found.range.first, found.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        note.tvMeteoAlarmNote.text = text
        // The whole text, not only the address: a line of small letters is too low to be touched.
        note.tvMeteoAlarmNote.setOnClickListener { openMeteoAlarm() }
    }

    private fun openMeteoAlarm() {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UrlConfig.URL_METEOALARM)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, activity.getString(R.string.toast_could_not_open_browser), Toast.LENGTH_SHORT).show()
        }
    }

    /** Listens to the stored warnings from its opening to its closing. */
    private inner class FollowingDialog : Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar) {
        private val stored = activity.getSharedPreferences(GlobalAlertCache.PREFS_NAME, AppCompatActivity.MODE_PRIVATE)

        // Held here: the preferences keep only a weak reference to it.
        private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> onCacheChanged() }

        override fun onStart() {
            super.onStart()
            stored.registerOnSharedPreferenceChangeListener(listener)
        }

        override fun onStop() {
            stored.unregisterOnSharedPreferenceChangeListener(listener)
            open = null
            super.onStop()
        }
    }
}
