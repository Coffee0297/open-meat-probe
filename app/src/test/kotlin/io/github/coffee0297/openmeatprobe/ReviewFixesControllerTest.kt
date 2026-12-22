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

    // ---- 4: the old cook is offered while a normal new cook runs ----

    private suspend fun oldCookRig(scope: TestScope, phase: String = "COOKING"): Rig {
        val dao = FakeCookDao(); openCook(dao, listOf(10.0, 20.0, 30.0), phase)
        val r = Rig(scope, dao = dao, address = "AA")
        r.controller.resume(); scope.advanceTimeBy(40 * 60_000L)
        assertTrue(r.controller.autoReconnect()); scope.runCurrent()
        assertTrue(r.state.oldCookChoice)
        return r
    }

    @Test fun an_old_cook_starts_a_normal_new_cook_at_once_with_its_own_readings_stored() = runTest {
        val r = oldCookRig(this)
        assertTrue(r.state.cook.samples.isEmpty())
        r.frame(8); r.wait(20); r.frame(9)
        assertEquals(listOf(8.0, 9.0), r.state.cook.samples.map { it.c })
        assertEquals(2, r.dao.cooks.size)
        val temp = r.dao.cooks.keys.last()
        assertEquals(listOf(8.0, 9.0), r.dao.readings(temp).map { it.c })
        assertEquals(3, r.dao.readings(1L).size)
        assertTrue(r.dao.cooks.getValue(1L).ended); assertFalse(r.dao.cooks.getValue(temp).ended)
        assertTrue(r.state.oldCookChoice)
    }

    @Test fun the_take_out_alarm_works_during_the_question_and_meat_out_marks_the_new_cook() = runTest {
        val r = oldCookRig(this)
        for (c in 30..41) { r.wait(30); r.frame(c) }
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
        r.controller.markPulled()
        assertEquals(Phase.RESTING, r.state.cook.phase)
        assertEquals(41.0, r.state.cook.pull!!.c, 0.0)
        val old = r.dao.cooks.getValue(1L)
        assertEquals("COOKING", old.phase); assertNull(old.pullC)     // the old cook's last reading is not marked
    }

    @Test fun continuing_joins_readings_notes_and_take_out_onto_the_old_cook_in_one_go() = runTest {
        val r = oldCookRig(this)
        r.frame(33); r.wait(20); r.frame(34)
        r.controller.addNote("Turned"); runCurrent()
        r.controller.continueCook(); runCurrent()
        assertFalse(r.state.oldCookChoice)
        assertEquals(listOf(10.0, 20.0, 30.0, 33.0, 34.0), r.state.cook.samples.map { it.c })
        assertTrue(r.state.cook.samples[3].t > 60.0)
        assertEquals(1, r.dao.cooks.size)
        assertFalse(r.dao.cooks.getValue(1L).ended)
        assertEquals(listOf(10.0, 20.0, 30.0, 33.0, 34.0), r.dao.readings(1L).map { it.c })
        assertEquals(r.state.cook.samples.map { it.t }, r.dao.readings(1L).map { it.t })
        assertEquals(1L, r.dao.notes.single().cookId); assertEquals("Turned", r.dao.notes.single().text)
        assertEquals(1L, r.controller.currentCookId())
        r.wait(20); r.frame(35)                                           // carries on in the old cook
        assertEquals(1, r.dao.cooks.size); assertEquals(6, r.dao.readings(1L).size)
    }

    @Test fun continuing_keeps_probe_2_samples_of_the_new_cook_on_the_old_one() = runTest {
        val r = oldCookRig(this)
        r.frame(33); r.link.emit(probe2Frame(20)); runCurrent()
        r.wait(20); r.frame(34); r.link.emit(probe2Frame(21)); runCurrent()
        r.controller.continueCook(); runCurrent()
        assertEquals(listOf(20.0, 21.0), r.state.samples2.map { it.c })
        assertEquals(listOf(20.0, 21.0), r.dao.readings2(1L).map { it.c })
        assertEquals(1, r.dao.cooks.size)
    }

    @Test fun a_take_out_pressed_during_the_question_keeps_its_own_time_and_temperature_when_continuing() = runTest {
        val r = oldCookRig(this)
        r.frame(33); r.wait(20); r.frame(36)
        r.controller.markPulled()
        val pull = r.state.cook.pull!!
        r.wait(30); r.frame(37)
        r.controller.continueCook(); runCurrent()
        val shift = r.state.cook.samples[3].t       // the new cook's first reading was at its own 0
        assertEquals(Phase.RESTING, r.state.cook.phase)
        assertEquals(36.0, r.state.cook.pull!!.c, 0.0)
        assertEquals(pull.t + shift, r.state.cook.pull!!.t, 0.0)
        assertEquals("RESTING", r.dao.cooks.getValue(1L).phase)
        assertEquals(36.0, r.dao.cooks.getValue(1L).pullC!!, 0.0)
        assertEquals(r.state.cook.pull!!.t, r.dao.cooks.getValue(1L).pullT!!, 0.0)
    }

    @Test fun continuing_does_not_replay_a_take_out_alarm_the_user_stopped() = runTest {
        val r = oldCookRig(this)
        for (c in 30..41) { r.wait(30); r.frame(c) }
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
        r.controller.stopAlarm()
        r.controller.continueCook(); runCurrent()
        assertNull(r.state.alarm)
        r.wait(30); r.frame(42)
        assertNull(r.state.alarm)
    }

    @Test fun an_old_cook_that_was_resting_is_closed_into_history_and_nothing_is_asked() = runTest {
        val dao = FakeCookDao(); openCook(dao, listOf(10.0, 20.0, 30.0), "RESTING")
        val r = Rig(this, dao = dao, address = "AA")
        r.controller.resume(); advanceTimeBy(40 * 60_000L)
        assertTrue(r.controller.autoReconnect()); runCurrent()
        assertFalse(r.state.oldCookChoice)
        assertTrue(r.state.cook.samples.isEmpty())
        assertEquals("RESTING", dao.cooks.getValue(1L).phase)           // as it was: no peak, no learning
        assertTrue(dao.cooks.getValue(1L).ended)
        r.frame(45)                                                      // treated as not in progress: ends silently after 1 minute
        r.wait(70)
        assertFalse(r.state.active); assertNull(r.state.alarm)
        assertEquals(3, dao.readings(1L).size)
    }

    @Test fun joined_times_are_whole_seconds() = runTest {
        val r = oldCookRig(this)
        advanceTimeBy(500)
        r.frame(33); r.wait(20); r.frame(34)
        r.controller.continueCook(); runCurrent()
        assertTrue(r.state.cook.samples.all { it.t == Math.rint(it.t) })
        assertTrue(r.dao.readings(1L).all { it.t == Math.rint(it.t) })
    }

    @Test fun a_failed_join_keeps_memory_and_database_in_agreement_and_retries_without_losing_or_doubling_readings() = runTest {
        val r = oldCookRig(this)
        r.frame(33); r.wait(20); r.frame(34)
        r.controller.addNote("Turned"); runCurrent()
        r.dao.failJoinOnce = true
        r.controller.continueCook(); runCurrent()
        r.wait(5); r.wait(5)                                              // the next publishes write everything again and retry the move
        assertFalse(r.state.storageError)
        assertEquals(1, r.dao.cooks.size)
        assertEquals(listOf(10.0, 20.0, 30.0, 33.0, 34.0), r.dao.readings(1L).map { it.c })
        assertEquals(r.state.cook.samples.map { it.t }, r.dao.readings(1L).map { it.t })
        assertEquals(1L, r.dao.notes.single().cookId)
        r.wait(20); r.frame(35)
        assertEquals(6, r.dao.readings(1L).size)
    }

    @Test fun a_new_cook_after_a_failed_join_never_overwrites_the_saved_cook() = runTest {
        val r = oldCookRig(this)
        r.frame(33); r.wait(20); r.frame(34)
        r.dao.failJoinOnce = true
        r.controller.continueCook(); runCurrent()
        val startMs = r.dao.cooks.getValue(1L).startMs                    // the saved cook's own row, as the continue wrote it
        r.controller.newCook(); runCurrent()
        r.frame(8); r.wait(20); r.frame(9); r.wait(5)
        assertEquals(startMs, r.dao.cooks.getValue(1L).startMs)
        assertEquals(listOf(10.0, 20.0, 30.0), r.dao.readings(1L).map { it.c }.take(3))
        assertFalse(r.dao.readings(1L).any { it.c == 8.0 || it.c == 9.0 })
        assertEquals(listOf(8.0, 9.0), r.state.cook.samples.map { it.c })
    }

    @Test fun continuing_before_any_reading_still_saves_the_plan_and_restores_the_last_reading_time() = runTest {
        val r = oldCookRig(this)
        val lastAt = 60_000L                                              // the saved cook's last reading
        r.controller.setPlan(r.state.plan.copy(goalC = 66.0))
        r.controller.continueCook(); runCurrent()
        assertEquals(66.0, r.dao.cooks.getValue(1L).goalC!!, 0.0)
        assertEquals(lastAt, r.state.lastReadingMs)
        assertFalse(r.dao.cooks.getValue(1L).ended)
    }

    @Test fun new_cook_before_any_reading_closes_the_old_cook_in_the_database() = runTest {
        val r = oldCookRig(this)
        r.controller.keepAsNewCook(); runCurrent()
        assertTrue(r.dao.cooks.getValue(1L).ended)
        assertNull(r.dao.openCook())
    }

    @Test fun new_cook_answer_only_closes_the_question_and_leaves_the_old_cook_as_it_was() = runTest {
        val r = oldCookRig(this)
        r.frame(8); r.wait(20); r.frame(9)
        r.controller.keepAsNewCook()
        assertFalse(r.state.oldCookChoice)
        assertEquals(listOf(8.0, 9.0), r.state.cook.samples.map { it.c })
        assertEquals(2, r.dao.cooks.size)
        assertEquals(listOf(10.0, 20.0, 30.0), r.dao.readings(1L).map { it.c })
        assertTrue(r.dao.cooks.getValue(1L).ended)
    }

    @Test fun an_unanswered_question_loses_nothing_on_disconnect() = runTest {
        val r = oldCookRig(this)
        r.frame(8); r.wait(20); r.frame(9)
        r.controller.disconnect(); runCurrent()
        assertFalse(r.state.oldCookChoice)
        assertEquals(2, r.dao.cooks.size)
        assertEquals(listOf(8.0, 9.0), r.dao.readings(r.dao.cooks.keys.last()).map { it.c })
        assertEquals(3, r.dao.readings(1L).size)
    }

    @Test fun no_empty_temporary_cook_and_the_old_cook_comes_back_when_no_reading_ever_arrived() = runTest {
        val r = oldCookRig(this)
        r.controller.disconnect(); runCurrent()
        assertEquals(1, r.dao.cooks.size)
        assertFalse(r.dao.cooks.getValue(1L).ended)
        assertEquals(listOf(10.0, 20.0, 30.0), r.state.cook.samples.map { it.c })
        assertEquals(1L, r.controller.currentCookId())
    }

    @Test fun while_the_question_is_open_a_cook_resumed_at_45_degrees_is_still_in_progress() = runTest {
        val r = oldCookRig(this)
        r.frame(45); r.controller.stopAlarm()
        r.wait(100)                                  // base silent: an idle probe would end after 60 s
        assertTrue("an idle session would have ended silently", r.state.active)
        assertEquals(AlertKind.CONNECTION_LOST, r.state.alarm?.kind)
    }

    @Test fun after_new_cook_a_cook_at_45_degrees_is_idle_again() = runTest {
        val r = oldCookRig(this)
        r.frame(45)
        r.controller.keepAsNewCook()
        r.wait(70)
        assertFalse(r.state.active)
    }

    @Test fun deleting_the_old_cook_while_it_is_offered_drops_the_offer() = runTest {
        val r = oldCookRig(this)
        r.frame(8)
        r.controller.cookDeleted(1L)
        assertFalse(r.state.oldCookChoice)
        assertEquals(listOf(8.0), r.state.cook.samples.map { it.c })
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

    @Test fun a_probe_that_never_returns_after_a_reconnect_is_signal_lost_90_seconds_after_the_reconnect() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.frame(12); r.base()
        r.link._state.value = LinkState.RECONNECTING; runCurrent()
        r.wait(5)
        r.link._state.value = LinkState.CONNECTED; runCurrent()
        repeat(12) { r.wait(7); r.base() }                    // 84 s: not yet
        assertNull(r.state.alarm)
        repeat(4) { r.wait(7); r.base() }                     // more than 90 s of base frames only
        assertTrue(r.state.probeQuiet)
        assertEquals(AlertKind.SIGNAL_LOST, r.state.alarm?.kind)
    }

    // ---- C: a re-armed alarm waits for the thermometer ----

    @Test fun a_re_armed_take_out_alarm_does_not_sound_from_an_old_reading_nor_from_a_plan_edit_while_disconnected() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        for (c in 30..40) { r.wait(30); r.frame(c) }
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
        r.controller.disconnect()
        r.controller.connect("AA"); runCurrent()
        r.wait(5)
        assertNull(r.state.alarm)
        r.controller.setPlan(r.state.plan.copy(goalC = 38.0)); r.wait(3)
        assertNull("a plan edit must not queue an alarm from the old reading", r.state.alarm)
        r.frame(41)
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
    }

    // ---- D: probe 2 keeps its curve when the cook is resumed ----

    @Test fun reconnecting_keeps_the_probe_2_curve() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.frame(20); r.link.emit(probe2Frame(30)); runCurrent()
        r.wait(20); r.frame(21); r.link.emit(probe2Frame(31)); runCurrent()
        assertEquals(2, r.state.samples2.size)
        r.controller.disconnect()
        r.controller.connect("AA"); runCurrent()
        assertEquals(listOf(30.0, 31.0), r.state.samples2.map { it.c })
        assertNull(r.state.probe2)                             // the old frame is gone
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
