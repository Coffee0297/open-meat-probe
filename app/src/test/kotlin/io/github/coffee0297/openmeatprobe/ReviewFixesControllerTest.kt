package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.cook.LinkFactory
import io.github.coffee0297.openmeatprobe.data.CookEntity
import io.github.coffee0297.openmeatprobe.data.ReadingEntity
import io.github.coffee0297.openmeatprobe.service.StatusModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The code-review fixes that live in the controller: last reading time, old-cook buffering, rearm, quiet probe, give-up. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewFixesControllerTest {
    private class Rig(val scope: TestScope, val dao: FakeCookDao = FakeCookDao(), address: String? = null, plan: CookPlan = PLAN) {
        val link = FakeLink(Clock { scope.currentTime })
        val controller = CookController(
            scope = scope.backgroundScope, store = MemoryStore(address),
            factory = object : LinkFactory {
                override fun gatt(): ThermometerLink = link
                override fun simulated(): ThermometerLink = link
            },
            holdFirstFrame = false, wallClock = Clock { scope.currentTime }, cooks = dao, plan = plan,
        )
        val state get() = controller.state.value
        suspend fun frame(temp: Int, status: Int = 4) { link.emit(probeFrame(temp, status = status)); scope.runCurrent() }
        suspend fun base(probes: Int = 1) { link.emit(baseFrame(probes = probes)); scope.runCurrent() }
        suspend fun wait(sec: Int) { scope.advanceTimeBy(sec * 1000L); scope.runCurrent() }
    }

    private fun openCook(dao: FakeCookDao, temps: List<Double>, phase: String = "COOKING"): Long {
        dao.next = 2
        dao.cooks[1L] = CookEntity(id = 1L, startMs = 0, goalC = 40.0, ovenC = null, weightKg = 1.2, phase = phase,
            pullT = if (phase == "COOKING") null else 60.0, pullC = if (phase == "COOKING") null else temps.last(), pullRise = 0.0)
        temps.forEachIndexed { i, c -> dao.readings += ReadingEntity(cookId = 1L, t = i * 30.0, c = c) }
        return 1L
    }

    // ---- 2: the time of the last reading ----

    @Test fun the_last_reading_time_moves_only_with_a_reading_that_has_signal() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.frame(30)
        val at = r.state.lastReadingMs
        assertEquals(currentTime, at)
        r.wait(20); r.base()                    // the base keeps talking
        assertEquals(at, r.state.lastReadingMs)
        assertTrue(r.state.lastFrameMs!! > at!!)
        r.link._state.value = LinkState.RECONNECTING; runCurrent()
        val lost = StatusModel.of(r.state) as StatusModel.Lost
        assertEquals(at, lost.atMs)
    }

    @Test fun a_probe_frame_without_signal_is_not_a_reading() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.frame(30); r.wait(20)
        val at = r.state.lastReadingMs
        r.frame(0, status = 8)
        assertEquals(at, r.state.lastReadingMs)
    }

    // ---- 4: readings while the old cook is asked about ----

    private suspend fun oldCookRig(scope: TestScope, phase: String = "COOKING"): Rig {
        val dao = FakeCookDao(); openCook(dao, listOf(10.0, 20.0, 30.0), phase)
        val r = Rig(scope, dao = dao, address = "AA")
        r.controller.resume(); scope.advanceTimeBy(40 * 60_000L)
        assertTrue(r.controller.autoReconnect()); scope.runCurrent()
        assertTrue(r.state.oldCookChoice)
        return r
    }

    @Test fun readings_during_the_question_are_shown_and_sound_the_take_out_alarm_but_do_not_enter_the_old_cook() = runTest {
        val r = oldCookRig(this)
        r.frame(41)
        assertEquals(3, r.state.cook.samples.size)
        assertEquals(41, r.state.cook.probe!!.tempC)
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
    }

    @Test fun continuing_hands_the_held_readings_to_the_old_cook_in_order() = runTest {
        val r = oldCookRig(this)
        r.frame(33); r.wait(20); r.frame(34)
        assertEquals(3, r.state.cook.samples.size)
        r.controller.continueCook()
        assertEquals(listOf(10.0, 20.0, 30.0, 33.0, 34.0), r.state.cook.samples.map { it.c })
    }

    @Test fun a_new_cook_gets_the_held_readings_and_the_old_one_none() = runTest {
        val r = oldCookRig(this)
        r.frame(8); r.wait(20); r.frame(9)
        r.controller.newCook()
        assertFalse(r.state.oldCookChoice)
        assertEquals(listOf(8.0, 9.0), r.state.cook.samples.map { it.c })
        assertEquals(3, r.dao.readings.count { it.cookId == 1L })
    }

    @Test fun a_rest_never_finishes_while_the_question_is_open() = runTest {
        val r = oldCookRig(this, phase = "RESTING")
        r.frame(31)
        repeat(30) { r.wait(30); r.frame(if (it < 20) 33 else 30) }
        assertEquals(Phase.RESTING, r.state.cook.phase)
        assertNull(r.state.alarm)
    }

    // ---- 6: alarms nobody acknowledged come back after a reconnect ----

    @Test fun an_unacknowledged_pull_sounds_again_after_disconnect_and_reconnect() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        for (c in 30..40) { r.wait(30); r.frame(c) }
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
        r.controller.disconnect()
        assertNull(r.state.alarm)
        r.controller.connect("AA"); runCurrent()
        r.frame(41)
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
    }

    @Test fun an_acknowledged_pull_stays_quiet_after_a_reconnect() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        for (c in 30..40) { r.wait(30); r.frame(c) }
        r.controller.stopAlarm()
        r.controller.disconnect()
        r.controller.connect("AA"); runCurrent()
        r.frame(41)
        assertNull(r.state.alarm)
    }

    // ---- 7: a probe that goes quiet while the base talks ----

    @Test fun a_probe_quiet_for_90_seconds_while_the_base_talks_is_signal_lost() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.frame(12); r.base()
        repeat(14) { r.wait(7); r.base() }
        assertTrue(r.state.probeQuiet); assertFalse(r.state.live)
        assertEquals(AlertKind.SIGNAL_LOST, r.state.alarm?.kind)
        r.frame(12)
        assertFalse(r.state.probeQuiet); assertTrue(r.state.live)
        assertNull(r.state.alarm)
    }

    @Test fun the_real_cadence_with_gaps_up_to_20_seconds_never_counts_as_quiet() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.frame(12)
        repeat(40) { r.wait(20); r.base(); r.frame(12); assertFalse(r.state.probeQuiet); assertNull(r.state.alarm) }
    }

    @Test fun a_silent_link_is_a_lost_connection_and_not_a_quiet_probe() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.frame(12); r.base()
        r.wait(120)
        assertFalse(r.state.probeQuiet)
        assertEquals(AlertKind.CONNECTION_LOST, r.state.alarm?.kind)
    }

    // ---- 11: undo clears the rest-peak notice ----

    @Test fun undo_pull_clears_the_rest_peak_notice() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        for (c in 30..40) { r.wait(30); r.frame(c) }
        r.controller.markPulled()
        repeat(12) { r.wait(30); r.frame(41) }
        r.wait(30); r.frame(39)
        assertEquals(Phase.DONE, r.state.cook.phase)
        assertEquals(AlertKind.REST_PEAK, r.state.alarm?.kind)
        r.controller.undoPull()
        assertNull(r.state.alarm)
    }

    // ---- 13: a hand-started connection that never hears anything ----

    @Test fun a_hand_started_connection_without_frames_ends_ten_minutes_after_the_app_went_to_the_background() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.wait(40 * 60)
        assertTrue("keeps trying while the app is open", r.state.active)
        r.controller.setForeground(false)
        r.wait(9 * 60)
        assertTrue(r.state.active)
        r.wait(2 * 60)
        assertFalse(r.state.active)
    }

    @Test fun coming_back_to_the_app_cancels_the_background_limit() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.controller.setForeground(false); r.wait(9 * 60)
        r.controller.setForeground(true); r.wait(30 * 60)
        assertTrue(r.state.active)
    }

    // ---- 9: probe 2 of an earlier session ----

    @Test fun probe_2_is_cleared_when_a_new_session_starts() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.frame(12); r.base(probes = 2); r.link.emit(probe2Frame(34)); runCurrent()
        assertNotNull(r.state.probe2)
        r.controller.disconnect()
        r.controller.connect("AA"); runCurrent()
        assertNull(r.state.probe2)
    }

    private companion object {
        val PLAN = CookPlan(ovenC = null, goalC = 40.0, shape = Shape.ROUND, weightKg = 1.2)
    }
}
