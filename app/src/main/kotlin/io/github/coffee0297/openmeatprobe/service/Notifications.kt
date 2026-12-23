package io.github.coffee0297.openmeatprobe.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.cook.AlarmInfo
import io.github.coffee0297.openmeatprobe.ui.MainActivity

object Notifications {
    const val STATUS_CHANNEL = "cook_status"
    const val ALARM_CHANNEL = "cook_alarm"
    const val STATUS_ID = 1
    const val ALARM_ID = 2
    const val STOPPED_ID = 3

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(STATUS_CHANNEL, context.getString(R.string.channel_status), NotificationManager.IMPORTANCE_LOW),
        )
        nm.createNotificationChannel(
            NotificationChannel(ALARM_CHANNEL, context.getString(R.string.channel_alarm), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // the app plays its own alarm on the alarm stream
                enableVibration(false)
            },
        )
    }

    private fun openApp(context: Context, alarm: Boolean): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_ALARM, alarm)
        return PendingIntent.getActivity(context, if (alarm) 1 else 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun action(context: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getService(
            context, code, Intent(context, CookService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun dismissed(context: Context, alarmId: Long): PendingIntent =
        PendingIntent.getService(
            context, 13, Intent(context, CookService::class.java).setAction(CookService.ACTION_ALARM_DISMISSED).putExtra(CookService.EXTRA_ALARM_ID, alarmId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun status(context: Context, title: String, text: String): Notification =
        NotificationCompat.Builder(context, STATUS_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp(context, false))
            .addAction(0, context.getString(R.string.notification_disconnect), action(context, CookService.ACTION_DISCONNECT, 12))
            .build()

    /** The one normal, dismissible message after giving up: during a cook, or ([early]) just after one was started. */
    fun stopped(context: Context, early: Boolean = false): Notification =
        NotificationCompat.Builder(context, STATUS_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(if (early) R.string.notification_gone_title else R.string.notification_stopped_title))
            .setContentText(context.getString(if (early) R.string.notification_gone else R.string.notification_stopped))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(if (early) R.string.notification_gone else R.string.notification_stopped)))
            .setAutoCancel(true)
            .setContentIntent(openApp(context, false))
            .build()

    fun alarm(context: Context, alarm: AlarmInfo, title: String, text: String, food: Boolean = false): Notification {
        val b = NotificationCompat.Builder(context, ALARM_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(alarm.loops)
            .setContentIntent(openApp(context, true))
            // swiping the notification away stops the sound of this alarm (the id keeps a stale intent from stopping a newer one)
            .setDeleteIntent(dismissed(context, alarm.id))
            .addAction(0, context.getString(R.string.stop_alarm), action(context, CookService.ACTION_STOP_ALARM, 10))
        if (alarm.kind == AlertKind.PULL) {
            b.addAction(0, context.getString(if (food) R.string.food_is_out else R.string.meat_is_out), action(context, CookService.ACTION_MARK_PULLED, 11))
            b.setFullScreenIntent(openApp(context, true), true)
        }
        return b.build()
    }
}
