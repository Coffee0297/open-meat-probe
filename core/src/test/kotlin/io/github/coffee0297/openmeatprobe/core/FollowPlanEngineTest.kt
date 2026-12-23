package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The engine's rules for the thermometer following the plan. No oven temperature: the take-out temperature is the goal. */
class FollowPlanEngineTest {
    private val engine = CookEngine(CookPlan(goalC = 50.0, autoSend = true))

    private fun frame(target: Int, now: Long) = engine.onProbe(
        InFrame.Probe(probe = 1, tempC = 20, tempRaw = 70, battRaw = 320, food = 0, targetC = target, status = 4, lowBatt = false,
            targetReached = false, received = true, noSignal = false, taste = 0),
        now,
    )
    private fun goal(c: Double, now: Long) = engine.setPlan(engine.currentPlan.copy(goalC = c), now)
    private fun send(now: Long) = engine.autoSendValue(now)?.also { engine.sendSetpoint(it, now, retry = true) }
    private val follows get() = engine.currentPlan.autoSend

    @Test fun a_new_value_goes_at_once_the_same_one_waits() {
        frame(75, 0); assertEquals(50, send(0))
        assertEquals(null, send(1_000))
        goal(55.0, 1_500); assertEquals(55, send(1_500))
        assertEquals(null, send(6_000))
        assertEquals(55, send(6_500))
    }

    @Test fun a_retry_does_not_restart_the_wait_for_the_echo() {
        frame(75, 0); send(0); send(5_000)
        engine.tick(6_000, 6_000, LinkState.CONNECTED)
        assertEquals(SetpointState.SILENT, engine.state.pendingSetpoint!!.state)
    }

    @Test fun nothing_is_written_from_a_frame_of_an_earlier_connection() {
        frame(75, 0)
        engine.newConnection()
        assertEquals(null, engine.autoSendValue(1_000))
    }

    @Test fun another_value_after_agreement_turns_following_off() {
        frame(75, 0); send(0); frame(50, 100)
        frame(52, 10_000)
        assertFalse(follows)
    }

    @Test fun another_value_before_agreement_does_not() {
        frame(75, 0); send(0)
        engine.tick(7_000, 7_000, LinkState.CONNECTED) // never echoed
        frame(52, 10_000)
        assertTrue(follows)
    }

    @Test fun a_value_written_moments_ago_is_not_a_press() {
        frame(75, 0); send(0); frame(50, 100)
        goal(55.0, 1_000); send(1_000)
        goal(50.0, 2_000); send(2_000)
        frame(50, 2_100); frame(55, 2_200)
        assertTrue(follows)
    }

    @Test fun agreement_is_forgotten_with_a_new_connection() {
        frame(75, 0); send(0); frame(50, 100)
        engine.newConnection()
        frame(93, 20_000)
        assertTrue(follows)
        assertEquals(50, send(20_000))
    }
}
