package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.cook.LinkFactory
import io.github.coffee0297.openmeatprobe.data.CookEntity
import io.github.coffee0297.openmeatprobe.data.ReadingEntity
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

/** The reliability fixes, on the controller with a fake link and virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LargeClass")
class ReliabilityControllerTest {
    private class Rig(val scope: TestScope, hold: Boolean = false, val dao: FakeCookDao = FakeCookDao(), address: String? = null) {
        val link = FakeLink(Clock { scope.currentTime })
        val store = MemoryStore(address)
        val controller = CookController(
            scope = scope.backgroundScope, store = store,
            factory = object : LinkFactory {
                override fun gatt(): ThermometerLink = link
                override fun simulated(): ThermometerLink = link
            },
            holdFirstFrame = hold, wallClock = Clock { scope.currentTime }, cooks = dao,
            plan = CookPlan(ovenC = null, goalC = 40.0, shape = Shape.ROUND, weightKg = 1.2),
        )
        val state get() = controller.state.value
    }

    private fun openCook(dao: FakeCookDao, temps: List<Double>, phase: String = "COOKING", startMs: Long = 0): Long {
        val id = 1L
        dao.next = 2
        dao.cooks[id] = CookEntity(id = id, startMs = startMs, goalC = 40.0, ovenC = null, weightKg = 1.2, phase = phase,
            pullT = if (phase == "COOKING") null else 60.0, pullC = if (phase == "COOKING") null else temps.last(), pullRise = 0.0,
            peakC = if (phase == "DONE") temps.last() else null, riseC = if (phase == "DONE") 1.0 else null)
        temps.forEachIndexed { i, c -> dao.readings += ReadingEntity(cookId = id, t = i * 30.0, c = c) }
        return id
    }

    // ---- 5: the placeholder frame ----

    @Test fun the_placeholder_frame_never_enters_the_cook() = runTest {
        val r = Rig(this, hold = true)
        r.controller.connect("AA"); runCurrent()
        // CC DD 0A 01 32 D2 07 7F 04: 0 degrees, status 04; 0.4 s later 23 degrees
        r.link.emit(Frames_placeholder()); runCurrent()
        assertTrue(r.state.cook.samples.isEmpty()); assertNull(r.state.cook.probe); assertFalse(r.state.live)
        advanceTimeBy(400); r.link.emit(probeFrame(23)); runCurrent()
        assertEquals(listOf(23.0), r.state.cook.samples.map { it.c })
        assertTrue(r.state.live)
        advanceTimeBy(20_000); runCurrent()
        assertTrue(r.dao.readings.none { it.c == 0.0 })
    }

    @Test fun meat_that_really_is_zero_degrees_is_accepted_after_three_seconds() = runTest {
        val r = Rig(this, hold = true)
        r.controller.connect("AA"); runCurrent()
        r.link.emit(probeFrame(0)); runCurrent()
        assertTrue(r.state.cook.samples.isEmpty())
        advanceTimeBy(3_100)
        assertEquals(listOf(0.0), r.state.cook.samples.map { it.c })
    }

    @Test fun every_reconnect_holds_the_first_frame_again() = runTest {
        val r = Rig(this, hold = true)
        r.controller.connect("AA"); runCurrent()
        r.link.emit(probeFrame(23)); runCurrent(); r.link.emit(probeFrame(23)); runCurrent()
        assertEquals(1, r.state.cook.samples.size)
        r.link._state.value = LinkState.RECONNECTING; runCurrent()
        assertFalse(r.state.live)
        r.link._state.value = LinkState.CONNECTED; runCurrent()
        assertFalse("nothing old counts as live before a frame of this connection", r.state.live)
        r.link.emit(probeFrame(0)); runCurrent()
        advanceTimeBy(400); r.link.emit(probeFrame(24)); runCurrent()
        assertEquals(24.0, r.state.cook.samples.last().c, 0.0)
        assertTrue(r.state.live)
    }

    // ---- 2 and 9: several alarms ----

    private suspend fun TestScope.pullAlarm(r: Rig) {
        r.controller.connect("AA"); runCurrent()
        for (c in listOf(10, 20, 30)) { r.link.emit(probeFrame(c)); advanceTimeBy(16_000); runCurrent() }
        r.link.emit(probeFrame(41)); runCurrent()
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
    }

    @Test fun a_connection_lost_alarm_never_hides_a_looping_pull_and_clearing_it_reveals_the_pull_again() = runTest {
        val r = Rig(this)
        pullAlarm(r)
        r.link._state.value = LinkState.RECONNECTING; runCurrent()   // judged at once, not at the next tick
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
        r.link._state.value = LinkState.CONNECTED; runCurrent()
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
        r.controller.stopAlarm(); runCurrent()
        assertNull(r.state.alarm)
    }

    @Test fun stopping_the_pull_reveals_the_connection_lost_alarm_that_came_after() = runTest {
        val r = Rig(this)
        pullAlarm(r)
        r.link._state.value = LinkState.RECONNECTING; runCurrent()
        r.controller.stopAlarm(); runCurrent()
        assertEquals(AlertKind.CONNECTION_LOST, r.state.alarm?.kind)
        r.link._state.value = LinkState.CONNECTED; runCurrent()
        assertNull(r.state.alarm)
    }

    @Test fun meat_out_clears_the_pull_and_a_swiped_notification_stops_only_its_own_alarm() = runTest {
        val r = Rig(this)
        pullAlarm(r)
        val id = r.state.alarm!!.id
        r.controller.dismissAlarm(id + 100); runCurrent()
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)   // a stale id does nothing
        r.controller.dismissAlarm(id); runCurrent()
        assertNull(r.state.alarm)
    }

    @Test fun the_five_minute_notice_does_not_come_back_after_the_pull_alarm() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        var seenFive = false
        for (c in 20..38 step 2) {
            r.link.emit(probeFrame(c)); advanceTimeBy(30_000); runCurrent()
            if (r.state.alarm?.kind == AlertKind.FIVE_MINUTES) seenFive = true
        }
        assertTrue("the notice came first", seenFive)
        r.link.emit(probeFrame(41)); runCurrent()
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
        r.controller.markPulled(); runCurrent()
        assertNull(r.state.alarm)
    }

    // ---- 10: meat out silences the base ----

    @Test fun meat_out_silences_a_sounding_base_and_the_base_cannot_restart_the_phone_alarm() = runTest {
        val r = Rig(this)
        pullAlarm(r)
        r.link.emit(baseFrame(alarm = true)); runCurrent()     // sounding, but held back by the looping pull
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
        r.controller.markPulled(); runCurrent()
        assertNull(r.state.alarm)
        assertTrue("a silence frame was sent", r.link.writesOfType(0x0F).isNotEmpty())
        r.link.emit(baseFrame(alarm = true)); runCurrent()      // still sounding for a moment
        assertNull("the phone alarm does not start for a base alarm already dealt with", r.state.alarm)
    }

    // ---- 6: an unreachable thermometer ----

    @Test fun auto_reconnect_with_nothing_cooking_gives_up_quietly_after_a_minute() = runTest {
        val r = Rig(this, address = "AA"); r.link.staysConnecting = true
        assertTrue(r.controller.autoReconnect()); runCurrent()
        advanceTimeBy(59_000); assertTrue(r.state.active)
        advanceTimeBy(2_000)
        assertFalse(r.state.active); assertFalse(r.state.stoppedLooking); assertNull(r.state.alarm)
    }

    @Test fun auto_reconnect_with_a_cook_in_progress_alarms_after_a_minute_and_gives_up_with_a_notice_after_ten() = runTest {
        val dao = FakeCookDao(); openCook(dao, listOf(10.0, 12.0, 14.0))
        val r = Rig(this, dao = dao, address = "AA"); r.link.staysConnecting = true
        assertTrue(r.controller.autoReconnect()); runCurrent()
        assertEquals(3, r.state.cook.samples.size)
        advanceTimeBy(59_000); assertNull(r.state.alarm)
        advanceTimeBy(2_000); assertEquals(AlertKind.CONNECTION_LOST, r.state.alarm?.kind)
        advanceTimeBy(8 * 60_000L); assertTrue(r.state.active)
        advanceTimeBy(2 * 60_000L)
        assertFalse(r.state.active); assertTrue(r.state.stoppedLooking)
    }

    @Test fun a_connection_started_by_hand_keeps_trying() = runTest {
        val r = Rig(this); r.link.staysConnecting = true
        r.controller.connect("AA"); runCurrent()
        advanceTimeBy(30 * 60_000L)
        assertTrue(r.state.active); assertNull(r.state.alarm)
    }

    // ---- 7: restore first ----

    @Test fun auto_reconnect_restores_the_saved_cook_before_connecting_and_does_not_end_it() = runTest {
        val dao = FakeCookDao(); openCook(dao, listOf(20.0, 25.0, 30.0))
        val r = Rig(this, dao = dao, address = "AA")
        assertTrue(r.controller.autoReconnect()); runCurrent()          // no resume() call before it
        assertEquals(3, r.state.cook.samples.size)
        advanceTimeBy(16_000); r.link.emit(probeFrame(33)); runCurrent()
        assertEquals(4, r.state.cook.samples.size)
        assertFalse("the saved cook went on", dao.cooks.getValue(1).ended)
        assertEquals(1, dao.cooks.size)
    }

    // ---- 4: new meat ----

    @Test fun a_finished_cook_is_not_continued_by_new_meat() = runTest {
        val dao = FakeCookDao(); openCook(dao, listOf(50.0, 55.0, 56.0, 56.0), phase = "DONE")
        val r = Rig(this, dao = dao, address = "AA")
        assertTrue(r.controller.autoReconnect()); runCurrent()
        assertTrue(r.state.cook.samples.isEmpty())
        advanceTimeBy(2_000); r.link.emit(probeFrame(8)); runCurrent()
        assertEquals(2, dao.cooks.size)
        assertTrue("the old cook stays in history", dao.cooks.getValue(1).ended)
        assertEquals(4, dao.readings.count { it.cookId == 1L })
        assertFalse(r.state.oldCookChoice)
    }

    @Test fun an_old_cook_in_progress_continues_but_asks() = runTest {
        val dao = FakeCookDao(); openCook(dao, listOf(10.0, 20.0, 30.0))
        val r = Rig(this, dao = dao, address = "AA")
        r.controller.resume(); advanceTimeBy(40 * 60_000L)
        assertTrue(r.controller.autoReconnect()); runCurrent()
        assertTrue(r.state.oldCookChoice)
        assertTrue("a normal new cook runs meanwhile", r.state.cook.samples.isEmpty())
        r.controller.continueCook()
        assertFalse(r.state.oldCookChoice); assertEquals(3, r.state.cook.samples.size)
    }

    @Test fun a_recent_cook_does_not_ask_and_the_new_cook_answer_closes_the_question() = runTest {
        val dao = FakeCookDao(); openCook(dao, listOf(10.0, 20.0, 30.0))
        val r = Rig(this, dao = dao, address = "AA")
        r.controller.resume(); advanceTimeBy(20 * 60_000L)
        r.controller.autoReconnect(); runCurrent()
        assertFalse(r.state.oldCookChoice)
        r.controller.disconnect(); advanceTimeBy(40 * 60_000L)
        r.controller.autoReconnect(); runCurrent()
        assertTrue(r.state.oldCookChoice)
        r.controller.keepAsNewCook()
        assertFalse(r.state.oldCookChoice); assertTrue(r.state.cook.samples.isEmpty())
    }

    @Test fun editing_the_plan_never_rewrites_a_finished_cook() = runTest {
        val dao = FakeCookDao(); openCook(dao, listOf(50.0, 55.0, 56.0, 56.0), phase = "DONE")
        val r = Rig(this, dao = dao)
        assertTrue(r.controller.resume())
        r.controller.setPlan(r.state.plan.copy(goalC = 80.0, ovenC = 250.0)); runCurrent()
        assertEquals(40.0, dao.cooks.getValue(1).goalC!!, 0.0)
        assertEquals("DONE", dao.cooks.getValue(1).phase)
    }

    // ---- 12: storage ----

    @Test fun a_failed_database_write_is_shown() = runTest {
        val r = Rig(this); r.dao.failWrites = true
        r.controller.connect("AA"); runCurrent()
        r.link.emit(probeFrame(20)); runCurrent()
        assertTrue(r.state.storageError)
        r.dao.failWrites = false
        advanceTimeBy(16_000); r.link.emit(probeFrame(21)); runCurrent()
        assertFalse(r.state.storageError)
    }

    @Test fun ending_the_running_cook_lets_the_queued_writes_finish_before_a_delete() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.link.emit(probeFrame(20)); runCurrent()
        val id = r.controller.currentCookId(); assertNotNull(id)
        assertEquals(id, r.state.cookId)
        r.controller.newCook(); r.controller.flushWrites()
        assertNull(r.controller.currentCookId())
        assertTrue(r.dao.cooks.getValue(id!!).ended)
    }

    // ---- 16: nothing old shown as current ----

    @Test fun connecting_shows_no_time_left_and_nothing_live() = runTest {
        val dao = FakeCookDao(); openCook(dao, (0 until 12).map { 10.0 + it * 2 })
        val r = Rig(this, dao = dao, address = "AA"); r.link.staysConnecting = true
        r.controller.autoReconnect(); runCurrent()
        assertFalse(r.state.live); assertNull(r.state.remainingSec)
    }

    // ---- 19: idle never sounds ----

    @Test fun losing_the_base_with_nothing_cooking_only_shows_status() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.link.emit(probeFrame(22)); runCurrent()
        r.link._state.value = LinkState.RECONNECTING; runCurrent()
        advanceTimeBy(30_000)
        assertNull(r.state.alarm)
        assertTrue(r.state.stale)
    }

    private fun Frames_placeholder() = io.github.coffee0297.openmeatprobe.core.Frames.withChecksum(
        byteArrayOf(0xcc.toByte(), 0xdd.toByte(), 0x0a, 1, 0x32, 0xd2.toByte(), 0x07, 0x7f, 0x04),
    )
}
