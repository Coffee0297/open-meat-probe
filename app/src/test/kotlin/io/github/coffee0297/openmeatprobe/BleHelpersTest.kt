package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.ble.Backoff
import io.github.coffee0297.openmeatprobe.ble.FrameSplitter
import io.github.coffee0297.openmeatprobe.ble.GattQueue
import io.github.coffee0297.openmeatprobe.ble.NameFilter
import io.github.coffee0297.openmeatprobe.ble.Uuids
import io.github.coffee0297.openmeatprobe.ble.WriteGuard
import io.github.coffee0297.openmeatprobe.core.Frames
import kotlinx.coroutines.async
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

    @Test fun gatt_queue_runs_one_operation_at_a_time() = runTest {
        val q = GattQueue(timeoutMs = 1000)
        val order = ArrayList<String>()
        val a = async { q.run { order += "a-start"; true }.also { order += "a-done" } }
        val b = async { q.run { order += "b-start"; true }.also { order += "b-done" } }
        runCurrent()
        assertEquals(listOf("a-start"), order)   // b must not start before a completes
        q.complete(0); runCurrent()
        assertEquals(listOf("a-start", "a-done", "b-start"), order)
        q.complete(0); runCurrent()
        assertEquals(0, a.await()); assertEquals(0, b.await())
    }

    @Test fun gatt_queue_times_out_and_reports_refusal() = runTest {
        val q = GattQueue(timeoutMs = 1000)
        assertEquals(GattQueue.FAILED, q.run { false })
        assertEquals(GattQueue.FAILED, q.run { true })   // nobody completes it: timeout (virtual time)
    }
}
