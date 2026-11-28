package com.rongon.ecgmonitor.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rongon.ecgmonitor.R
import com.rongon.ecgmonitor.domain.model.AlertSettings
import com.rongon.ecgmonitor.domain.model.AlertType
import com.rongon.ecgmonitor.ui.MainActivity
import com.rongon.ecgmonitor.util.Permissions
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Creates notification channels and posts monitoring/alert notifications.
 *
 * Android fixes sound/vibration per channel, so there is one alert channel per
 * sound+vibration combination; the user's toggles pick the channel.
 */
@Singleton
class AlertNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        val system = context.getSystemService(NotificationManager::class.java) ?: return
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_MONITORING, context.getString(R.string.channel_monitoring), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.channel_monitoring_desc)
                setShowBadge(false)
            },
        )
        for (sound in listOf(true, false)) for (vibrate in listOf(true, false)) {
            val channel = NotificationChannel(
                alertChannelId(sound, vibrate),
                context.getString(R.string.channel_alerts) + channelSuffix(sound, vibrate),
                if (sound) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.channel_alerts_desc)
                enableVibration(vibrate)
                if (!vibrate) vibrationPattern = longArrayOf(0)
                if (!sound) setSound(null, null)
            }
            system.createNotificationChannel(channel)
        }
    }

    /** Short, careful text for each alert type. */
    fun messageFor(type: AlertType): String = context.getString(
        when (type) {
            AlertType.AF_SUSPECTED -> R.string.alert_af
            AlertType.FREQUENT_V_BEATS -> R.string.alert_v_beats
            AlertType.LEAD_OFF_TOO_LONG -> R.string.alert_lead_off
            AlertType.CONNECTION_LOST -> R.string.alert_connection_lost
            AlertType.SIGNAL_POOR_TOO_LONG -> R.string.alert_poor_signal
        },
    )

    private fun titleFor(type: AlertType): String = context.getString(
        when (type) {
            AlertType.AF_SUSPECTED -> R.string.alert_af_title
            AlertType.FREQUENT_V_BEATS -> R.string.alert_v_beats_title
            AlertType.LEAD_OFF_TOO_LONG -> R.string.alert_lead_off_title
            AlertType.CONNECTION_LOST -> R.string.alert_connection_lost_title
            AlertType.SIGNAL_POOR_TOO_LONG -> R.string.alert_poor_signal_title
        },
    )

    @SuppressLint("MissingPermission")
    fun showAlert(type: AlertType, settings: AlertSettings) {
        if (!Permissions.hasNotifications(context) || !manager.areNotificationsEnabled()) return
        val notification = NotificationCompat.Builder(context, alertChannelId(settings.sound, settings.vibrate))
            .setSmallIcon(R.drawable.ic_stat_ecg)
            .setContentTitle(titleFor(type))
            .setContentText(messageFor(type))
            .setStyle(NotificationCompat.BigTextStyle().bigText(messageFor(type)))
            .setPriority(if (settings.sound) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
        manager.notify(ALERT_ID_BASE + type.ordinal, notification)
    }

    fun cancelAlert(type: AlertType) {
        manager.cancel(ALERT_ID_BASE + type.ordinal)
    }

    /** Ongoing notification shown by the foreground service. */
    fun monitoringNotification(text: String) = NotificationCompat.Builder(context, CHANNEL_MONITORING)
        .setSmallIcon(R.drawable.ic_stat_ecg)
        .setContentTitle(context.getString(R.string.notif_monitoring_title))
        .setContentText(text)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(openAppIntent())
        .addAction(0, context.getString(R.string.action_stop), stopIntent())
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .build()

    @SuppressLint("MissingPermission")
    fun updateMonitoring(text: String) {
        if (!Permissions.hasNotifications(context)) return
        manager.notify(MONITORING_ID, monitoringNotification(text))
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun stopIntent(): PendingIntent = PendingIntent.getService(
        context,
        1,
        MonitoringService.stopIntent(context),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun alertChannelId(sound: Boolean, vibrate: Boolean) =
        "alerts_" + (if (sound) "s" else "") + (if (vibrate) "v" else "") + "_v1"

    private fun channelSuffix(sound: Boolean, vibrate: Boolean) = when {
        sound && vibrate -> ""
        sound -> context.getString(R.string.channel_suffix_no_vibration)
        vibrate -> context.getString(R.string.channel_suffix_silent)
        else -> context.getString(R.string.channel_suffix_quiet)
    }

    companion object {
        const val CHANNEL_MONITORING = "monitoring"
        const val MONITORING_ID = 1
        private const val ALERT_ID_BASE = 100
    }
}
