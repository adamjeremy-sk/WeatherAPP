// What the drawer sends to other apps about the project: the donation page and the text that shares the app.
package com.weatherapp.libre.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.R
import com.weatherapp.libre.SettingsDialogManager.Companion.PLAY_STORE_URL
import com.weatherapp.libre.SettingsDialogManager.Companion.WEBSITE_URL
import com.weatherapp.libre.UrlConfig

class ProjectLinks(private val activity: AppCompatActivity) {

    fun openDonationPage() {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UrlConfig.URL_KOFI)))
        } catch (e: Exception) {
            Toast.makeText(activity, activity.getString(R.string.toast_could_not_open_browser), Toast.LENGTH_SHORT).show()
        }
    }

    fun shareProject() {
        val message = activity.getString(R.string.share_message_body, PLAY_STORE_URL, WEBSITE_URL)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(sendIntent, activity.getString(R.string.share_chooser_title))
        activity.startActivity(chooser)
    }
}
