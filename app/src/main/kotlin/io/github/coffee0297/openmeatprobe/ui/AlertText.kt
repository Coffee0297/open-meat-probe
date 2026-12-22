package io.github.coffee0297.openmeatprobe.ui

import android.content.Context
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.Presets
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.core.neutralFood
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.cook.AlarmInfo

object AlertText {
    /**
     * [plan] decides the wording: a food that is not meat gets neutral texts, and the rest-peak text says "ready" only when the peak
     * reached the goal and warns when it is under the food's safety limit. [bluetoothOff]: what the screen shows while Bluetooth is
     * off; the alarm itself is worded when it fires.
     */
    fun text(context: Context, a: AlarmInfo, unit: TempUnit = TempUnit.C, plan: CookPlan? = null, bluetoothOff: Boolean = false): String {
        val food = plan?.neutralFood == true
        val t = Format.degUnit(a.tempC ?: 0, unit)
        return when (a.kind) {
            AlertKind.PULL ->
                if ((a.riseC ?: 0.0) > 0.5) context.getString(if (food) R.string.alert_pull_rise_food else R.string.alert_pull_rise, t)
                else context.getString(R.string.alert_pull_goal, t)
            AlertKind.FIVE_MINUTES -> context.getString(if (food) R.string.alert_five_minutes_food else R.string.alert_five_minutes)
            AlertKind.SIGNAL_LOST -> context.getString(R.string.alert_signal_lost)
            AlertKind.CONNECTION_LOST -> context.getString(if (bluetoothOff) R.string.alert_connection_lost_bt_off else R.string.alert_connection_lost)
            AlertKind.LOW_BATTERY -> context.getString(R.string.alert_low_battery)
            AlertKind.DEVICE_ALARM -> context.getString(R.string.alert_device_alarm)
            AlertKind.REST_PEAK -> restPeak(context, a, unit, plan, food)
            AlertKind.CUSTOM -> if (a.label.isNullOrBlank()) context.getString(R.string.alert_custom) else context.getString(R.string.alert_custom_labelled, a.label)
        }
    }

    /** The short headline of an alarm: what matters first (also the title of its notification). */
    fun title(context: Context, a: AlarmInfo, unit: TempUnit = TempUnit.C, plan: CookPlan? = null): String {
        val food = plan?.neutralFood == true
        val t = Format.deg(a.tempC?.toDouble() ?: 0.0, unit)
        return when (a.kind) {
            AlertKind.PULL -> context.getString(if ((a.riseC ?: 0.0) > 0.5) (if (food) R.string.alert_title_pull_food else R.string.alert_title_pull) else R.string.alert_title_goal, t)
            AlertKind.FIVE_MINUTES -> context.getString(R.string.alert_title_five_minutes)
            AlertKind.SIGNAL_LOST -> context.getString(R.string.alert_title_signal_lost)
            AlertKind.CONNECTION_LOST -> context.getString(R.string.alert_title_connection_lost)
            AlertKind.LOW_BATTERY -> context.getString(R.string.alert_title_low_battery)
            AlertKind.DEVICE_ALARM -> context.getString(R.string.alert_title_device_alarm)
            AlertKind.REST_PEAK -> context.getString(R.string.alert_title_rest_peak, t)
            AlertKind.CUSTOM -> if (a.label.isNullOrBlank()) context.getString(R.string.alert_title_custom) else a.label
        }
    }

    private fun restPeak(context: Context, a: AlarmInfo, unit: TempUnit, plan: CookPlan?, food: Boolean): String {
        val peak = a.tempC
        val parts = ArrayList<String>()
        parts += context.getString(R.string.alert_rest_peak)
        val goal = plan?.goalC
        val safety = plan?.foodId?.let(Presets::cut)?.safety
        val unsafe = peak != null && safety != null && safety.warns(peak.toDouble())
        // "ready" only when the peak reached the goal, and never together with the safety warning
        if (!unsafe && peak != null && goal != null && peak >= Units.jsRound(goal)) parts += context.getString(if (food) R.string.alert_rest_peak_ready_food else R.string.alert_rest_peak_ready)
        if (unsafe) parts += context.getString(R.string.alert_rest_peak_unsafe, Format.deg(safety!!.minC, unit))
        return parts.joinToString(" ")
    }
}
