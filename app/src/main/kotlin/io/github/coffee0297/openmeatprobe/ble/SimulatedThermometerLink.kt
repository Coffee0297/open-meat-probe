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
 * writes. With [probe2] it also reports a second probe (type 02, a cooler curve) and a probe count of 2. The base
 * unit's sound, unit, timer value and timer flag are kept and honour `0F` writes. [clock] is the simulated clock; the cook engine runs on it.
 */
class SimulatedThermometerLink(
    private val scope: CoroutineScope,
    private val realNow: () -> Long = System::currentTimeMillis,
    private val speed: Int = DEFAULT_SPEED,
    private val emitEveryMs: Long = 500,
    private val probe2: Boolean = false,
) : ThermometerLink {
    private val _state = MutableStateFlow(LinkState.DISCONNECTED)
    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    private val startReal = realNow()
    private val startSim = startReal
    private val fit = Fit(0.0, 29500.0, 0.0, 8.0, 180.0, Shape.ROUND)

    private var target = 75
    private var target2 = 60
    private var unitF = false
    private var sound = false
    private var timerOn = false
    private var timerSec = 0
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
        val flags = (if (unitF) 1 else 0) + (if (sound) 2 else 0) + (if (timerOn) 8 else 0) + (if (hit && !quiet) 0x40 else 0)
        _incoming.tryEmit(Frames.withChecksum(byteArrayOf(
            0xcc.toByte(), 0xdd.toByte(), 0x0a, 0x0f, (timerSec shr 8).toByte(), timerSec.toByte(), 0xbb.toByte(),
            flags.toByte(), if (probe2) 2 else 1,
        )))
        _incoming.tryEmit(Frames.withChecksum(byteArrayOf(
            0xcc.toByte(), 0xdd.toByte(), 0x0a, 1, (c + 50).toByte(), 0x8b.toByte(), 0, (target + 50).toByte(),
            (4 or if (hit) 2 else 0).toByte(),
        )))
        if (probe2) {
            val c2 = Units.jsRound(tempAt(simSeconds()) * 0.8).toInt()
            _incoming.tryEmit(Frames.withChecksum(byteArrayOf(
                0xcc.toByte(), 0xdd.toByte(), 0x0a, 2, (c2 + 50).toByte(), 0x8b.toByte(), 0, (target2 + 50).toByte(),
                (4 or if (c2 >= target2) 2 else 0).toByte(),
            )))
        }
    }

    override suspend fun write(frame: ByteArray): Boolean {
        if (_state.value != LinkState.SIMULATED || frame.size < 8) return false
        if ((frame[0].toInt() and 0xff) != 0xcc || (frame[1].toInt() and 0xff) != 0xaa) return true
        val type = frame[3].toInt() and 0xff
        if (type == 1) target = (frame[7].toInt() and 0xff) - 50
        if (type == 2 && probe2) target2 = (frame[7].toInt() and 0xff) - 50
        if (type == 0x0f) {
            val flags = frame[7].toInt() and 0xff
            unitF = flags and 1 != 0; sound = flags and 2 != 0; timerOn = flags and 8 != 0
            timerSec = ((frame[4].toInt() and 0xff) shl 8) or (frame[5].toInt() and 0xff)
            if (flags and 0x40 == 0) quiet = true
        }
        scope.launch { delay(50); if (_state.value == LinkState.SIMULATED) emit() }
        return true
    }

    companion object { const val DEFAULT_SPEED = 40 }
}
