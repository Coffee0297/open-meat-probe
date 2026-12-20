package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.cook.DeviceStore
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.LinkState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

class FakeLink(override val clock: Clock) : ThermometerLink {
    val _state = MutableStateFlow(LinkState.DISCONNECTED)
    val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    val writes = ArrayList<ByteArray>()
    var connectedTo: String? = null
    override val state: StateFlow<LinkState> = _state
    override val incoming: SharedFlow<ByteArray> = _incoming
    override val simulated = false
    override suspend fun write(frame: ByteArray): Boolean { writes += frame; return true }
    override fun connect(address: String?) { connectedTo = address; _state.value = LinkState.CONNECTED }
    override fun disconnect() { _state.value = LinkState.DISCONNECTED }

    fun writesOfType(type: Int) = writes.filter { (it[3].toInt() and 0xff) == type }
    fun emit(vararg frames: ByteArray) { _incoming.tryEmit(frames.fold(ByteArray(0)) { a, b -> a + b }) }
}

class MemoryStore(var address: String? = null) : DeviceStore {
    override suspend fun lastDevice() = address
    override suspend fun setLastDevice(address: String?) { this.address = address }
}

fun probeFrame(temp: Int, target: Int = 75, status: Int = 4): ByteArray = Frames.withChecksum(byteArrayOf(
    0xcc.toByte(), 0xdd.toByte(), 0x0a, 1, (temp + 50).toByte(), 0x8b.toByte(), 0, (target + 50).toByte(), status.toByte(),
))

fun baseFrame(alarm: Boolean = false): ByteArray = Frames.withChecksum(byteArrayOf(
    0xcc.toByte(), 0xdd.toByte(), 0x0a, 0x0f, 1, 0x2c, 0xbb.toByte(), if (alarm) 0x40 else 0, 1,
))

fun versionFrame(): ByteArray = Frames.withChecksum(byteArrayOf(
    0xcc.toByte(), 0xdd.toByte(), 0x0a, 0xff.toByte(), 0x10, 0x15, 0x0f, 2, 0,
))
