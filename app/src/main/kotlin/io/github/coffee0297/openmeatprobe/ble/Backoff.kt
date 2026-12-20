package io.github.coffee0297.openmeatprobe.ble

object Backoff {
    /** Reconnect delay after [attempt] failed tries (0 first): min(30 s, 2 s * 2^attempt). */
    fun reconnectDelayMs(attempt: Int): Long {
        val shift = attempt.coerceIn(0, 10)
        return minOf(30_000L, 2_000L shl shift)
    }
}
