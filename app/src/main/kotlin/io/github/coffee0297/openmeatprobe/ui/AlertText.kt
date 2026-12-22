package io.github.coffee0297.openmeatprobe.ui

import android.content.Context
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.cook.AlarmInfo

object AlertText {
    fun text(context: Context, a: AlarmInfo, unit: TempUnit = TempUnit.C): String {
        val t = Format.degUnit(a.tempC ?: 0, unit)
        return when (a.kind) {
            AlertKind.PULL ->
                if ((a.riseC ?: 0.0) > 0.5) context.getString(R.string.alert_pull_rise, t)
                else context.getString(R.string.alert_pull_goal, t)
            AlertKind.FIVE_MINUTES -> context.getString(R.string.alert_five_minutes)
            AlertKind.SIGNAL_LOST -> context.getString(R.string.alert_signal_lost)
            AlertKind.CONNECTION_LOST -> context.getString(R.string.alert_connection_lost)
            AlertKind.LOW_BATTERY -> context.getString(R.string.alert_low_battery)
            AlertKind.DEVICE_ALARM -> context.getString(R.string.alert_device_alarm)
            AlertKind.REST_PEAK -> context.getString(R.string.alert_rest_peak)
            AlertKind.CUSTOM -> if (a.label.isNullOrBlank()) context.getString(R.string.alert_custom) else context.getString(R.string.alert_custom_labelled, a.label)
        }
    }

    /** The short headline of an alarm: what matters first (also the title of its notification). */
    fun title(context: Context, a: AlarmInfo, unit: TempUnit = TempUnit.C): String {
        val t = Format.deg(a.tempC?.toDouble() ?: 0.0, unit)
        return when (a.kind) {
            AlertKind.PULL -> context.getString(if ((a.riseC ?: 0.0) > 0.5) R.string.alert_title_pull else R.string.alert_title_goal, t)
            AlertKind.FIVE_MINUTES -> context.getString(R.string.alert_title_five_minutes)
            AlertKind.SIGNAL_LOST -> context.getString(R.string.alert_title_signal_lost)
            AlertKind.CONNECTION_LOST -> context.getString(R.string.alert_title_connection_lost)
            AlertKind.LOW_BATTERY -> context.getString(R.string.alert_title_low_battery)
            AlertKind.DEVICE_ALARM -> context.getString(R.string.alert_title_device_alarm)
            AlertKind.REST_PEAK -> context.getString(R.string.alert_title_rest_peak, t)
            AlertKind.CUSTOM -> if (a.label.isNullOrBlank()) context.getString(R.string.alert_title_custom) else a.label
        }
    }
}
