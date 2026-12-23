package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.cook.LinkFactory
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.core.Units
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The thermometer's alarm follows the plan, manual changes win, and the message when the base vanishes early. */
@OptIn(ExperimentalCoroutinesApi::class)
class FollowPlanControllerTest {
    private class Rig(val scope: TestScope, plan: CookPlan, hold: Boolean) {
        val link = FakeLink { scope.currentTime }
        val saved = ArrayList<CookPlan>()
        val controller = CookController(
            scope = scope.backgroundScope, store = MemoryStore("AA"),
            factory = object : LinkFactory {
                override fun gatt(): ThermometerLink = link
                override fun simulated(): ThermometerLink = link
            },
            wallClock = Clock { scope.currentTime }, plan = plan, holdFirstFrame = hold,
        ).also { it.onPlanChanged = { p -> saved += p } }
        val state get() = controller.state.value
        /** The alarm temperatures written to probe 1, in order. */
        val writes get() = link.writesOfType(0x01).map { (it[7].toInt() and 0xff) - 50 }
        val want get() = Units.jsRound(state.cook.plan.pullC!!).toInt()
        fun frame(target: Int, temp: Int = 20) { link.emit(probeFrame(temp, target)); scope.runCurrent() }
        fun pause(ms: Long) { scope.advanceTimeBy(ms); scope.runCurrent() }
        fun plan(edit: (CookPlan) -> CookPlan) { controller.setPlan(edit(state.plan)); scope.runCurrent() }
        fun follow() = plan { it.copy(autoSend = true) }
        fun connect() { controller.connect("AA"); scope.runCurrent() }
        fun reconnect() { link._state.value = LinkState.RECONNECTING; scope.runCurrent(); link._state.value = LinkState.CONNECTED; scope.runCurrent() }
    }

    /** No oven temperature: the take-out temperature is the goal itself, so the numbers are easy to read. */
    private val plain = CookPlan(goalC = 50.0, shape = Shape.ROUND)
    private fun TestScope.rig(plan: CookPlan = plain, hold: Boolean = false) = Rig(this, plan, hold)

    // ---- A1: choosing turns following on ----

    @Test fun chosen_while_connected_is_written_at_once() = runTest {
        val r = rig(); r.connect(); r.frame(75)
        r.follow()
        assertEquals(listOf(50), r.writes)
    }

    @Test fun without_an_oven_temperature_the_goal_itself_is_written() = runTest {
        val r = rig(); r.connect(); r.frame(75)
        r.follow()
        assertEquals(50.0, r.state.cook.plan.pullC!!, 0.0)
        assertEquals(listOf(50), r.writes)
    }

    @Test fun chosen_before_connecting_is_written_after_the_first_accepted_probe_frame() = runTest {
        val r = rig(hold = true)
        r.follow()
        r.connect()
        assertTrue(r.writes.isEmpty())
        r.frame(75)                       // held by the first-frame gate
        assertTrue(r.writes.isEmpty())
        r.pause(1_000); r.frame(75)        // its partner confirms it
        assertEquals(listOf(50), r.writes)
    }

