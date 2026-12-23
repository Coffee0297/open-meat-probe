package io.github.coffee0297.openmeatprobe.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.coffee0297.openmeatprobe.LanguageStore
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.cook.AlarmInfo
import io.github.coffee0297.openmeatprobe.core.ContactPolicy
import io.github.coffee0297.openmeatprobe.core.neutralFood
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
import kotlinx.coroutines.delay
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
    private var closed = false
    private var postedStopped = false
    private var stopJob: kotlinx.coroutines.Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    /** This service with the chosen language; replaced when the language changes while the service runs. */
    private lateinit var lctx: Context

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(LanguageStore.wrap(newBase))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        lctx = LanguageStore.wrap(this)
        Notifications.createChannels(lctx)
        player = AlarmPlayer(this)
        // starting again (reconnect, new cook) removes an old "stopped looking" message
        getSystemService(NotificationManager::class.java).cancel(Notifications.STOPPED_ID)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = container.controller
        if (intent?.action == ACTION_DISCONNECT) {
            // Must work with the task gone, and when the service was started by this action itself: end everything, no foreground needed.
            controller.disconnect()
            shutDown()
            return START_NOT_STICKY
        }
        closed = false
        stopJob?.let {
            // a start that arrives while the end-of-notice stop is waiting keeps the service; the "stopped looking" message is out of date
            it.cancel(); stopJob = null
            player?.stop()
            getSystemService(NotificationManager::class.java).cancel(Notifications.STOPPED_ID)
        }
        if (!enterForeground(controller.state.value)) { stopSelf(); return START_NOT_STICKY }
        when (intent?.action) {
            ACTION_ALARM_DISMISSED -> controller.dismissAlarm(intent.getLongExtra(EXTRA_ALARM_ID, -1))
            ACTION_STOP_ALARM -> controller.stopAlarm()
            ACTION_MARK_PULLED -> controller.markPulled()
        }
        if (job == null) {
            job = scope.launch { controller.state.collect { render(it) } }
            scope.launch {
                var first = true
                container.language.collect {
                    if (first) { first = false; return@collect }
                    // a new language while running: new wording for the channels and the notifications
                    lctx = LanguageStore.wrap(this@CookService)
                    Notifications.createChannels(lctx)
                    if (!closed) render(controller.state.value)
                }
            }
            scope.launch { container.settings.settings.map { it.unit }.collect { unit = it } }
        }
        return START_NOT_STICKY
    }

    private fun enterForeground(s: ControllerState): Boolean = try {
        val n = Notifications.status(lctx, statusTitle(s), statusText(s))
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

    private fun statusTitle(s: ControllerState): String = when (val m = StatusModel.of(s)) {
        is StatusModel.Live -> lctx.getString(R.string.notification_title, Format.degUnit(m.coreC, unit))
        is StatusModel.Lost -> lctx.getString(R.string.notification_lost_title)
        is StatusModel.Waiting -> lctx.getString(R.string.notification_waiting_title)
    }

    private fun statusText(s: ControllerState): String = when (val m = StatusModel.of(s)) {
        is StatusModel.Live -> m.remainingSec?.let { lctx.getString(R.string.time_left, Format.duration(lctx, it)) } ?: lctx.getString(R.string.notification_text_waiting)
        is StatusModel.Lost ->
            if (m.bluetoothOff) lctx.getString(R.string.notification_bluetooth_off)
            else if (m.lastC == null || m.atMs == null) lctx.getString(R.string.notification_lost_text_none)
            else lctx.getString(R.string.notification_lost_text, Format.degUnit(m.lastC, unit), android.text.format.DateFormat.getTimeFormat(lctx).format(java.util.Date(m.atMs)))
        is StatusModel.Waiting -> lctx.getString(if (m.bluetoothOff) R.string.notification_bluetooth_off else R.string.notification_text_waiting)
    }

    /**
     * A partial wake lock for as long as a real link session is active, so that the one-second tick, the reconnect
     * back-off and the timed alerts keep running with the screen off. Never held by an idle app.
     */
    private fun updateWakeLock(s: ControllerState) {
        if (WakeLockPolicy.shouldHold(s)) {
            if (wakeLock?.isHeld != true) {
                val pm = getSystemService(PowerManager::class.java)
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "openmeatprobe:cook").apply {
                    setReferenceCounted(false)
                    acquire(WAKE_LOCK_MAX_MS) // a safety limit; render() takes it again while the session lasts
                }
            }
        } else releaseWakeLock()
    }

    private fun releaseWakeLock() {
        try { wakeLock?.takeIf { it.isHeld }?.release() } catch (e: RuntimeException) { /* already released */ }
        wakeLock = null
    }

    /** Removes every notification of this service and stops it. Posts nothing. */
    private fun shutDown() {
        closed = true
        releaseWakeLock()
        job?.cancel(); job = null
        player?.stop()
        val nm = getSystemService(NotificationManager::class.java)
        nm.cancel(Notifications.ALARM_ID)
        nm.cancel(Notifications.STATUS_ID)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /**
     * The app was swiped away. While a real thermometer is connected and fresh, monitoring goes on (service, ongoing and
     * alarm notifications stay; START_NOT_STICKY and no stopWithTask). Otherwise everything closes and nothing is posted.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val c = container.controller
        val s = c.state.value
        if (!ContactPolicy.keepOnTaskRemoved(s.link, c.nowMs(), s.lastHeardMs)) {
            // Swiping the app away is not an acknowledgement: a sounding alarm is not stopped, it comes back in the next session.
            c.disconnect() // the cook stays stored; the readings are queued for the database by the controller
            shutDown()
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun render(s: ControllerState) {
        if (closed) return
        val nm = getSystemService(NotificationManager::class.java)
        updateWakeLock(s)
        if (!s.active) {
            player?.stop()
            nm.cancel(Notifications.ALARM_ID)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            if ((s.stoppedLooking || s.lostEarly) && !postedStopped) {
                // Giving up must be heard: one notice sound, then the service ends (a brief lock keeps the phone awake for it).
                postedStopped = true
                nm.notify(Notifications.STOPPED_ID, Notifications.stopped(lctx, s.lostEarly))
                player?.start(false)
                getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "openmeatprobe:notice").acquire(5_000)
                closed = true
                stopJob = scope.launch { delay(NOTICE_MS); player?.stop(); stopSelf() }
                return
            }
            stopSelf()
            return
        }
        postedStopped = false // a new loss later is announced again
        nm.notify(Notifications.STATUS_ID, Notifications.status(lctx, statusTitle(s), statusText(s)))
        val a = s.alarm
        if (a != shownAlarm) {
            shownAlarm = a
            if (a == null) {
                player?.stop()
                nm.cancel(Notifications.ALARM_ID)
            } else {
                player?.start(a.loops)
                nm.notify(Notifications.ALARM_ID, Notifications.alarm(lctx, a, AlertText.title(lctx, a, unit, s.plan), AlertText.text(lctx, a, unit, s.plan), s.plan.neutralFood))
            }
        }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        releaseWakeLock()
        player?.stop()
        getSystemService(NotificationManager::class.java).cancel(Notifications.ALARM_ID)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** The running service, for the instrumented test of the notification rules (it cannot swipe the task away). */
        @Volatile internal var instance: CookService? = null

        const val ACTION_STOP_ALARM = "io.github.coffee0297.openmeatprobe.STOP_ALARM"
        const val ACTION_DISCONNECT = "io.github.coffee0297.openmeatprobe.DISCONNECT"
        const val ACTION_MARK_PULLED = "io.github.coffee0297.openmeatprobe.MARK_PULLED"
        const val ACTION_ALARM_DISMISSED = "io.github.coffee0297.openmeatprobe.ALARM_DISMISSED"
        const val EXTRA_ALARM_ID = "alarm_id"
        private const val WAKE_LOCK_MAX_MS = 12 * 3600 * 1000L
        private const val NOTICE_MS = 2_000L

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
