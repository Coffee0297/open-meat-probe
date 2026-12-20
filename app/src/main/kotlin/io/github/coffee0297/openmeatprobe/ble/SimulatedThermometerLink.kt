package io.github.coffee0297.openmeatprobe.ble

import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.core.Eta
import io.github.coffee0297.openmeatprobe.core.Fit
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.core.Units
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.exp
import kotlin.math.max

/**
 * Port of the web app's demo (`startDemo`): a base frame and a probe frame every [emitEveryMs]
 * (real time), a clock [speed] times faster than real time, and answers to setpoint and silence
 * writes. [clock] is the simulated clock; the cook engine runs on it.
 */
class SimulatedThermometerLink(
    private val scope: CoroutineScope,
    private val realNow: () -> Long = System::currentTimeMillis,
    private val speed: Int = DEFAULT_SPEED,
    private val emitEveryMs: Long = 500,
) : ThermometerLink {
    private val _state = MutableStateFlow(LinkState.DISCONNECTED)
    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    private val startReal = realNow()
    private val startSim = startReal
    private val fit = Fit(0.0, 29500.0, 0.0, 8.0, 180.0, Shape.ROUND)

    private var target = 75
    private var quiet = false
    private var pullT: Double? = null
    private var pullC = 0.0
    private var job: Job? = null

    override val state: StateFlow<LinkState> = _state
    override val incoming: SharedFlow<ByteArray> = _incoming
    override val clock: Clock = Clock { startSim + (realNow() - startReal) * speed }
    override val simulated = true

    override fun connect(address: String?) {
        if (_state.value == LinkState.SIMULATED) return
        _state.value = LinkState.SIMULATED
        job = scope.launch {
            while (true) {
                emit()
                delay(emitEveryMs)
            }
        }
    }

    override fun disconnect() {
        job?.cancel()
        _state.value = LinkState.DISCONNECTED
    }

    /** The cook engine says the meat is out: the simulated core starts to rest. */
    fun onPulled(tempC: Double) { pullT = simSeconds(); pullC = tempC }

    fun onUnpulled() { pullT = null }

    private fun simSeconds() = (clock.nowMs() - startSim) / 1000.0

    private fun tempAt(t: Double): Double {
        val p = pullT ?: return Eta.modelTemp(fit, t)
        val r = t - p
        return pullC + 6 * (1 - exp(-r / 420)) - max(0.0, r - 1500) / 500
    }

    private fun emit() {
        val c = Units.jsRound(tempAt(simSeconds())).toInt()
        val hit = c >= target
        if (!hit) quiet = false
        _incoming.tryEmit(Frames.withChecksum(byteArrayOf(
            0xcc.toByte(), 0xdd.toByte(), 0x0a, 0x0f, 1, 0x2c, 0xbb.toByte(), if (hit && !quiet) 0x40 else 0, 1,
        )))
        _incoming.tryEmit(Frames.withChecksum(byteArrayOf(
            0xcc.toByte(), 0xdd.toByte(), 0x0a, 1, (c + 50).toByte(), 0x8b.toByte(), 0, (target + 50).toByte(),
            (4 or if (hit) 2 else 0).toByte(),
        )))
    }

    override suspend fun write(frame: ByteArray): Boolean {
        if (_state.value != LinkState.SIMULATED || frame.size < 8) return false
        if ((frame[0].toInt() and 0xff) != 0xcc || (frame[1].toInt() and 0xff) != 0xaa) return true
        val type = frame[3].toInt() and 0xff
        if (type == 1) target = (frame[7].toInt() and 0xff) - 50
        if (type == 0x0f && (frame[7].toInt() and 0x40) == 0) quiet = true
        scope.launch { delay(50); if (_state.value == LinkState.SIMULATED) emit() }
        return true
    }

    companion object { const val DEFAULT_SPEED = 40 }
}
