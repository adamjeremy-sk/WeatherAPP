package com.weatherapp.libre.alerts

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.MainActivity
import com.weatherapp.libre.R
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object AlertNotificationHelper {

    const val CHANNEL_SEVERE_ID = "eccc_severe_alerts_channel"
    const val CHANNEL_SEVERE_NAME = "Severe Weather Alerts (ECCC)"

    const val CHANNEL_DEFAULT_ID = "eccc_watches_channel"
    const val CHANNEL_DEFAULT_NAME = "Weather Watches and Statements (ECCC)"

    fun notificationIdFor(chainKey: String, location: LocationItem): Int =
        notificationIdFor(chainKey, GlobalAlertCache.cacheKey(location))

    /** The same id from a location's [cacheKey] in [GlobalAlertCache]. */
    private fun notificationIdFor(chainKey: String, cacheKey: String): Int = "${chainKey}_$cacheKey".hashCode()

    fun cancelChainNotification(context: Context, chainKey: String, location: LocationItem) =
        cancelChainNotification(context, chainKey, GlobalAlertCache.cacheKey(location))

    /** For a caller that has only the location's [cacheKey] in [GlobalAlertCache]. */
    fun cancelChainNotification(context: Context, chainKey: String, cacheKey: String) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(notificationIdFor(chainKey, cacheKey))
    }

    /**
     * Cancels the app's notifications on the two alert channels whose id is not in [keepIds], and returns the ids it
     * cancelled; other channels are left alone.
     */
    fun cancelUnbackedAlertNotifications(context: Context, keepIds: Set<Int>): Set<Int> {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val unbacked = notificationManager.activeNotifications.filter { shown ->
            val channelId = shown.notification.channelId
            (channelId == CHANNEL_SEVERE_ID || channelId == CHANNEL_DEFAULT_ID) && shown.id !in keepIds
        }
        for (shown in unbacked) notificationManager.cancel(shown.tag, shown.id)
        return unbacked.map { it.id }.toSet()
    }

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val severeChannel = NotificationChannel(
                CHANNEL_SEVERE_ID,
                CHANNEL_SEVERE_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Severe weather warnings and emergency CAP-CP alerts from Environment and Climate Change Canada"
                enableVibration(true)
            }

            val defaultChannel = NotificationChannel(
                CHANNEL_DEFAULT_ID,
                CHANNEL_DEFAULT_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Weather watches, advisories, and special weather statements from Environment and Climate Change Canada"
            }

            notificationManager.createNotificationChannel(severeChannel)
            notificationManager.createNotificationChannel(defaultChannel)
        }
    }



    fun postUnifiedAlertNotification(
        context: Context,
        alert: UnifiedAlert,
        location: LocationItem,
        timezoneStr: String? = null,
        isTestFixture: Boolean = false,
        silent: Boolean = false
    ) {
        val prefs = LocationPreferences(context)
        if (!isTestFixture && prefs.getAlertConsentState() != LocationPreferences.ALERT_CONSENT_OPT_IN) {
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return
            }
        }

        // An alert that has expired is not posted; one that will expire is removed by Android at that moment,
        // without network and without the app running (N-12).
        val now = Instant.now()
        val expiresAt = expiryInstantOf(alert.expires)
        if (expiresAt != null && !expiresAt.isAfter(now)) {
            return
        }

        createNotificationChannels(context)

        val isSevere = alert.severity == AlertSeverity.RED || alert.severity == AlertSeverity.ORANGE
        val channelId = if (isSevere) CHANNEL_SEVERE_ID else CHANNEL_DEFAULT_ID

        val zoneId = try {
            if (!timezoneStr.isNull_or_blank_compat()) ZoneId.of(timezoneStr) else ZoneId.systemDefault()
        } catch (e: Exception) {
            ZoneId.systemDefault()
        }

        val dateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d • h:mm a", Locale.getDefault())
        val expiresStr = alert.expires?.let {
            try {
                java.time.Instant.parse(it).atZone(zoneId).format(dateFormatter)
            } catch (e: Exception) {
                it
            }
        } ?: "Until further notice"

        val titlePrefix = if (isTestFixture) "TEST — " else "🚨 "
        val eventTitle = "$titlePrefix${alert.eventNative}"

        val areaDesc = alert.areaDesc ?: location.displayName

        val sourceStr = when (alert.source) {
            AlertSource.METEOALARM -> context.getString(R.string.source_meteoalarm)
            AlertSource.ECCC -> context.getString(R.string.source_eccc_protocol)
            else -> alert.source.name
        }

        val bigText = StringBuilder()
            .append(alert.headline ?: "${alert.eventNative} in effect for $areaDesc").append("\n\n")
            .apply {
                if (!alert.instruction.isNull_or_blank_compat()) {
                    append("Instructions:\n").append(alert.instruction).append("\n\n")
                } else if (!alert.description.isNull_or_blank_compat()) {
                    append("Description:\n").append(alert.description).append("\n\n")
                }
            }
            .append("Area: ").append(areaDesc).append("\n")
            .append("Expires: ").append(expiresStr).append("\n")
            .append("Source: ").append(sourceStr)
            .toString()

        val locationKey = GlobalAlertCache.cacheKey(location)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("EXTRA_LOCATION_KEY", locationKey)
            putExtra("EXTRA_ALERT_ID", alert.id)
        }

        val requestCode = "${alert.id}_$locationKey".hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_map_pin)
            .setContentTitle(eventTitle)
            .setContentText(alert.headline ?: "${alert.eventNative} in effect")
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(if (isSevere) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setGroup(String.format(Locale.US, "WEATHER_ALERTS_%.4f_%.4f", location.latitude, location.longitude))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        if (silent) {
            builder.setSilent(true)
        }

        // An expiry so far away that its milliseconds do not fit a Long gets no timeout.
        val wait = expiresAt?.let { Duration.between(now, it) }
        if (wait != null && wait <= Duration.ofMillis(Long.MAX_VALUE)) {
            builder.setTimeoutAfter(wait.toMillis())
        }

        val notification = builder.build()

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(notificationIdFor(GlobalAlertCache.chainKeyOf(alert), location), notification)
    }

    fun dismissNotification(context: Context, identifier: String) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(identifier.hashCode())
    }

    private fun String?.isNull_or_blank_compat(): Boolean = this == null || this.trim().isEmpty()

    /** The moment [expires] names (OffsetDateTime.parse first, then Instant.parse), or null when it is missing or does not parse. */
    internal fun expiryInstantOf(expires: String?): Instant? {
        if (expires == null) return null
        return try {
            OffsetDateTime.parse(expires).toInstant()
        } catch (_: Exception) {
            try {
                Instant.parse(expires)
            } catch (_: Exception) {
                null
            }
        }
    }
}
