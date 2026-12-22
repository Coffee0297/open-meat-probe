package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Foods without an estimate (bread, cake, potatoes, reheating): only the target, and an alarm when it is reached. */
class NoEstimateTest {
    private val t0 = 1_000_000L
    private fun probe(temp: Int) = Frames.parseFrame(Frames.withChecksum(byteArrayOf(
        0xcc.toByte(), 0xdd.toByte(), 0x0a, 1, (temp + 50).toByte(), 0x8b.toByte(), 0, 125, 4,
    ))) as InFrame.Probe

    private fun plan(withFood: Boolean) = CookPlan(
        ovenC = 220.0, goalC = 90.0, shape = Shape.OBLONG, weightKg = 1.0, rest = RestMethod.FOIL,
        foodId = if (withFood) "other_rye_bread" else null,
    )

    private fun feed(e: CookEngine, from: Int, to: Int): List<AlertEvent> {
        val out = ArrayList<AlertEvent>()
        for (c in from..to) out += e.onProbe(probe(c), t0 + (c - from) * 30_000L)
        return out
    }

    @Test fun the_plan_has_no_carry_over_and_the_pull_temperature_is_the_target() {
        val e = CookEngine(plan(true))
        assertNull(e.state.plan.k)
        assertEquals(90.0, e.state.plan.pullC!!, 0.0)
        assertEquals(0.0, e.state.plan.riseC, 0.0)
        // the same numbers with an ordinary food do have carry-over
        val normal = CookEngine(plan(false))
        assertTrue(normal.state.plan.pullC!! < 90.0)
        assertTrue(normal.state.plan.riseC > 0.0)
    }

    @Test fun no_time_estimate_and_no_five_minute_warning_however_the_core_rises() {
        val e = CookEngine(plan(true))
        val events = feed(e, 20, 88)
        assertNotEquals(EtaState.OK, e.state.prediction.state)
        assertTrue(events.none { it.kind == AlertKind.FIVE_MINUTES })
        assertNull(e.remainingSec(t0 + 68 * 30_000L))
        // an ordinary food with the same readings gets an estimate and the warning
        val n = CookEngine(plan(false).copy(ovenC = null))
        val ev2 = feed(n, 20, 88)
        assertTrue(ev2.any { it.kind == AlertKind.FIVE_MINUTES } || n.state.prediction.state == EtaState.OK)
    }

    @Test fun the_alarm_comes_at_the_target_without_a_rise() {
        val e = CookEngine(plan(true))
        val events = feed(e, 20, 90)
        val pulls = events.filter { it.kind == AlertKind.PULL && !it.cleared }
        assertEquals(1, pulls.size)
        assertEquals(90, pulls.single().tempC)
        assertEquals(0.0, pulls.single().riseC!!, 0.0)
    }

    @Test fun switching_the_plan_to_a_no_estimate_food_clears_an_existing_estimate() {
        val e = CookEngine(plan(false).copy(ovenC = null))
        feed(e, 20, 40)
        e.setPlan(plan(true), t0 + 60 * 30_000L)
        assertEquals(90.0, e.state.plan.pullC!!, 0.0)
        assertEquals(0.0, e.state.plan.riseC, 0.0)
        assertNotEquals(EtaState.OK, e.state.prediction.state)
    }

    @Test fun marking_it_out_records_no_rise_and_never_learns_a_calibration() {
        val e = CookEngine(plan(true))
        feed(e, 20, 90)
        e.markPulled(t0 + 100 * 30_000L)
        assertEquals(0.0, e.state.pull!!.rise, 0.0)
    }

    @Test fun the_plan_hint_asks_for_nothing_but_the_target() {
        assertEquals(PlanHint.TargetOnly, PlanHints.of(plan(true), CookEngine(plan(true)).state.plan))
        assertEquals(PlanHint.NoGoal, PlanHints.of(plan(true).copy(goalC = null), CookEngine(plan(true)).state.plan))
        assertEquals(PlanHint.OvenTooCold, PlanHints.of(plan(false).copy(ovenC = 50.0), CookEngine(plan(false)).state.plan))
    }
}
