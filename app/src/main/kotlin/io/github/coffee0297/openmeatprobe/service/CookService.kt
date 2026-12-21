package io.github.coffee0297.openmeatprobe.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.cook.AlarmInfo
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.ui.AlertText
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.Permissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground service (type connectedDevice) that keeps the cook alive with the screen off:
 * an ongoing notification with core temperature and time left, and the alarm player and
 * alarm notification. It stops itself when the controller disconnects.
 */
class CookService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var player: AlarmPlayer? = null
    private var shownAlarm: AlarmInfo? = null
    private var unit = TempUnit.C

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        player = AlarmPlayer(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = container.controller
        if (!enterForeground(controller.state.value)) { stopSelf(); return START_NOT_STICKY }
        when (intent?.action) {
            ACTION_STOP_ALARM -> controller.stopAlarm()
            ACTION_MARK_PULLED -> controller.markPulled()
        }
        if (job == null) {
            job = scope.launch { controller.state.collect { render(it) } }
            scope.launch { container.settings.settings.map { it.unit }.collect { unit = it } }
        }
        return START_NOT_STICKY
    }

    private fun enterForeground(s: ControllerState): Boolean = try {
        val n = Notifications.status(this, statusTitle(s), statusText(s))
        if (Build.VERSION.SDK_INT >= 29) {
            ServiceCompat.startForeground(this, Notifications.STATUS_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(Notifications.STATUS_ID, n)
        }
        true
    } catch (e: Exception) {
        // e.g. the foreground type needs Bluetooth permission that was not granted: the cook still runs in the app
        false
    }

    private fun statusTitle(s: ControllerState): String {
        val c = s.cook.probe?.takeIf { !it.noSignal }?.tempC
        return if (c == null) getString(R.string.notification_waiting_title) else getString(R.string.notification_title, Format.degUnit(c, unit))
    }

    private fun statusText(s: ControllerState): String =
        if (s.link == LinkState.WAITING_FOR_BLUETOOTH) getString(R.string.notification_bluetooth_off)
        else s.remainingSec?.let { getString(R.string.time_left, Format.duration(this, it)) } ?: getString(R.string.notification_text_waiting)

    private fun render(s: ControllerState) {
        val nm = getSystemService(NotificationManager::class.java)
        if (!s.active) {
            player?.stop()
            nm.cancel(Notifications.ALARM_ID)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        nm.notify(Notifications.STATUS_ID, Notifications.status(this, statusTitle(s), statusText(s)))
        val a = s.alarm
        if (a != shownAlarm) {
            shownAlarm = a
            if (a == null) {
                player?.stop()
                nm.cancel(Notifications.ALARM_ID)
            } else {
                player?.start(a.loops)
                nm.notify(Notifications.ALARM_ID, Notifications.alarm(this, a, AlertText.text(this, a, unit)))
            }
        }
    }

    override fun onDestroy() {
        player?.stop()
        getSystemService(NotificationManager::class.java).cancel(Notifications.ALARM_ID)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP_ALARM = "io.github.coffee0297.openmeatprobe.STOP_ALARM"
        const val ACTION_MARK_PULLED = "io.github.coffee0297.openmeatprobe.MARK_PULLED"

        fun start(context: Context) {
            // The connectedDevice foreground type needs the Bluetooth permission; without it (simulation only) the cook runs in the app.
            if (!Permissions.hasConnect(context)) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, CookService::class.java))
            } catch (e: Exception) {
                // not allowed right now (background start restrictions); the cook still runs while the app is open
            }
        }
    }
}
