package io.github.coffee0297.openmeatprobe.core

/** The base-unit settings the app can change with a `0F` frame. */
enum class BaseControl { SOUND, UNIT_F, TIMER_RUN, TIMER_VALUE }

data class PendingBase(val control: BaseControl, val value: Int, val atMs: Long, val state: SetpointState)

/**
 * Follows base-unit writes like [SetpointTracker] follows setpoints: SENT until a base frame shows the requested
 * value (CONFIRMED), SILENT when none did within [TIMEOUT_MS]. Switches use 0/1; the timer value is in the unit
 * the base reports (probably seconds, unverified). A running timer changes by itself, so the value is only
 * compared while it is not running.
 */
class BaseControlTracker {
    private val map = LinkedHashMap<BaseControl, PendingBase>()
    val pending: Map<BaseControl, PendingBase> get() = map.toMap()

    fun send(control: BaseControl, value: Int, nowMs: Long): PendingBase =
        PendingBase(control, value, nowMs, SetpointState.SENT).also { map[control] = it }

    fun onBase(f: InFrame.Base) {
        for ((c, p) in map.toMap()) {
            if (p.state == SetpointState.CONFIRMED) continue
            val ok = when (c) {
                BaseControl.SOUND -> f.sound == (p.value == 1)
                BaseControl.UNIT_F -> f.unitF == (p.value == 1)
                BaseControl.TIMER_RUN -> f.timerOn == (p.value == 1)
                BaseControl.TIMER_VALUE -> !f.timerOn && f.timerSec == p.value
            }
            if (ok) map[c] = p.copy(state = SetpointState.CONFIRMED)
        }
    }

    fun update(nowMs: Long) {
        for ((c, p) in map.toMap()) if (p.state == SetpointState.SENT && nowMs - p.atMs >= TIMEOUT_MS) map[c] = p.copy(state = SetpointState.SILENT)
    }

    companion object { const val TIMEOUT_MS = 6000L }
}
