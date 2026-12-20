package io.github.coffee0297.openmeatprobe.ble

import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.core.LinkState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** A thermometer, real or simulated. All frames are 10 bytes; notifications may carry several. */
interface ThermometerLink {
    val state: StateFlow<LinkState>

    /** Raw notification payloads. */
    val incoming: SharedFlow<ByteArray>

    /** The clock the cook runs on while this link is active. */
    val clock: Clock
    val simulated: Boolean

    /** False when the frame was refused or could not be sent. */
    suspend fun write(frame: ByteArray): Boolean
    fun connect(address: String?)
    fun disconnect()
}