    @Test fun an_untouched_plan_writes_nothing_on_connect() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.pause(20_000); r.frame(75)
        assertTrue(r.writes.isEmpty())
    }

    // ---- A2: later changes ----

    @Test fun a_new_value_does_not_wait_for_the_resend_interval() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow()
        r.pause(100); r.frame(50)
        r.pause(100); r.plan { it.copy(goalC = 55.0) }
        r.pause(700)
        assertEquals(listOf(50, 55), r.writes)
    }

    @Test fun rapid_presses_give_one_write_700_ms_after_the_last() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow(); r.frame(50)
        for (g in listOf(51.0, 52.0, 53.0)) { r.pause(300); r.plan { it.copy(goalC = g) }; r.frame(50) }
        r.pause(690)
        assertEquals("nothing while the presses go on", listOf(50), r.writes)
        r.pause(20)
        assertEquals(listOf(50, 53), r.writes)
    }

    @Test fun apply_sends_at_once() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow(); r.frame(50)
        r.plan { it.copy(goalC = 60.0) }
        r.controller.sendPlanNow(); runCurrent()
        assertEquals(listOf(50, 60), r.writes)
        r.pause(2_000)
        assertEquals("the debounced write is not sent a second time", listOf(50, 60), r.writes)
    }

    @Test fun an_unconfirmed_value_is_retried_and_reported_not_confirmed() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow()
        r.pause(5_000); r.frame(75)
        assertEquals(listOf(50, 50), r.writes)
        r.pause(2_000)
        assertEquals(io.github.coffee0297.openmeatprobe.core.SetpointState.SILENT, r.state.cook.pendingSetpoint!!.state)
    }

    @Test fun apply_after_not_confirmed_writes_again_at_once() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow()
        r.pause(5_000); r.frame(75); r.pause(2_000)
        r.controller.sendPlanNow(); runCurrent()
        assertEquals(listOf(50, 50, 50), r.writes)
    }

    // ---- A3: manual changes win ----

    @Test fun minus_on_the_phone_stops_following_and_is_saved() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow(); r.frame(50)
        r.controller.nudgeSetpoint(-1)
        assertFalse(r.state.plan.autoSend)
        assertEquals(false, r.saved.last().autoSend)
        r.pause(800); r.frame(49); r.pause(20_000); r.frame(49)
        assertEquals(listOf(50, 49), r.writes)
    }

    @Test fun a_change_on_the_base_stops_following_and_is_saved() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow(); r.frame(50)
        r.pause(10_000); r.frame(52)
        assertFalse(r.state.plan.autoSend)
        assertEquals(false, r.saved.last().autoSend)
        r.pause(20_000); r.frame(52)
        assertEquals(listOf(50), r.writes)
    }

    @Test fun a_value_the_base_already_had_counts_as_confirmed() = runTest {
        val r = rig(); r.connect(); r.frame(50); r.follow()
        assertTrue(r.writes.isEmpty())
        r.pause(10_000); r.frame(51)
        assertFalse(r.state.plan.autoSend)
        assertTrue(r.writes.isEmpty())
    }

    @Test fun an_old_frame_between_the_write_and_its_echo_is_not_a_button_press() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow(); r.frame(50)
        r.plan { it.copy(goalC = 55.0) }; r.pause(700)
        r.frame(50)                       // still the previous value
        assertTrue(r.state.plan.autoSend)
        r.frame(55)
        assertTrue(r.state.plan.autoSend)
    }

    @Test fun a_quick_change_back_and_forth_is_not_a_button_press() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow(); r.frame(50)
        r.plan { it.copy(goalC = 55.0) }; r.pause(700)     // 55 is on its way
        r.plan { it.copy(goalC = 50.0) }; r.pause(700)     // and straight back
        r.frame(50); r.frame(55); r.frame(50)
        assertTrue(r.state.plan.autoSend)
    }

    @Test fun the_base_back_after_a_reconnect_with_another_value_gets_the_plan_again() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow(); r.frame(50)
        r.pause(10_000); r.reconnect()
        assertEquals("no write before a probe frame of the new connection", listOf(50), r.writes)
        r.frame(75)
        assertTrue(r.state.plan.autoSend)
        assertEquals(listOf(50, 50), r.writes)
    }

    @Test fun the_base_after_disconnect_and_connect_gets_the_plan_again() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow(); r.frame(50)
        r.controller.disconnect(); runCurrent()
        r.pause(10_000); r.connect(); r.frame(93)
        assertTrue(r.state.plan.autoSend)
        assertEquals(listOf(50, 50), r.writes)
    }

    @Test fun a_plan_change_after_a_reconnect_waits_for_the_thermometer() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow(); r.frame(50)
        r.pause(10_000); r.reconnect()
        r.plan { it.copy(goalC = 55.0) }; r.pause(700)
        assertEquals(listOf(50), r.writes)
        r.frame(50)
        assertEquals(listOf(50, 55), r.writes)
    }

    // ---- A4: only while cooking ----

    @Test fun nothing_is_written_while_resting() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.follow(); r.frame(50)
        r.controller.markPulled(); runCurrent()
        assertEquals(Phase.RESTING, r.state.cook.phase)
        r.plan { it.copy(goalC = 60.0) }; r.pause(6_000); r.frame(50)
        assertEquals(listOf(50), r.writes)
    }

    @Test fun the_base_value_is_only_reported_while_heard_on_this_connection() = runTest {
        val r = rig(); r.connect()
        assertEquals(null, r.state.baseTargetC)
        r.frame(75)
        assertEquals(75, r.state.baseTargetC)
        r.link._state.value = LinkState.RECONNECTING; runCurrent()
        assertEquals(null, r.state.baseTargetC)
    }

    // ---- C: the base vanishes early ----

    private fun Rig.lose() { pause(61_000) }

    @Test fun base_gone_just_after_the_start_is_reported() = runTest {
        val r = rig(); r.connect(); r.frame(75, temp = 20); r.lose()
        assertFalse(r.state.active)
        assertTrue(r.state.lostEarly)
        assertFalse(r.state.stoppedLooking)
    }

    @Test fun no_message_without_a_goal() = runTest {
        val r = rig(CookPlan()); r.connect(); r.frame(75); r.lose()
        assertFalse(r.state.active); assertFalse(r.state.lostEarly)
    }

    @Test fun no_message_without_a_valid_reading() = runTest {
        val r = rig(); r.connect(); r.link.emit(probeFrame(20, 75, status = 8)); runCurrent(); r.lose()
        assertFalse(r.state.active); assertFalse(r.state.lostEarly)
    }

    @Test fun no_message_when_the_user_disconnects() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.controller.disconnect(); r.pause(61_000)
        assertFalse(r.state.lostEarly)
    }

    @Test fun no_message_when_an_automatic_reconnect_hears_nothing() = runTest {
        val r = rig(); r.controller.autoReconnect(); r.pause(61_000)
        assertFalse(r.state.active); assertFalse(r.state.lostEarly)
    }

    @Test fun no_message_for_the_simulated_thermometer() = runTest {
        val r = rig(); r.link.simulated = true; r.controller.startSimulated(); runCurrent(); r.frame(75)
        r.pause(61_000)
        assertFalse(r.state.lostEarly)
    }

    @Test fun no_message_when_the_cook_is_done() = runTest {
        val r = rig(); r.connect(); r.frame(75, temp = 49)
        r.controller.markPulled(); runCurrent()
        for (t in listOf(50, 52, 53, 53, 53, 53, 53, 53, 53, 53, 53, 52)) { r.pause(30_000); r.frame(75, temp = t) }
        assertEquals(Phase.DONE, r.state.cook.phase)
        r.lose()
        assertFalse(r.state.active); assertFalse(r.state.lostEarly)
    }

    @Test fun a_cook_in_progress_keeps_the_ten_minute_message_only() = runTest {
        val r = rig(); r.connect(); r.frame(75, temp = 8); r.pause(61_000)
        assertTrue(r.state.active)
        r.pause(600_000)
        assertTrue(r.state.stoppedLooking); assertFalse(r.state.lostEarly)
    }

    @Test fun connecting_again_clears_the_early_message_flag() = runTest {
        val r = rig(); r.connect(); r.frame(75); r.lose()
        r.connect()
        assertFalse(r.state.lostEarly)
    }
}
