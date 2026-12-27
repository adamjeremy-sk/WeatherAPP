// Tests that another language of the phone, or of the app alone, reaches what is outside the app's screens: the widgets and the names of the notification channels.
package com.weatherapp.libre

import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.TextView
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.rails.RepoRoot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class LanguageChangeTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        initializeWorkManagerWithoutWidgetSync(context)
    }

    /**
     * Android sends this to the app after a change of the phone's language and, since Android 13, after one of the app's own
     * (LocaleManagerService.notifyAppWhoseLocaleChanged, read in the system of Android 14), to receivers in the manifest too.
     */
    private fun changeLanguageTo(language: String) {
        RuntimeEnvironment.setQualifiers("+$language")
        context.sendBroadcast(Intent(Intent.ACTION_LOCALE_CHANGED).setPackage(context.packageName))
        idle()
    }

    private fun idle() = shadowOf(context.mainLooper).idle()

    private fun channelNames(): List<String> =
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notificationChannels.map { it.name.toString() }

    @Test
    fun theChannelsGetTheirNamesInTheNewLanguage() {
        AlertNotificationHelper.createNotificationChannels(context)
        assertEquals(setOf("Severe weather alerts", "Weather watches and statements"), channelNames().toSet())

        changeLanguageTo("fr")

        assertEquals(setOf("Alertes météo importantes", "Veilles et bulletins météo"), channelNames().toSet())
    }

    /** Android keeps what the user set for a channel as long as it is not deleted, so nothing may delete one or make another. */
    @Test
    fun theChannelsStayTheSameOnes() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        AlertNotificationHelper.createNotificationChannels(context)
        val ids = listOf(AlertNotificationHelper.CHANNEL_SEVERE_ID, AlertNotificationHelper.CHANNEL_DEFAULT_ID)
        assertEquals(listOf(NotificationManager.IMPORTANCE_HIGH, NotificationManager.IMPORTANCE_DEFAULT), ids.map { manager.getNotificationChannel(it).importance })
        // As the user can set them in the system settings
        for (id in ids) manager.getNotificationChannel(id).apply { importance = NotificationManager.IMPORTANCE_LOW; enableVibration(false); setShowBadge(false) }

        changeLanguageTo("fr")

        assertEquals(ids.toSet(), manager.notificationChannels.map { it.id }.toSet())
        for (id in ids) manager.getNotificationChannel(id).let {
            assertEquals(id, listOf(NotificationManager.IMPORTANCE_LOW, false, false), listOf(it.importance, it.shouldVibrate(), it.canShowBadge()))
        }
    }

    /** Robolectric gives a channel back that was deleted and made again, as Android does, so the code itself is looked at. */
    @Test
    fun noCodeDeletesAChannel() {
        val sources = File(RepoRoot.find(), "app/src/main/java").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("Only ${sources.size} files", sources.size >= 100)
        assertEquals(emptyList<String>(), sources.filter { "deleteNotificationChannel" in it.readText() }.map { it.name })
    }

    @Test
    fun withoutChannelsNoneIsMade() {
        changeLanguageTo("fr")
        assertEquals(emptyList<String>(), channelNames())
    }

    @Test
    fun aWidgetIsDrawnAgainInTheNewLanguage() {
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        val id = manager.createWidget(WeatherWidgetProvider4x2::class.java, R.layout.widget_layout_4x2)
        manager.addBoundWidget(id, AppWidgetProviderInfo().also {
            it.provider = ComponentName(context, WeatherWidgetProvider4x2::class.java)
            it.initialLayout = R.layout.widget_layout_4x2
        })
        endTheSyncOfANewWidget(context)
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(context, id) }
        idle()
        fun shown() = manager.getViewFor(id).findViewById<TextView>(R.id.tv_widget_condition).text.toString()
        assertEquals("No cached weather data", shown())

        changeLanguageTo("fr")

        repeat(1000) {
            idle()
            if (shown() == "Aucune donnée météo en cache") return
            Thread.sleep(5)
        }
        throw AssertionError("The widget still shows: ${shown()}")
    }

    /** Drawn with a forecast; the names of the places and "AM" do not come from the string files. */
    @Test
    @Config(qualifiers = "ru")
    fun everyTextOfAWidgetComesFromTheStringFiles() {
        ShadowSettings.set24HourTimeFormat(true)
        val preferences = LocationPreferences(context)
        preferences.saveTabCount(1)
        preferences.saveTabLocation(0, edmonton.copy(name = "Эдмонтон"))
        preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.0)
        for ((provider, layout) in listOf(
            WeatherWidgetProvider4x2::class.java to R.layout.widget_layout_4x2, WeatherWidgetProvider4x1::class.java to R.layout.widget_layout_4x1,
            WeatherWidgetProvider2x1::class.java to R.layout.widget_layout_2x1
        )) {
            val manager = shadowOf(AppWidgetManager.getInstance(context))
            val id = manager.createWidget(provider, layout)
            manager.addBoundWidget(id, AppWidgetProviderInfo().also {
                it.provider = ComponentName(context, provider)
                it.initialLayout = layout
            })
            endTheSyncOfANewWidget(context)
            runBlocking { WidgetSyncWorker.rebuildAndUpdate(OtherLettersContext(context), id) }
            idle()
            val texts = manager.getViewFor(id).withDescendants().filter { it.visibility == View.VISIBLE }.flatMap { listOf((it as? TextView)?.text, it.contentDescription) }
                .mapNotNull { it?.toString() }.filter { it.isNotEmpty() }
            assertTrue("Only $texts", texts.size >= 6)
            assertEquals(emptyList<String>(), texts.filter(OtherLettersContext::hasLatinLetter))
        }
    }
}
