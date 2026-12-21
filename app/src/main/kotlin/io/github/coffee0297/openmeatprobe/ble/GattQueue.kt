package io.github.coffee0297.openmeatprobe.ble

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/**
 * Android allows one GATT operation at a time. [run] starts an operation and suspends until the
 * matching callback calls [complete], so operations never overlap. Each operation is tagged with what it
 * expects ([Op]: the kind and the characteristic or descriptor); a callback for anything else (for example a late
 * one for an operation that already timed out) is ignored. When an operation times out [onTimeout] is called
 * so the owner can reset the link instead of carrying on with a stack in an unknown state.
 */
class GattQueue(private val timeoutMs: Long = 5000, private val onTimeout: () -> Unit = {}) {
    enum class Kind { WRITE_CHARACTERISTIC, WRITE_DESCRIPTOR }

    /** [target] is the uuid of the characteristic or of the descriptor that the callback will name. */
    data class Op(val kind: Kind, val target: UUID)

    private class Pending(val op: Op, val result: CompletableDeferred<Int>)

    private val mutex = Mutex()
    @Volatile private var pending: Pending? = null

    /** [start] returns false when the stack did not accept the operation. Result: GATT status, or [FAILED]. */
    suspend fun run(op: Op, start: () -> Boolean): Int = mutex.withLock {
        val p = Pending(op, CompletableDeferred())
        pending = p
        val accepted = try { start() } catch (e: SecurityException) { false }
        val status = if (!accepted) FAILED else withTimeoutOrNull(timeoutMs) { p.result.await() }
        pending = null
        if (status == null) { onTimeout(); FAILED } else status
    }

    /** True when [op] is the operation in flight and it was completed; a callback for another operation does nothing. */
    fun complete(op: Op, status: Int): Boolean {
        val p = pending ?: return false
        return p.op == op && p.result.complete(status)
    }

    /** Fails the operation in flight (connection lost). */
    fun abort() { pending?.result?.complete(FAILED) }

    companion object { const val FAILED = -1 }
}
