package io.github.coffee0297.openmeatprobe.ui

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import io.github.coffee0297.openmeatprobe.service.Notifications

/** Why an alarm might not be heard or seen right now. */
enum class AlarmProblem { VOLUME_OFF, TOTAL_SILENCE, NOTIFICATIONS_OFF }

object AlarmAudibility {
    /** Pure decision: [interruptionFilter] is the NotificationManager value (null: unknown), [channelBlocked] the alarm channel set to "none". */
    fun problems(alarmVolume: Int, interruptionFilter: Int?, notificationsEnabled: Boolean, channelBlocked: Boolean): List<AlarmProblem> = buildList {
        if (alarmVolume <= 0) add(AlarmProblem.VOLUME_OFF)
        if (interruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE) add(AlarmProblem.TOTAL_SILENCE)
        if (!notificationsEnabled || channelBlocked) add(AlarmProblem.NOTIFICATIONS_OFF)
    }

    /** A test seam: the screenshot scenes show a phone with nothing wrong (a test device has the alarm volume at 0). */
    @Volatile var testOverride: List<AlarmProblem>? = null

    fun read(context: Context): List<AlarmProblem> {
        testOverride?.let { return it }
        val audio = context.getSystemService(AudioManager::class.java)
        val nm = context.getSystemService(NotificationManager::class.java)
        val channel = nm?.getNotificationChannel(Notifications.ALARM_CHANNEL)
        return problems(
            alarmVolume = audio?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 1,
            interruptionFilter = nm?.currentInterruptionFilter,
            notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            channelBlocked = channel?.importance == NotificationManager.IMPORTANCE_NONE,
        )
    }

    /** The system page that fixes [p]. */
    fun settingsIntent(context: Context, p: AlarmProblem): Intent = when (p) {
        AlarmProblem.VOLUME_OFF, AlarmProblem.TOTAL_SILENCE -> Intent(Settings.ACTION_SOUND_SETTINGS)
        AlarmProblem.NOTIFICATIONS_OFF -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
