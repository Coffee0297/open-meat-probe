package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.BaseControl
import io.github.coffee0297.openmeatprobe.core.CustomAlert
import io.github.coffee0297.openmeatprobe.core.CustomTrigger
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.InFrame
import io.github.coffee0297.openmeatprobe.core.SetpointState
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.cook.LinkFactory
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

/** Base controls, probe 2 and custom alerts through the controller with a fake link and virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class Milestone6ControllerTest {
    private class Rig(val scope: TestScope, val dao: FakeCookDao = FakeCookDao()) {
        val fake = FakeLink(Clock { scope.currentTime })
        val controller = CookController(
            scope = scope.backgroundScope, store = MemoryStore(),
            factory = object : LinkFactory {
                override fun gatt(): ThermometerLink = fake
                override fun simulated(): ThermometerLink = fake
            },
            wallClock = Clock { scope.currentTime }, cooks = dao,
        )
        val state get() = controller.state.value
    }

    private suspend fun TestScope.connected(): Rig {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        return r
    }

    /** The last 0F write, read back as if the base had sent it (the frame header differs, so it is rebuilt). */
    private fun lastBaseWrite(r: Rig) = Frames.parseFrame(
        Frames.withChecksum(r.fake.writesOfType(0x0f).last().copyOf(9).also { it[1] = 0xdd.toByte() }),
    ) as InFrame.Base

    // ---- base controls ----

    @Test fun base_controls_do_nothing_before_a_base_frame() = runTest {
        val r = connected()
        r.controller.setBaseControl(BaseControl.SOUND, 1); runCurrent()
        assertTrue(r.fake.writesOfType(0x0f).isEmpty())
    }

    @Test fun sound_write_keeps_the_other_fields_and_is_confirmed_by_the_next_base_frame() = runTest {
        val r = connected()
        r.fake.emit(baseFrame(unitF = true, timerSec = 120, timerOn = true, alarm = false)); runCurrent()
        r.controller.setBaseControl(BaseControl.SOUND, 1); runCurrent()
        val sent = lastBaseWrite(r)
        assertTrue(sent.sound); assertTrue(sent.unitF); assertTrue(sent.timerOn); assertEquals(120, sent.timerSec); assertTrue(!sent.alarm)
        assertEquals(SetpointState.SENT, r.state.cook.pendingBase[BaseControl.SOUND]!!.state)
        r.fake.emit(baseFrame(unitF = true, timerSec = 119, timerOn = true, sound = true)); runCurrent()
        assertEquals(SetpointState.CONFIRMED, r.state.cook.pendingBase[BaseControl.SOUND]!!.state)
    }

    @Test fun an_unconfirmed_base_write_turns_silent_after_six_seconds() = runTest {
        val r = connected()
        r.fake.emit(baseFrame()); runCurrent()
        r.controller.setBaseControl(BaseControl.UNIT_F, 1); runCurrent()
        advanceTimeBy(7_000); r.fake.emit(baseFrame()); runCurrent()
        assertEquals(SetpointState.SILENT, r.state.cook.pendingBase[BaseControl.UNIT_F]!!.state)
        r.fake.emit(baseFrame(unitF = true)); runCurrent()
        assertEquals(SetpointState.CONFIRMED, r.state.cook.pendingBase[BaseControl.UNIT_F]!!.state)
    }

    @Test fun timer_value_and_start_use_the_current_base_status_and_never_type_FD() = runTest {
        val r = connected()
        r.fake.emit(baseFrame(sound = true, timerSec = 0)); runCurrent()
        r.controller.setBaseControl(BaseControl.TIMER_VALUE, 600); runCurrent()
        var sent = lastBaseWrite(r)
        assertEquals(600, sent.timerSec); assertTrue(sent.sound); assertTrue(!sent.timerOn)
        r.fake.emit(baseFrame(sound = true, timerSec = 600)); runCurrent()
        assertEquals(SetpointState.CONFIRMED, r.state.cook.pendingBase[BaseControl.TIMER_VALUE]!!.state)
        r.controller.setBaseControl(BaseControl.TIMER_RUN, 1); runCurrent()
        sent = lastBaseWrite(r)
        assertTrue(sent.timerOn); assertEquals(600, sent.timerSec)
        r.fake.emit(baseFrame(sound = true, timerSec = 598, timerOn = true)); runCurrent()
        assertEquals(SetpointState.CONFIRMED, r.state.cook.pendingBase[BaseControl.TIMER_RUN]!!.state)
        assertTrue(r.fake.writes.none { (it[3].toInt() and 0xff) == 0xfd })
    }

    @Test fun a_base_write_keeps_a_sounding_alarm_bit() = runTest {
        val r = connected()
        r.fake.emit(baseFrame(alarm = true)); runCurrent()
        r.controller.setBaseControl(BaseControl.SOUND, 1); runCurrent()
        assertTrue(lastBaseWrite(r).alarm)
    }

    // ---- probe 2 ----

    @Test fun probe_2_frames_show_up_logged_and_do_not_touch_probe_1() = runTest {
        val r = connected()
        r.fake.emit(baseFrame(probes = 2), probeFrame(30), probe2Frame(22)); runCurrent()
        assertEquals(22, r.state.probe2?.tempC)
        assertEquals(2, r.state.cook.base?.probeCount)
        assertEquals(30, r.state.cook.probe?.tempC)
        assertEquals(1, r.state.cook.samples.size)
        assertEquals(listOf(22.0), r.state.samples2.map { it.c })
        advanceTimeBy(16_000); r.fake.emit(probeFrame(31), probe2Frame(23)); runCurrent()
        assertEquals(listOf(30.0, 31.0), r.dao.readings.filter { it.probe == 1 }.sortedBy { it.t }.map { it.c })
        assertEquals(listOf(22.0, 23.0), r.dao.readings.filter { it.probe == 2 }.sortedBy { it.t }.map { it.c })
        // the same second for both probes is two rows, not one
        assertEquals(1, r.dao.readings.count { it.t == 0.0 && it.probe == 1 })
        assertEquals(1, r.dao.readings.count { it.t == 0.0 && it.probe == 2 })
        assertEquals(listOf(30.0, 31.0), r.dao.readings(r.dao.cooks.keys.single()).map { it.c })
        assertEquals(listOf(22.0, 23.0), r.dao.readings2(r.dao.cooks.keys.single()).map { it.c })
    }

    @Test fun probe_2_setpoint_is_sent_as_type_02_and_confirmed_by_the_echo() = runTest {
        val r = connected()
        r.fake.emit(baseFrame(probes = 2), probeFrame(30), probe2Frame(22, target = 60)); runCurrent()
        r.controller.nudgeSetpoint2(1); advanceTimeBy(800); runCurrent()
        val w = r.fake.writesOfType(2).single()
        assertEquals(61 + 50, w[7].toInt() and 0xff)
        assertEquals(0, r.fake.writesOfType(1).size)
        assertEquals(SetpointState.SENT, r.state.pendingSetpoint2!!.state)
        r.fake.emit(probe2Frame(23, target = 61)); runCurrent()
        assertEquals(SetpointState.CONFIRMED, r.state.pendingSetpoint2!!.state)
    }

    @Test fun without_probe_2_frames_there_is_no_probe_2() = runTest {
        val r = connected()
        r.fake.emit(baseFrame(), probeFrame(30)); runCurrent()
        assertNull(r.state.probe2); assertTrue(r.state.samples2.isEmpty())
        r.controller.nudgeSetpoint2(1); runCurrent()
        assertTrue(r.fake.writesOfType(2).isEmpty())
    }

    // ---- custom alerts ----

    @Test fun a_custom_temperature_alert_raises_a_custom_alarm_with_its_label() = runTest {
        val r = connected()
        r.controller.setCustomAlerts(listOf(CustomAlert(1, CustomTrigger.RISES_TO, 25.0, label = "Check the glaze")))
        r.fake.emit(probeFrame(20)); runCurrent()
        assertNull(r.state.alarm)
        r.fake.emit(probeFrame(25)); runCurrent()
        assertEquals(AlertKind.CUSTOM, r.state.alarm?.kind)
        assertEquals("Check the glaze", r.state.alarm?.label)
    }

    @Test fun a_custom_time_alert_fires_from_the_tick_and_the_kind_switch_turns_it_off() = runTest {
        val r = connected()
        r.controller.setCustomAlerts(listOf(CustomAlert(1, CustomTrigger.AFTER_MINUTES, 1.0, label = "Turn it")))
        r.fake.emit(probeFrame(20)); runCurrent()
        advanceTimeBy(59_000); r.fake.emit(probeFrame(20)); runCurrent()
        assertNull(r.state.alarm)
        advanceTimeBy(2_000); runCurrent()
        assertEquals("Turn it", r.state.alarm?.label)

        val off = connected()
        off.controller.setAlerts(io.github.coffee0297.openmeatprobe.core.AlertSettings(AlertKind.entries.toSet() - AlertKind.CUSTOM))
        off.controller.setCustomAlerts(listOf(CustomAlert(1, CustomTrigger.AFTER_MINUTES, 1.0)))
        off.fake.emit(probeFrame(20)); runCurrent()
        advanceTimeBy(61_000); runCurrent()
        assertNull(off.state.alarm)
    }

    @Test fun a_new_cook_keeps_the_custom_alerts() = runTest {
        val r = connected()
        r.controller.setCustomAlerts(listOf(CustomAlert(1, CustomTrigger.RISES_TO, 25.0)))
        r.controller.newCook(); runCurrent()
        r.fake.emit(probeFrame(20)); runCurrent()
        r.fake.emit(probeFrame(26)); runCurrent()
        assertNotNull(r.state.alarm)
    }
}
