package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.ble.Backoff
import io.github.coffee0297.openmeatprobe.ble.FrameSplitter
import io.github.coffee0297.openmeatprobe.ble.ConnectWatchdog
import io.github.coffee0297.openmeatprobe.ble.GattQueue
import io.github.coffee0297.openmeatprobe.ble.NameFilter
import io.github.coffee0297.openmeatprobe.ble.OpenAction
import io.github.coffee0297.openmeatprobe.ble.OpenPlan
import io.github.coffee0297.openmeatprobe.ble.Uuids
import io.github.coffee0297.openmeatprobe.ble.WriteGuard
import io.github.coffee0297.openmeatprobe.core.Frames
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class BleHelpersTest {
    private val ok = Frames.buildSyncFrame()

    @Test fun guard_allows_only_command_characteristic_of_the_thermometer_service() {
        assertTrue(WriteGuard.allowsFrameWrite(Uuids.SERVICE, Uuids.COMMAND, ok))
        assertFalse(WriteGuard.allowsFrameWrite(Uuids.SERVICE, Uuids.DATA, ok))
        assertFalse(WriteGuard.allowsFrameWrite(Uuids.FIRMWARE_UPDATE_SERVICE, Uuids.COMMAND, ok))
        assertFalse(WriteGuard.allowsFrameWrite(Uuids.FIRMWARE_UPDATE_SERVICE, UUID.randomUUID(), ok))
        assertFalse(WriteGuard.allowsFrameWrite(UUID.randomUUID(), Uuids.COMMAND, ok))
        assertFalse(WriteGuard.allowsFrameWrite(null, null, ok))
    }

    @Test fun guard_refuses_malformed_frames_and_type_fd() {
        assertFalse(WriteGuard.allowsFrameWrite(Uuids.SERVICE, Uuids.COMMAND, ByteArray(9)))
        assertFalse(WriteGuard.allowsFrameWrite(Uuids.SERVICE, Uuids.COMMAND, ByteArray(10)))
        val fd = Frames.withChecksum(byteArrayOf(0xcc.toByte(), 0xaa.toByte(), 0x0a, 0xfd.toByte(), 0, 0, 0, 0, 0))
        assertFalse(WriteGuard.allowsFrameWrite(Uuids.SERVICE, Uuids.COMMAND, fd))
        val fromThermometer = Frames.withChecksum(byteArrayOf(0xcc.toByte(), 0xdd.toByte(), 0x0a, 1, 0, 0, 0, 0, 0))
        assertFalse(WriteGuard.allowsFrameWrite(Uuids.SERVICE, Uuids.COMMAND, fromThermometer))
    }

    @Test fun guard_notify_enable_only_on_the_data_characteristic() {
        assertTrue(WriteGuard.allowsNotifyEnable(Uuids.SERVICE, Uuids.DATA))
        assertFalse(WriteGuard.allowsNotifyEnable(Uuids.SERVICE, Uuids.COMMAND))
        assertFalse(WriteGuard.allowsNotifyEnable(Uuids.FIRMWARE_UPDATE_SERVICE, Uuids.DATA))
    }

    @Test fun splitter_splits_multiples_of_10_and_rejects_others() {
        assertEquals(1, FrameSplitter.split(ByteArray(10))!!.size)
        assertEquals(3, FrameSplitter.split(ByteArray(30))!!.size)
        assertNull(FrameSplitter.split(ByteArray(9)))
        assertNull(FrameSplitter.split(ByteArray(15)))
        assertNull(FrameSplitter.split(ByteArray(0)))
        val two = ok + Frames.buildVersionRequest()
        val parts = FrameSplitter.split(two)!!
        assertEquals(Frames.hex(ok), Frames.hex(parts[0]))
        assertEquals(Frames.hex(Frames.buildVersionRequest()), Frames.hex(parts[1]))
    }

    @Test fun backoff_is_2s_doubling_capped_at_30s() {
        assertEquals(listOf(2000L, 4000L, 8000L, 16000L, 30000L, 30000L), (0..5).map { Backoff.reconnectDelayMs(it) })
        assertEquals(30000L, Backoff.reconnectDelayMs(1000))
    }

    @Test fun name_filter_matches_names_containing_joybibiq() {
        assertTrue(NameFilter.isThermometer("JOYBIBIQ-1234"))
        assertTrue(NameFilter.isThermometer("xJOYBIBIQ"))
        assertFalse(NameFilter.isThermometer("Other"))
        assertFalse(NameFilter.isThermometer(null))
    }

    private val writeA = GattQueue.Op(GattQueue.Kind.WRITE_CHARACTERISTIC, Uuids.COMMAND)
    private val writeCccd = GattQueue.Op(GattQueue.Kind.WRITE_DESCRIPTOR, Uuids.CCCD)

    @Test fun gatt_queue_runs_one_operation_at_a_time() = runTest {
        val q = GattQueue(timeoutMs = 1000)
        val order = ArrayList<String>()
        val a = async { q.run(writeA) { order += "a-start"; true }.also { order += "a-done" } }
        val b = async { q.run(writeA) { order += "b-start"; true }.also { order += "b-done" } }
        runCurrent()
        assertEquals(listOf("a-start"), order)   // b must not start before a completes
        assertTrue(q.complete(writeA, 0)); runCurrent()
        assertEquals(listOf("a-start", "a-done", "b-start"), order)
        assertTrue(q.complete(writeA, 0)); runCurrent()
        assertEquals(0, a.await()); assertEquals(0, b.await())
    }

    @Test fun gatt_queue_times_out_and_reports_refusal() = runTest {
        var timeouts = 0
        val q = GattQueue(timeoutMs = 1000, onTimeout = { timeouts++ })
        assertEquals(GattQueue.FAILED, q.run(writeA) { false })
        assertEquals(0, timeouts)   // a refusal is not a timeout
        assertEquals(GattQueue.FAILED, q.run(writeA) { true })   // nobody completes it: timeout (virtual time)
        assertEquals(1, timeouts)   // the owner is told to reset the link
    }

    @Test fun a_callback_for_another_operation_is_ignored() = runTest {
        val q = GattQueue(timeoutMs = 1000)
        val a = async { q.run(writeCccd) { true } }
        runCurrent()
        assertFalse(q.complete(writeA, 0))                                    // wrong kind and characteristic
        assertFalse(q.complete(GattQueue.Op(GattQueue.Kind.WRITE_DESCRIPTOR, Uuids.DATA), 0))   // wrong descriptor
        assertFalse(a.isCompleted)
        assertTrue(q.complete(writeCccd, 0)); runCurrent()
        assertEquals(0, a.await())
    }

    @Test fun a_late_callback_after_a_timeout_cannot_complete_the_next_operation() = runTest {
        val q = GattQueue(timeoutMs = 1000)
        val first = async { q.run(writeCccd) { true } }
        advanceTimeBy(1001); runCurrent()
        assertEquals(GattQueue.FAILED, first.await())
        val second = async { q.run(writeA) { true } }
        runCurrent()
        assertFalse("the late descriptor callback must not complete the characteristic write", q.complete(writeCccd, 0))
        runCurrent()
        assertFalse(second.isCompleted)
        assertTrue(q.complete(writeA, 0)); runCurrent()
        assertEquals(0, second.await())
    }

    @Test fun open_decision_never_gives_up_just_because_bluetooth_is_off() {
        assertEquals(OpenAction.CONNECT, OpenPlan.decide(adapterPresent = true, adapterEnabled = true, hasAddress = true))
        assertEquals(OpenAction.WAIT_FOR_BLUETOOTH, OpenPlan.decide(adapterPresent = true, adapterEnabled = false, hasAddress = true))
        assertEquals(OpenAction.GIVE_UP, OpenPlan.decide(adapterPresent = false, adapterEnabled = false, hasAddress = true))
        assertEquals(OpenAction.GIVE_UP, OpenPlan.decide(adapterPresent = true, adapterEnabled = true, hasAddress = false))
    }

    @Test fun connect_watchdog_fires_after_the_timeout_unless_cancelled_or_restarted() = runTest {
        var fired = 0
        val w = ConnectWatchdog(backgroundScope, 20_000) { fired++ }
        w.start(); advanceTimeBy(19_999); runCurrent()
        assertEquals(0, fired)
        advanceTimeBy(2); runCurrent()
        assertEquals(1, fired)
        w.start(); advanceTimeBy(10_000); w.cancel(); advanceTimeBy(30_000); runCurrent()
        assertEquals(1, fired)
        w.start(); advanceTimeBy(15_000); w.start(); advanceTimeBy(15_000); runCurrent()   // restart resets the clock
        assertEquals(1, fired)
        advanceTimeBy(5_001); runCurrent()
        assertEquals(2, fired)
    }
}
