package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.ble.SimulatedThermometerLink
import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.SetpointState
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.cook.LinkFactory
import io.github.coffee0297.openmeatprobe.cook.LogDirection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CookControllerTest {
    private class Rig(val scope: TestScope) {
        val fake = FakeLink { scope.currentTime }
        val store = MemoryStore()
        val controller = CookController(
            scope = scope.backgroundScope,
            store = store,
            factory = object : LinkFactory {
                override fun gatt(): ThermometerLink = fake
                override fun simulated(): ThermometerLink = SimulatedThermometerLink(scope.backgroundScope, realNow = { scope.currentTime })
            },
            holdFirstFrame = false, wallClock = Clock { scope.currentTime },
        )
    }

    @Test fun simulated_thermometer_feeds_the_engine_and_log() = runTest {
        val r = Rig(this)
        r.controller.startSimulated()
        advanceTimeBy(5_000)
        val s = r.controller.state.value
        assertTrue(s.simulated)
        assertEquals(LinkState.SIMULATED, s.link)
        assertNotNull(s.cook.probe)
        assertNotNull(s.cook.base)
        assertTrue(s.cook.samples.isNotEmpty())
        assertTrue(r.controller.log.value.any { it.direction == LogDirection.IN && it.hex.startsWith("CC DD 0A 01") })
        r.controller.markPulled()
        assertEquals(Phase.RESTING, r.controller.state.value.cook.phase)
        r.controller.disconnect()
        assertEquals(LinkState.DISCONNECTED, r.controller.state.value.link)
        assertTrue(r.controller.state.value.cook.samples.isEmpty())
    }

    @Test fun simulated_setpoint_write_is_echoed_and_confirmed() = runTest {
        val r = Rig(this)
        r.controller.startSimulated()
        advanceTimeBy(2_000)
        r.controller.sendSetpoint(60)
        advanceTimeBy(1_000)
        val s = r.controller.state.value
        assertEquals(60, s.cook.probe!!.targetC)
        assertEquals(SetpointState.CONFIRMED, s.cook.pendingSetpoint!!.state)
        assertTrue(r.controller.log.value.any { it.direction == LogDirection.OUT && it.text.contains("60") })
    }

    @Test fun connect_remembers_the_device_and_sync_sends_bb_every_3s_up_to_10_times() = runTest {
        val r = Rig(this)
        r.controller.connect("11:22:33:44:55:66")
        runCurrent()
        assertEquals("11:22:33:44:55:66", r.store.address)
        assertEquals("11:22:33:44:55:66", r.fake.connectedTo)
        advanceTimeBy(2_900); assertEquals(0, r.fake.writesOfType(0xbb).size)
        advanceTimeBy(200); assertEquals(1, r.fake.writesOfType(0xbb).size)
        // keep the connection "alive" so the silence alarm does not matter for this test
        advanceTimeBy(60_000)
        assertEquals(10, r.fake.writesOfType(0xbb).size)
    }

    @Test fun sync_stops_once_version_base_and_probe_have_arrived() = runTest {
        val r = Rig(this)
        r.controller.connect("AA")
        advanceTimeBy(3_100)
        assertEquals(1, r.fake.writesOfType(0xbb).size)
        r.fake.emit(versionFrame()); r.fake.emit(baseFrame()); r.fake.emit(probeFrame(20))
        advanceTimeBy(20_000)
        assertEquals(1, r.fake.writesOfType(0xbb).size)
    }

    @Test fun auto_reconnect_uses_the_remembered_address() = runTest {
        val r = Rig(this)
        r.store.address = "AA:BB"
        assertTrue(r.controller.autoReconnect())
        assertEquals("AA:BB", r.fake.connectedTo)
        assertTrue(!r.controller.autoReconnect())   // already active
    }

    @Test fun concatenated_frames_in_one_notification_are_all_handled() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.fake.emit(probeFrame(30), baseFrame()); runCurrent()
        val c = r.controller.state.value.cook
        assertEquals(30, c.probe!!.tempC)
        assertNotNull(c.base)
    }

    @Test fun a_length_that_is_not_a_multiple_of_10_is_logged_and_ignored() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.fake._incoming.tryEmit(ByteArray(15)); runCurrent()
        assertNull(r.controller.state.value.cook.probe)
        assertTrue(r.controller.log.value.last().text.startsWith("unexpected length 15"))
    }

    @Test fun setpoint_write_goes_out_and_goes_silent_without_echo() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.fake.emit(probeFrame(20, target = 75)); runCurrent()
        r.controller.sendSetpoint(60); runCurrent()
        val w = r.fake.writesOfType(0x01).single()
        assertEquals(110, w[7].toInt() and 0xff)
        assertEquals(SetpointState.SENT, r.controller.state.value.cook.pendingSetpoint!!.state)
        r.fake.emit(probeFrame(20, target = 60)); runCurrent()
        assertEquals(SetpointState.CONFIRMED, r.controller.state.value.cook.pendingSetpoint!!.state)
        r.controller.sendSetpoint(65)
        r.fake.emit(probeFrame(20, target = 60))
        advanceTimeBy(7_000)
        assertEquals(SetpointState.SILENT, r.controller.state.value.cook.pendingSetpoint!!.state)
    }

    @Test fun stop_alarm_silences_the_base_up_to_6_times_300ms_apart() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.fake.emit(baseFrame(alarm = true)); runCurrent()
        assertEquals(AlertKind.DEVICE_ALARM, r.controller.state.value.alarm!!.kind)
        r.controller.stopAlarm()
        runCurrent()
        assertNull(r.controller.state.value.alarm)
        val first = r.fake.writesOfType(0x0f)
        assertEquals(1, first.size)
        assertEquals("CC AA 0A 0F 01 2C 00 00 00 4E", Frames.hex(first[0]))
        advanceTimeBy(250); assertEquals(1, r.fake.writesOfType(0x0f).size)
        advanceTimeBy(100); assertEquals(2, r.fake.writesOfType(0x0f).size)
        advanceTimeBy(5_000)
        assertEquals(6, r.fake.writesOfType(0x0f).size)
    }

    @Test fun silence_stops_when_the_base_shows_the_alarm_cleared() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.fake.emit(baseFrame(alarm = true)); runCurrent()
        r.controller.stopAlarm(); runCurrent()
        advanceTimeBy(100)
        r.fake.emit(baseFrame(alarm = false))
        advanceTimeBy(5_000)
        assertEquals(1, r.fake.writesOfType(0x0f).size)
    }

    @Test fun nothing_heard_for_90s_raises_connection_lost_and_a_frame_clears_it() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.fake.emit(probeFrame(20)); runCurrent()
        // a cook in progress (core risen 3 degrees): an idle link would be given up after one minute
        advanceTimeBy(1_000); r.fake.emit(probeFrame(30)); runCurrent()
        advanceTimeBy(88_000)
        assertNull(r.controller.state.value.alarm)
        advanceTimeBy(3_000); runCurrent()
        assertEquals(AlertKind.CONNECTION_LOST, r.controller.state.value.alarm!!.kind)
        r.fake.emit(probeFrame(21)); advanceTimeBy(1_500)
        assertNull(r.controller.state.value.alarm)
    }

    @Test fun raw_log_keeps_the_last_200_entries() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        repeat(250) { r.fake.emit(probeFrame(20)); runCurrent() }
        assertEquals(CookController.LOG_SIZE, r.controller.log.value.size)
    }

    @Test fun bluetooth_off_mid_cook_keeps_the_session_and_the_lost_alarm() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.fake.emit(probeFrame(10), baseFrame()); runCurrent()   // cold meat: a cook in progress
        r.fake._state.value = LinkState.WAITING_FOR_BLUETOOTH
        advanceTimeBy(2_000)
        val s = r.controller.state.value
        assertTrue("the session stays active (the service keeps running)", s.active)
        assertEquals(AlertKind.CONNECTION_LOST, s.alarm?.kind)
        r.fake._state.value = LinkState.CONNECTED
        advanceTimeBy(2_000)
        assertNull(r.controller.state.value.alarm)
        r.controller.disconnect()
        assertTrue(!r.controller.state.value.active)   // only an explicit disconnect ends it
    }
}
