// A phone with a saved place in Berlin, or more places, for tests: made-up MeteoGate warnings go through the real provider, worker, cache and notifications.
package com.weatherapp.libre.alerts

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.gson.JsonParser
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.square
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import com.weatherapp.libre.alerts.providers.MeteoAlarmProvider
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateAttempts
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailMemo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLiveLinks
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import kotlinx.coroutines.runBlocking
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.Instant

/** For a Robolectric test. [cacheDirectory] is a new folder of the test; the clock starts at [startMillis]. */
class MeteoGateSyncRig(
    private val cacheDirectory: File,
    private val places: List<LocationItem> = listOf(BERLIN),
    private val startMillis: Long = T0,
    pageSize: Int = 100
) {

    val context: Context = RuntimeEnvironment.getApplication()
    var clock = startMillis
    val service = FakeMeteoGate({ clock }, pageSize)
    private var liveLinks = MeteoGateLiveLinks()
    private var memo = MeteoGateDetailMemo()
    private var attempts = MeteoGateAttempts()
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        for (name in listOf("weather_location_prefs", "global_alert_cache_prefs", "alert_log_prefs")) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        shadowOf(context as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE).edit()
            .putInt("app_location_tab_count", places.size)
            .putInt("app_alert_consent_state", LocationPreferences.ALERT_CONSENT_OPT_IN)
            .commit()
        places.forEachIndexed { tab, place -> LocationPreferences(context).saveTabLocation(tab, place) }
        manager.cancelAll()
    }

    fun at(minutes: Long) {
        clock = startMillis + minutes * MINUTE
    }

    /** A warning around Berlin, sent now unless [sentMillis] says otherwise; it is in force on [days] of January 2099. */
    fun add(
        id: String,
        sentMillis: Long = clock,
        shape: String = BERLIN_SHAPE,
        level: String = ORANGE,
        type: String? = null,
        references: List<String> = emptyList(),
        msgType: String = "Alert",
        days: IntRange = 1..2,
        sender: String = "sender@test",
        area: Int = 0,
        senderName: String? = null
    ) {
        // Listed although it starts in 2099: the days only say how the warnings follow each other.
        service.alwaysActive += id
        service.addWarning(
            id, sentMillis, shape = shape, level = level, type = type, msgType = msgType, area = area, sender = sender, senderName = senderName,
            references = references.joinToString(" ") { "sender@test,cap.$it,2026-12-14T19:00:00+00:00" }.ifEmpty { null },
            // GlobalAlertCache drops expired alerts by the real clock, so everything expires in 2099.
            onsetMillis = day(days.first), expiresMillis = day(days.last)
        )
    }

    private fun day(number: Int): Long = Instant.parse("2099-01-01T00:00:00Z").toEpochMilli() + (number - 1) * 24 * HOUR

    fun provider() = MeteoAlarmProvider(
        api = service,
        detailMemo = memo,
        nowMillis = { clock },
        cacheDirectory = cacheDirectory,
        liveLinks = liveLinks,
        phoneLanguage = { "en" },
        attempts = attempts
    )

    fun fetch(location: LocationItem = BERLIN): AlertFetchResult = runBlocking { provider().fetchAlertsForLocation(location) }

    /** Forgets what only the process remembers. */
    fun restartProcess() {
        liveLinks = MeteoGateLiveLinks()
        memo = MeteoGateDetailMemo()
        attempts = MeteoGateAttempts()
    }

    /** Loses the kept listings, as when Android empties the cache folder. */
    fun loseListings() {
        check(File(cacheDirectory, "meteogate").deleteRecursively())
    }

    /** The areas in the kept listing of Germany, such as "parts 0 ended" or "parts 1 in force". */
    fun keptAreas(): List<String> =
        JsonParser.parseString(File(cacheDirectory, "meteogate/DE.json").readText()).asJsonObject["areas"].asJsonArray.map { it.asJsonObject }
            .map { "${it["alertId"].asString} ${it["indexArea"].asInt} ${if (it["isEnded"].asBoolean) "ended" else "in force"}" }

    /** One run of the worker at [minutes] after T0; the banner's alerts and the notifications after it, as one text. */
    fun sync(minutes: Long, provider: AlertProvider = provider()): String {
        at(minutes)
        val worker = TestListenableWorkerBuilder.from(context, AlertSyncWorker::class.java).build()
        worker.providerOverride = provider
        runBlocking { worker.doWork() }
        return state()
    }

    /**
     * Takes the alerts that have expired by the rig's clock out of the cache, with their notifications. The worker does so
     * before each fetch, by the real clock.
     */
    fun removeExpired() {
        for (place in places) for (alert in GlobalAlertCache.removeExpiredForLocation(context, place, Instant.ofEpochMilli(clock))) {
            AlertNotificationHelper.cancelChainNotification(context, GlobalAlertCache.chainKeyOf(alert), place)
        }
    }

    /** What the banner shows at [place]; an alert that has expired by the rig's clock only is still among it. */
    fun shownAt(place: LocationItem): List<UnifiedAlert> = GlobalAlertCache.readAlertsForLocation(context, place)

    /** The notification of [alert] at [place]. */
    fun notificationOf(alert: UnifiedAlert, place: LocationItem): Notification? =
        AlertNotificationHelper.notificationIdFor(GlobalAlertCache.chainKeyOf(alert), place)
            .let { id -> manager.activeNotifications.firstOrNull { it.id == id }?.notification }

    fun notificationCount(): Int = manager.activeNotifications.size

    /** The time named [field] of the kept listing of Germany, such as "fullAtMillis"; 0 when there is none. */
    fun keptTime(field: String): Long = File(cacheDirectory, "meteogate/DE.json").takeIf { it.isFile }
        ?.let { JsonParser.parseString(it.readText()).asJsonObject[field].asLong } ?: 0L

    /** Such as "old (silent), other (sound)": every alert in the banner with its notification; a stray one is named too. */
    private fun state(): String {
        val alerts = GlobalAlertCache.readAlertsForLocation(context, BERLIN)
        val shown = manager.activeNotifications.associateBy { it.id }.toMutableMap()
        val texts = alerts.map { alert ->
            val notification = shown.remove(AlertNotificationHelper.notificationIdFor(GlobalAlertCache.chainKeyOf(alert), BERLIN))?.notification
            val sound = when {
                notification == null -> "no notification"
                notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.contains(alert.id) != true -> "stale notification"
                // A silent notification leaves the sound to a group summary that does not exist.
                notification.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY -> "silent"
                else -> "sound"
            }
            "${alert.id.removePrefix("cap.")} ($sound)"
        }
        return (texts.sorted() + shown.values.map { "stray notification" }).joinToString()
    }

    companion object {
        // A fixed clock (AGENTS.md rule 20): 2026-12-15T00:00:00Z.
        const val T0 = 1_797_292_800_000L
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val YELLOW = "2; yellow; Moderate"
        const val ORANGE = "3; orange; Severe"
        const val RED = "4; red; Extreme"
        const val WIND = "1; Wind"
        val BERLIN_SHAPE = square(13.0, 52.0, 14.0, 53.0)
    }
}
