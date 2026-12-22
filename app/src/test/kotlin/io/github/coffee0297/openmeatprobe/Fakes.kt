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
    /** A thermometer that is out of range: the link stays CONNECTING. */
    var staysConnecting = false
    override fun connect(address: String?) { connectedTo = address; _state.value = if (staysConnecting) LinkState.CONNECTING else LinkState.CONNECTED }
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

fun baseFrame(alarm: Boolean = false, sound: Boolean = false, unitF: Boolean = false, timerOn: Boolean = false, timerSec: Int = 300, probes: Int = 1): ByteArray = Frames.withChecksum(byteArrayOf(
    0xcc.toByte(), 0xdd.toByte(), 0x0a, 0x0f, (timerSec shr 8).toByte(), timerSec.toByte(), 0xbb.toByte(),
    ((if (alarm) 0x40 else 0) + (if (sound) 2 else 0) + (if (unitF) 1 else 0) + (if (timerOn) 8 else 0)).toByte(), probes.toByte(),
))

fun probe2Frame(temp: Int, target: Int = 60, status: Int = 4): ByteArray = Frames.withChecksum(byteArrayOf(
    0xcc.toByte(), 0xdd.toByte(), 0x0a, 2, (temp + 50).toByte(), 0x8b.toByte(), 0, (target + 50).toByte(), status.toByte(),
))

fun versionFrame(): ByteArray = Frames.withChecksum(byteArrayOf(
    0xcc.toByte(), 0xdd.toByte(), 0x0a, 0xff.toByte(), 0x10, 0x15, 0x0f, 2, 0,
))

/** In-memory [io.github.coffee0297.openmeatprobe.data.CookDao] with the same replace and cascade rules as the real tables. */
class FakeCookDao : io.github.coffee0297.openmeatprobe.data.CookDao {
    val cooks = LinkedHashMap<Long, io.github.coffee0297.openmeatprobe.data.CookEntity>()
    val readings = ArrayList<io.github.coffee0297.openmeatprobe.data.ReadingEntity>()
    val notes = ArrayList<io.github.coffee0297.openmeatprobe.data.NoteEntity>()
    var next = 1L
    /** Makes every write fail, like a full disk. */
    var failWrites = false
    override suspend fun insertCook(c: io.github.coffee0297.openmeatprobe.data.CookEntity): Long { if (failWrites) error("disk full"); val id = next++; cooks[id] = c.copy(id = id); return id }
    override suspend fun updateCook(c: io.github.coffee0297.openmeatprobe.data.CookEntity) { cooks[c.id] = c }
    override suspend fun insertReadings(r: List<io.github.coffee0297.openmeatprobe.data.ReadingEntity>) {
        if (failWrites) error("disk full")
        for (x in r) { readings.removeAll { it.cookId == x.cookId && it.probe == x.probe && it.t == x.t }; readings += x }
    }
    override suspend fun insertNote(n: io.github.coffee0297.openmeatprobe.data.NoteEntity): Long { val id = next++; notes += n.copy(id = id); return id }
    override suspend fun deleteNote(id: Long) { notes.removeAll { it.id == id } }
    override suspend fun endOpenCooks() { for ((k, v) in cooks) if (!v.ended) cooks[k] = v.copy(ended = true) }
    override suspend fun openCook() = cooks.values.filter { !it.simulated && !it.ended }.maxByOrNull { it.startMs }
    override suspend fun cook(id: Long) = cooks[id]
    override suspend fun readings(id: Long) = readings.filter { it.cookId == id && it.probe == 1 }.sortedBy { it.t }
    override suspend fun readings2(id: Long) = readings.filter { it.cookId == id && it.probe == 2 }.sortedBy { it.t }
    override suspend fun notes(id: Long) = notes.filter { it.cookId == id }.sortedBy { it.t }
    override fun notesFlow(id: Long) = kotlinx.coroutines.flow.flowOf(notes.filter { it.cookId == id })
    override fun summaries() = kotlinx.coroutines.flow.flowOf(emptyList<io.github.coffee0297.openmeatprobe.data.CookSummary>())
    override suspend fun notesWithPhotos(id: Long) = notes.filter { it.cookId == id && it.photoPath != null }
    override suspend fun allPhotoPaths() = notes.mapNotNull { it.photoPath }
    override suspend fun moveReadings(from: Long, to: Long, dt: Double) {
        val moved = readings.filter { it.cookId == from }
        readings.removeAll(moved)
        for (x in moved) {
            readings.removeAll { it.cookId == to && it.probe == x.probe && it.t == x.t + dt }
            readings += x.copy(cookId = to, t = x.t + dt)
        }
    }
    /** Makes the next [joinCook] fail as a whole (a transaction rolls back), like a full disk. */
    var failJoinOnce = false
    override suspend fun joinCook(old: io.github.coffee0297.openmeatprobe.data.CookEntity, tempId: Long, shiftSec: Double) {
        if (failJoinOnce) { failJoinOnce = false; error("disk full") }
        super.joinCook(old, tempId, shiftSec)
    }
    override suspend fun moveNotes(from: Long, to: Long, dt: Double) {
        val moved = notes.filter { it.cookId == from }
        notes.removeAll(moved)
        for (x in moved) notes += x.copy(cookId = to, t = x.t + dt)
    }
    override suspend fun deleteCook(id: Long) { cooks.remove(id); readings.removeAll { it.cookId == id }; notes.removeAll { it.cookId == id } }
}
