// A phone with a saved place in Duluth, or more places, for tests: answers of the U.S. National Weather Service go through the real provider, worker, cache and notifications.
package com.weatherapp.libre.alerts

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.weatherapp.libre.CacheInspector
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import com.weatherapp.libre.alerts.providers.nws.NwsProvider
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import com.weatherapp.libre.alerts.workers.KnownAlert
import com.weatherapp.libre.alerts.workers.KnownAlerts
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationManager
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale

/**
 * For a Robolectric test with [RecordingNotificationManager] among its shadows. The worker, the cache and the provider use the
 * clock of the computer, so time does not pass there: [pass] moves the stored times back instead. Times are minutes from the start.
 */
internal class NwsSyncRig(private val places: List<LocationItem> = listOf(DULUTH)) {

    /** Keeps every post as (id, with sound): a later one hides an earlier one of the same id. */
    @Implements(NotificationManager::class)
    class RecordingNotificationManager : ShadowNotificationManager() {
        @Implementation
        override fun notify(tag: String?, id: Int, notification: Notification) {
            // A silent notification leaves the sound to a group summary that does not exist.
            posts.add(id to (notification.groupAlertBehavior != Notification.GROUP_ALERT_SUMMARY))
            super.notify(tag, id, notification)
        }

        companion object {
            val posts = mutableListOf<Pair<Int, Boolean>>()
        }
    }

    val context: Context = RuntimeEnvironment.getApplication()
    val preferences: LocationPreferences
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private var start = Instant.now()
    private var passed = 0L

    /** What the service answers for a place: a body, an [HttpStatusException] for another status than 200, or another one for no answer. */
    var answer: (LocationItem) -> String = { NwsRecordings.answerWith(emptyList()) }

    /** The places that were asked for, in turn, and how often the provider waited before it asked again. */
    val requests = mutableListOf<LocationItem>()
    var waits = 0

    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val point = chain.request().url.queryParameter("point")
        val place = places.first { String.format(Locale.US, "%.4f,%.4f", it.latitude, it.longitude) == point }
        requests += place
        val (code, body) = try {
            200 to answer(place)
        } catch (e: HttpStatusException) {
            e.code to ""
        }
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("Status $code").body(body.toResponseBody()).build()
    }.build()

    init {
        for (name in listOf("weather_location_prefs", "global_alert_cache_prefs", "alert_log_prefs")) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        preferences = LocationPreferences(context)
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        preferences.saveTabCount(places.size)
        places.forEachIndexed { tab, place -> preferences.saveTabLocation(tab, place) }
        manager.cancelAll()
        allowNotifications(true)
        startPhone(1)
    }

    /** The moment [minutes] after the start of the test. */
    fun time(minutes: Long): Instant = start + Duration.ofMinutes(minutes - passed)

    fun pass(minutes: Long) {
        val now = Instant.now()
        val shift = Duration.between(start, now).minusMinutes(minutes)
        val cache = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)
        for ((key, value) in cache.all) {
            if (!key.startsWith(GlobalAlertCache.ENTRY_PREFIX)) continue
            val entry = JsonParser.parseString(value as String).asJsonObject
            for (alert in entry.getAsJsonArray("alerts").map { it.asJsonObject }) {
                val expires = alert.get("expires")?.asString ?: continue
                alert.addProperty("expires", NwsRecordings.text(OffsetDateTime.parse(expires).toInstant() + shift))
            }
            cache.edit().putString(key, entry.toString()).commit()
        }
        start = now
        passed += minutes
    }

    fun allowNotifications(areAllowed: Boolean) = shadowOf(context as Application).run {
        if (areAllowed) grantPermissions(Manifest.permission.POST_NOTIFICATIONS) else denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Starts the phone for the [count]th time: Android drops the notifications. */
    fun startPhone(count: Int) {
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, count)
        manager.cancelAll()
    }

    /** Clears the cache as in the settings; the result is what the sync after it is told. */
    fun clearCache(): Map<String, Map<String, KnownAlert>> {
        var known = emptyMap<String, Map<String, KnownAlert>>()
        CacheInspector.clearWeatherCache(context, preferences) { _, alerts -> known = alerts }
        return known
    }

    /** One run of the worker, with another service than the NWS when there is an [other]; the result is [state]. */
    fun sync(known: Map<String, Map<String, KnownAlert>> = emptyMap(), other: AlertProvider? = null): String {
        RecordingNotificationManager.posts.clear()
        val worker = TestListenableWorkerBuilder.from(context, AlertSyncWorker::class.java).setInputData(KnownAlerts.toInput(known)).build()
        worker.providerOverride = other ?: NwsProvider(worker::heldAlerts, client, waitBeforeAskingAgain = { waits++ })
        runBlocking { worker.doWork() }
        return state()
    }

    /** One run of the worker while the service lists [alerts] for every place. */
    fun syncListing(vararg alerts: JsonObject): String {
        answer = { NwsRecordings.answerWith(alerts.toList()) }
        return sync()
    }

    fun shownAt(place: LocationItem): List<UnifiedAlert> = GlobalAlertCache.readAlertsForLocation(context, place)

    /** The sounds and silent posts of the last sync for [alert], such as [false, true]. */
    fun postsOf(alert: UnifiedAlert, place: LocationItem): List<Boolean> =
        idOf(alert, place).let { id -> RecordingNotificationManager.posts.filter { it.first == id }.map { it.second } }

    fun notificationOf(alert: UnifiedAlert, place: LocationItem): Notification? =
        idOf(alert, place).let { id -> manager.activeNotifications.firstOrNull { it.id == id }?.notification }

    /** How many sounds the last sync made, for whatever alert. */
    fun soundCount(): Int = RecordingNotificationManager.posts.count { (_, withSound) -> withSound }

    fun notificationCount(): Int = manager.activeNotifications.size

    private fun idOf(alert: UnifiedAlert, place: LocationItem) = AlertNotificationHelper.notificationIdFor(GlobalAlertCache.chainKeyOf(alert), place)

    /** Such as "a in the app only, b sound, c silent, d stays": the alerts at the first place, and what the last sync did with their notifications. */
    fun state(place: LocationItem = places.first()): String {
        val texts = shownAt(place).sortedBy { it.id }.map { alert ->
            val notification = notificationOf(alert, place)
            val posts = postsOf(alert, place)
            val what = when {
                notification == null -> "in the app only"
                shadowOf(notification.contentIntent).savedIntent.getStringExtra("EXTRA_ALERT_ID") != alert.id -> "has the notification of another"
                posts.count { it } > 1 -> "sounds twice"
                true in posts -> "sound"
                posts.isNotEmpty() -> "silent"
                else -> "stays"
            }
            "${alert.id} $what"
        }
        val strays = notificationCount() - places.distinct().sumOf { at -> shownAt(at).count { notificationOf(it, at) != null } }
        return (texts + if (strays == 0) emptyList() else listOf("$strays stray")).joinToString()
    }

    companion object {
        /** Two of the places whose answers were recorded. */
        val DULUTH = LocationItem(
            id = 1L, name = "Duluth", admin1 = "Minnesota", country = "United States", countryCode = "US", latitude = 46.7867, longitude = -92.1005
        )
        val NEWARK = LocationItem(
            id = 2L, name = "Newark", admin1 = "New Jersey", country = "United States", countryCode = "US", latitude = 40.762, longitude = -74.395
        )
    }
}
