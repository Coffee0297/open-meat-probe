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

    /** A core below this with a probe in it is cold meat that has just gone in (fridge), not an idle probe. */
    const val COLD_MEAT_C = 15.0

    /** A thermometer that is not answering for this long, while a cook is in progress, counts as contact lost. */
    const val UNREACHABLE_ALARM_MS = 60_000L

    /**
     * RESTING; or COOKING with the core risen at least [Eta.MIN_RISE] degrees above the first valid reading; or COOKING
     * with the latest valid core under [COLD_MEAT_C] (cold meat with the probe in it). A probe at room temperature that
     * has not risen is idle: base off and nothing cooking.
     */
    fun cookInProgress(phase: Phase, samples: List<Sample>): Boolean = when (phase) {
        Phase.RESTING -> true
        Phase.DONE -> false
        Phase.COOKING -> samples.isNotEmpty() &&
            (samples.last().c < COLD_MEAT_C || (samples.size > 1 && samples.maxOf { it.c } - samples.first().c >= Eta.MIN_RISE))
    }

    /**
     * Still CONNECTING after [UNREACHABLE_ALARM_MS] with a cook in progress: the thermometer cannot be reached,
     * which is treated like a lost contact (alarm). [sinceMs] is when this session started.
     */
    fun unreachable(link: LinkState, inProgress: Boolean, nowMs: Long, sinceMs: Long?): Boolean =
        link == LinkState.CONNECTING && inProgress && sinceMs != null && nowMs - sinceMs >= UNREACHABLE_ALARM_MS

    /**
     * What the silence is counted from: the last frame; or, for a session the app started by itself (auto-reconnect),
     * when the session began. A session the user started by hand has no start reference and keeps trying.
     */
    fun giveUpReference(lastFrameMs: Long?, sessionStartMs: Long?, auto: Boolean): Long? =
        lastFrameMs ?: sessionStartMs.takeIf { auto }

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
