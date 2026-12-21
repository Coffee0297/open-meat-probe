package io.github.coffee0297.openmeatprobe.core

enum class CustomTrigger { RISES_TO, FALLS_TO, AFTER_MINUTES, EVERY_MINUTES }

/**
 * A user-defined alert on probe 1. [value] is °C for the temperature triggers and minutes for the time triggers.
 * [repeat]: a temperature alert fires again after the temperature has crossed back (more than 1 degree for
 * RISES_TO), AFTER_MINUTES fires again every [value] minutes; EVERY_MINUTES always repeats.
 */
data class CustomAlert(
    val id: Long,
    val trigger: CustomTrigger,
    val value: Double,
    val repeat: Boolean = false,
    val label: String = "",
)

/**
 * Evaluates custom alerts. Pure: the temperature (null when unknown) and the seconds since the cook started
 * (null before the first reading) are passed in. A new or changed alert starts from the state of the moment it is
 * first seen: a condition that is already true then does not fire (it is "already met").
 */
class CustomAlertEvaluator {
    private class State(val def: CustomAlert) {
        var armed = true
        var spent = false
        var nextSec = 0.0
    }

    private val states = HashMap<Long, State>()

    /** Returns the alerts that fire now, in list order. */
    fun evaluate(alerts: List<CustomAlert>, tempC: Double?, elapsedSec: Double?): List<CustomAlert> {
        states.keys.retainAll(alerts.map { it.id }.toSet())
        val fired = ArrayList<CustomAlert>()
        for (a in alerts) {
            var s = states[a.id]
            if (s == null || s.def != a) { s = State(a).also { init(it, tempC, elapsedSec) }; states[a.id] = s; continue }
            if (step(s, tempC, elapsedSec)) fired += a
        }
        return fired
    }

    /** Marks every alert as seen in the current situation without firing (restore of a stored cook). */
    fun seed(alerts: List<CustomAlert>, tempC: Double?, elapsedSec: Double?) { evaluate(alerts, tempC, elapsedSec) }

    private fun init(s: State, temp: Double?, elapsed: Double?) {
        val a = s.def
        when (a.trigger) {
            CustomTrigger.RISES_TO -> s.armed = temp == null || temp < a.value
            CustomTrigger.FALLS_TO -> s.armed = temp != null && temp > a.value
            CustomTrigger.AFTER_MINUTES, CustomTrigger.EVERY_MINUTES -> {
                val period = a.value * 60
                s.nextSec = period
                if (elapsed != null && period > 0) {
                    if (elapsed >= period) {
                        if (a.repeat || a.trigger == CustomTrigger.EVERY_MINUTES) { while (s.nextSec <= elapsed) s.nextSec += period }
                        else s.spent = true
                    }
                }
            }
        }
        if (a.trigger == CustomTrigger.FALLS_TO && temp == null) s.armed = false
    }

    private fun step(s: State, temp: Double?, elapsed: Double?): Boolean {
        val a = s.def
        when (a.trigger) {
            CustomTrigger.RISES_TO -> {
                if (temp == null) return false
                if (s.armed && temp >= a.value) { s.armed = false; if (!a.repeat) s.spent = true; return true }
                if (!s.armed && !s.spent && temp < a.value - 1) s.armed = true
            }
            CustomTrigger.FALLS_TO -> {
                if (temp == null) return false
                if (s.armed && temp <= a.value) { s.armed = false; if (!a.repeat) s.spent = true; return true }
                if (!s.armed && !s.spent && temp > a.value + 1) s.armed = true
            }
            CustomTrigger.AFTER_MINUTES, CustomTrigger.EVERY_MINUTES -> {
                if (elapsed == null || s.spent) return false
                val period = a.value * 60
                if (period <= 0 || elapsed < s.nextSec) return false
                if (a.repeat || a.trigger == CustomTrigger.EVERY_MINUTES) { while (s.nextSec <= elapsed) s.nextSec += period } else s.spent = true
                return true
            }
        }
        return false
    }
}
