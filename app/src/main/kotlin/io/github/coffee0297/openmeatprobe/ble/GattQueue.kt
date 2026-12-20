package io.github.coffee0297.openmeatprobe.ble

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Android allows one GATT operation at a time. [run] starts an operation and suspends until the
 * matching callback calls [complete], so operations never overlap.
 */
class GattQueue(private val timeoutMs: Long = 5000) {
    private val mutex = Mutex()
    @Volatile private var pending: CompletableDeferred<Int>? = null

    /** [start] returns false when the stack did not accept the operation. Result: GATT status, or [FAILED]. */
    suspend fun run(start: () -> Boolean): Int = mutex.withLock {
        val d = CompletableDeferred<Int>()
        pending = d
        val accepted = try { start() } catch (e: SecurityException) { false }
        val status = if (!accepted) FAILED else withTimeoutOrNull(timeoutMs) { d.await() } ?: FAILED
        pending = null
        status
    }

    fun complete(status: Int) { pending?.complete(status) }

    /** Fails the operation in flight (connection lost). */
    fun abort() { pending?.complete(FAILED) }

    companion object { const val FAILED = -1 }
}
