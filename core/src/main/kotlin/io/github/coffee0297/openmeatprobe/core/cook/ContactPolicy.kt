package io.github.coffee0297.openmeatprobe.core

/**
 * When the app stops looking for a thermometer that has gone quiet, and when a displayed reading is stale.
 * Pure functions on the cook clock (milliseconds), so they are unit tested without Android.
 */
object ContactPolicy {
    /** No cook in progress: give up this long after the last frame, silently. */
    const val IDLE_LIMIT_MS = 60_000L

    /** Cook in progress: give up this long after the last frame, with one "stopped looking" notification. */
    const val COOK_LIMIT_MS = 600_000L

    enum class GiveUp { NONE, QUIET, NOTIFY }

    /** RESTING, or COOKING with the core risen at least [Eta.MIN_RISE] degrees above the first reading. */
    fun cookInProgress(phase: Phase, samples: List<Sample>): Boolean = when (phase) {
        Phase.RESTING -> true
        Phase.DONE -> false
        Phase.COOKING -> samples.size > 1 && samples.maxOf { it.c } - samples.first().c >= Eta.MIN_RISE
    }

    /** [lastFrameMs] is when the last frame arrived (null: none yet, never gives up). */
    fun giveUp(nowMs: Long, lastFrameMs: Long?, inProgress: Boolean): GiveUp {
        if (lastFrameMs == null) return GiveUp.NONE
        val silent = nowMs - lastFrameMs
        return when {
            inProgress -> if (silent >= COOK_LIMIT_MS) GiveUp.NOTIFY else GiveUp.NONE
            else -> if (silent >= IDLE_LIMIT_MS) GiveUp.QUIET else GiveUp.NONE
        }
    }

    /**
     * The app was swiped away: keep monitoring only while a real thermometer is connected and heard within
     * [CookEngine.SILENCE_MS]. Everything else (reconnecting, Bluetooth off, connecting, stale, simulated) closes completely.
     */
    fun keepOnTaskRemoved(link: LinkState, nowMs: Long, lastHeardMs: Long?): Boolean =
        link == LinkState.CONNECTED && !stale(link, nowMs, lastHeardMs)

    /**
     * The last reading is no longer live and must not be shown as current: the link is reconnecting or waiting for
     * Bluetooth, or it is connected but nothing was heard for over [CookEngine.SILENCE_MS].
     */
    fun stale(link: LinkState, nowMs: Long, lastHeardMs: Long?): Boolean = when (link) {
        LinkState.RECONNECTING, LinkState.WAITING_FOR_BLUETOOTH -> true
        LinkState.CONNECTED -> lastHeardMs != null && nowMs - lastHeardMs > CookEngine.SILENCE_MS
        else -> false
    }
}
