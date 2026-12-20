package io.github.coffee0297.openmeatprobe.ui

import android.content.Context
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.cook.AlarmInfo

object AlertText {
    fun text(context: Context, a: AlarmInfo): String = when (a.kind) {
        AlertKind.PULL ->
            if ((a.riseC ?: 0.0) > 0.5) context.getString(R.string.alert_pull_rise, a.tempC ?: 0)
            else context.getString(R.string.alert_pull_goal, a.tempC ?: 0)
        AlertKind.FIVE_MINUTES -> context.getString(R.string.alert_five_minutes)
        AlertKind.SIGNAL_LOST -> context.getString(R.string.alert_signal_lost)
        AlertKind.CONNECTION_LOST -> context.getString(R.string.alert_connection_lost)
        AlertKind.LOW_BATTERY -> context.getString(R.string.alert_low_battery)
        AlertKind.DEVICE_ALARM -> context.getString(R.string.alert_device_alarm)
        AlertKind.REST_PEAK -> context.getString(R.string.alert_rest_peak, a.tempC ?: 0)
        AlertKind.CUSTOM -> context.getString(R.string.alert_custom)
    }
}
