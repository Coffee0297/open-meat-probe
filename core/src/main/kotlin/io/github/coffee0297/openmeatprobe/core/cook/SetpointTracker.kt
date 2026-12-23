package io.github.coffee0297.openmeatprobe.core

enum class SetpointState { SENT, CONFIRMED, SILENT }

/** [atMs] is the latest write of [value], [sinceMs] the first one (a retry does not restart the wait for the echo), [tries] the writes so far. */
data class PendingSetpoint(val value: Int, val atMs: Long, val state: SetpointState, val sinceMs: Long = atMs, val tries: Int = 1)

/**
 * Follows one setpoint write: SENT until a probe frame echoes the value (CONFIRMED), SILENT when
 * no echo came within [TIMEOUT_MS]. A late echo still confirms.
 */
class SetpointTracker {
    var pending: PendingSetpoint? = null
        private set

    fun send(value: Int, nowMs: Long, retry: Boolean = false): PendingSetpoint {
        val v = value.coerceIn(MIN, MAX)
        val old = pending?.takeIf { retry && it.value == v && it.state != SetpointState.CONFIRMED }
        return (old?.copy(atMs = nowMs, tries = old.tries + 1) ?: PendingSetpoint(v, nowMs, SetpointState.SENT)).also { pending = it }
    }

    /** A probe frame reported [targetC] as its alarm temperature. */
    fun onProbeTarget(targetC: Int) {
        val p = pending ?: return
        if (p.value == targetC && p.state != SetpointState.CONFIRMED) pending = p.copy(state = SetpointState.CONFIRMED)
    }

    fun update(nowMs: Long) {
        val p = pending ?: return
        if (p.state == SetpointState.SENT && nowMs - p.sinceMs >= TIMEOUT_MS) pending = p.copy(state = SetpointState.SILENT)
    }

    fun clear() { pending = null }

    companion object {
        const val TIMEOUT_MS = 6000L
        const val MIN = 1
        const val MAX = 120
    }
}
