package io.github.coffee0297.openmeatprobe.ble

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class OpenAction { CONNECT, WAIT_FOR_BLUETOOTH, GIVE_UP }

/**
 * What to do when a connection attempt is due. Bluetooth being switched off is never a reason to end the session:
 * the link waits for the adapter and reconnects. Only a missing adapter or address (nothing to wait for) gives up.
 */
object OpenPlan {
    fun decide(adapterPresent: Boolean, adapterEnabled: Boolean, hasAddress: Boolean): OpenAction = when {
        !adapterPresent || !hasAddress -> OpenAction.GIVE_UP
        !adapterEnabled -> OpenAction.WAIT_FOR_BLUETOOTH
        else -> OpenAction.CONNECT
    }
}

/** Calls [onTimeout] when a connection attempt has not reached the connected state within [timeoutMs]. */
class ConnectWatchdog(private val scope: CoroutineScope, private val timeoutMs: Long = DEFAULT_MS, private val onTimeout: () -> Unit) {
    private var job: Job? = null

    fun start() {
        job?.cancel()
        job = scope.launch { delay(timeoutMs); onTimeout() }
    }

    fun cancel() { job?.cancel(); job = null }

    companion object { const val DEFAULT_MS = 20_000L }
}
