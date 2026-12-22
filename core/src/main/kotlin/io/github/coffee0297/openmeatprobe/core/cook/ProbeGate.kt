package io.github.coffee0297.openmeatprobe.core

import kotlin.math.abs

/**
 * The first probe frame after each connect can be a placeholder (0 degrees with status 04, then the real value
 * 0.4 s later). The gate holds the first frame of a connection until a second one agrees with it within
 * [agreeC] degrees, or [holdMs] have passed, whichever is first; a held frame followed by a clearly different
 * value is dropped. Meat that really is at 0 degrees, or a frozen reading, is released by agreement or by the timeout.
 * Frames without a signal carry no temperature and pass straight through. Pure: time is passed in.
 */
class ProbeGate(private val agreeC: Int = 2, private val holdMs: Long = 3000) {
    private var held: InFrame.Probe? = null
    private var heldAtMs = 0L
    private var open = false

    val holding: Boolean get() = held != null

    /** A new connection: the next probe frame is held again. */
    fun reset() { held = null; open = false }

    /** Returns the frames to pass on, oldest first (possibly none). */
    fun onFrame(f: InFrame.Probe, nowMs: Long): List<InFrame.Probe> {
        if (open || f.noSignal) return listOf(f)
        val h = held
        if (h == null) { held = f; heldAtMs = nowMs; return emptyList() }
        held = null; open = true
        return if (abs(f.tempC - h.tempC) <= agreeC) listOf(h, f) else listOf(f)
    }

    /** Releases a frame held for [holdMs] or more. */
    fun poll(nowMs: Long): List<InFrame.Probe> {
        val h = held ?: return emptyList()
        if (nowMs - heldAtMs < holdMs) return emptyList()
        held = null; open = true
        return listOf(h)
    }
}
