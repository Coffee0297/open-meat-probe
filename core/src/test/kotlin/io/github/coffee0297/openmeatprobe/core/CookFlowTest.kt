package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun probeFrame(temp: Int, target: Int = 75): InFrame.Probe =
    Frames.parseFrame(Frames.withChecksum(byteArrayOf(
        0xcc.toByte(), 0xdd.toByte(), 0x0a, 1, (temp + 50).toByte(), 0x8b.toByte(), 0, (target + 50).toByte(), 4,
    ))) as InFrame.Probe

class PlanHintTest {
    private val round = CookPlan(ovenC = 180.0, goalC = 55.0, shape = Shape.ROUND, weightKg = 1.2, rest = RestMethod.UNCOVERED)
    private fun hint(p: CookPlan): PlanHint = PlanHints.of(p, CookEngine(p).state.plan)

    @Test fun no_goal() = assertEquals(PlanHint.NoGoal, hint(round.copy(goalC = null)))

    @Test fun no_oven_comes_after_no_goal() {
        assertEquals(PlanHint.NoOven, hint(round.copy(ovenC = null)))
        assertEquals(PlanHint.NoGoal, hint(round.copy(ovenC = null, goalC = null)))
    }

    @Test fun oven_not_hotter_than_goal() {
        assertEquals(PlanHint.OvenTooCold, hint(round.copy(ovenC = 55.0)))
        assertEquals(PlanHint.OvenTooCold, hint(round.copy(ovenC = 40.0)))
    }

    @Test fun missing_weight_or_thickness() {
        assertEquals(PlanHint.NeedWeight, hint(round.copy(weightKg = null)))
        assertEquals(PlanHint.NeedThickness, hint(round.copy(shape = Shape.FLAT, thicknessCm = null)))
        assertEquals(PlanHint.NeedWeight, hint(round.copy(shape = Shape.OBLONG, weightKg = 0.0)))
    }

    @Test fun ready_gives_carry_over_and_pull_temperature() {
        val h = hint(round) as PlanHint.Ready
        assertTrue(h.riseC > 0 && h.pullC < 55.0)
        assertEquals(55.0, h.pullC + h.riseC, 1e-9)
        assertEquals(55.0, h.goalC, 0.0)
        assertFalse(h.adjusted)
    }

    @Test fun adjusted_only_when_calibration_differs_by_more_than_0_02() {
        assertFalse((hint(round.copy(calib = 1.019)) as PlanHint.Ready).adjusted)
        assertFalse((hint(round.copy(calib = 0.981)) as PlanHint.Ready).adjusted)
        assertTrue((hint(round.copy(calib = 1.03)) as PlanHint.Ready).adjusted)
        assertTrue((hint(round.copy(calib = 0.9)) as PlanHint.Ready).adjusted)
    }

    @Test fun plan_pull_temperature_matches_what_the_engine_shows() {
        val e = CookEngine(round)
        assertEquals((hint(round) as PlanHint.Ready).pullC, e.state.plan.pullC!!, 1e-12)
    }
}

class HeroTest {
    private val t0 = 1_000_000L
    private val withOven = CookPlan(ovenC = 180.0, goalC = 55.0, shape = Shape.ROUND, weightKg = 1.2)

    private fun hero(e: CookEngine, now: Long): Hero? = Heroes.of(e.state, e.currentPlan, e.remainingSec(now), now)

    @Test fun nothing_without_readings() {
        assertNull(hero(CookEngine(withOven), t0))
    }

    @Test fun collecting_then_too_early_then_an_estimate() {
        val e = CookEngine(withOven)
        e.onProbe(probeFrame(10), t0)
        val first = hero(e, t0)!!
        assertEquals(HeroKey.LEAD_PULL_AT, first.lead.key)
        assertEquals(HeroKey.ETA_COLLECTING, first.eta!!.key)
        var now = t0
        for (i in 1..40) { now += 30_000; e.onProbe(probeFrame(10 + i / 2), now) }
        val h = hero(e, now)!!
        assertEquals(HeroKey.ETA_IN, h.eta!!.key)
        assertTrue(h.eta!!.a > 0)
        assertEquals(now + (h.eta!!.a * 1000).toLong(), h.eta!!.atMs)
        val range = h.sub.first { it.key == HeroKey.SUB_RANGE }
        assertTrue(range.a <= h.eta!!.a + 1e-6 && range.b >= h.eta!!.a - 1e-6)
    }

    @Test fun without_oven_the_lead_is_the_goal_and_a_line_estimate_is_flagged_rough() {
        val e = CookEngine(withOven.copy(ovenC = null))
        var now = t0
        for (i in 0..60) { e.onProbe(probeFrame(10 + i / 2), now); now += 30_000 }
        val h = hero(e, now)!!
        assertEquals(HeroKey.LEAD_GOAL, h.lead.key)
        if (h.eta?.key == HeroKey.ETA_IN && e.state.prediction.method == EtaMethod.LINE) {
            assertTrue(h.sub.any { it.key == HeroKey.SUB_ROUGH })
        }
    }

    @Test fun pull_now_and_goal_reached() {
        val e = CookEngine(withOven)
        val pull = Units.jsRound(e.state.plan.pullC!!).toInt()
        e.onProbe(probeFrame(pull), t0)
        val h = hero(e, t0)!!
        assertEquals(HeroKey.LEAD_PULL_NOW, h.lead.key)
        assertEquals(HeroKey.ETA_RISES_TO, h.eta!!.key)

        val noRise = CookEngine(CookPlan(ovenC = null, goalC = 55.0, shape = Shape.ROUND, weightKg = 1.2))
        noRise.onProbe(probeFrame(55), t0)
        assertEquals(HeroKey.LEAD_GOAL_REACHED, hero(noRise, t0)!!.lead.key)
    }

    @Test fun oven_too_cold_and_no_goal() {
        val cold = CookEngine(withOven.copy(ovenC = 50.0))
        for (i in 0..30) cold.onProbe(probeFrame(20 + i / 3), t0 + i * 30_000L)
        assertEquals(HeroKey.ETA_OVEN_COLD, hero(cold, t0 + 900_000)!!.eta!!.key)
        val none = CookEngine(withOven.copy(goalC = null))
        none.onProbe(probeFrame(20), t0)
        assertEquals(HeroKey.LEAD_NO_GOAL, hero(none, t0)!!.lead.key)
    }

    @Test fun resting_then_done_texts() {
        val e = CookEngine(withOven)
        var now = t0
        e.onProbe(probeFrame(49), now)
        e.markPulled(now)
        val pull = e.state.pull!!
        var h = hero(e, now)!!
        assertEquals(HeroKey.LEAD_RESTING, h.lead.key)
        assertEquals(HeroKey.ETA_RISEN_SINCE, h.eta!!.key)
        assertEquals(49.0, h.eta!!.b, 0.0)
        assertEquals(HeroKey.SUB_EXPECTED_PEAK, h.sub.single().key)
        assertEquals(49.0 + pull.rise, h.sub.single().a, 1e-9)
        for (c in listOf(50, 51, 52, 53) + List(24) { 53 } + listOf(52)) {
            now += 30_000
            e.onProbe(probeFrame(c), now)
            if (e.state.phase == Phase.DONE) break
        }
        assertEquals(Phase.DONE, e.state.phase)
        h = hero(e, now)!!
        assertEquals(HeroKey.LEAD_PEAKED, h.lead.key)
        assertEquals(53.0, h.lead.a, 0.0)
        assertEquals(HeroKey.ETA_ROSE, h.eta!!.key)
        assertEquals(HeroKey.SUB_PREDICTED, h.sub.single().key)
        assertNotNull(e.state.calibration)
    }
}

class RailTest {
    private fun s(vararg c: Double) = c.mapIndexed { i, v -> Sample(i * 30.0, v) }

    @Test fun scale_rounds_outwards_to_tens_and_is_at_least_30_wide() {
        val sc = Rail.scale(s(8.0, 20.0), goalC = 55.0, lastC = 20.0)
        assertEquals(0, sc.lo)
        assertEquals(60, sc.hi)
        val narrow = Rail.scale(s(40.0, 42.0), goalC = null, lastC = 42.0)
        assertEquals(30, narrow.lo)
        assertEquals(60, narrow.hi)
        assertEquals(listOf(30, 40, 50, 60), narrow.ticks)
    }

    @Test fun fraction_is_clamped() {
        val sc = RailScale(0, 60)
        assertEquals(0.5, sc.fraction(30.0), 1e-12)
        assertEquals(0.0, sc.fraction(-5.0), 0.0)
        assertEquals(1.0, sc.fraction(99.0), 0.0)
    }

    @Test fun pull_mark_needs_carry_over_and_two_degrees() {
        assertTrue(Rail.showPullMark(55.0, 49.0, 6.0))
        assertFalse(Rail.showPullMark(55.0, 54.0, 1.0))
        assertFalse(Rail.showPullMark(55.0, 55.0, 0.0))
        assertFalse(Rail.showPullMark(null, 49.0, 6.0))
        assertFalse(Rail.showPullMark(55.0, null, 6.0))
    }
}

class InputAndUnitTest {
    @Test fun numbers_take_comma_or_dot() {
        assertEquals(1.5, NumberInput.parse("1,5")!!, 0.0)
        assertEquals(1.5, NumberInput.parse("1.5")!!, 0.0)
        assertEquals(180.0, NumberInput.parse(" 180 ")!!, 0.0)
        assertEquals(0.5, NumberInput.parse(",5")!!, 0.0)
    }

    @Test fun blank_and_junk_are_null() {
        assertNull(NumberInput.parse(""))
        assertNull(NumberInput.parse("  "))
        assertNull(NumberInput.parse("abc"))
        assertNull(NumberInput.parse("1,2,3"))
        assertNull(NumberInput.parse("NaN"))
        assertNull(NumberInput.parse("Infinity"))
    }

    @Test fun temperature_points_and_differences_convert_differently() {
        assertEquals(131.0, Units.fromCelsius(55.0, TempUnit.F), 1e-9)
        assertEquals(55.0, Units.toCelsius(131.0, TempUnit.F), 1e-9)
        assertEquals(55.0, Units.fromCelsius(55.0, TempUnit.C), 0.0)
        assertEquals(9.0, Units.deltaFromCelsius(5.0, TempUnit.F), 1e-9)
        assertEquals(5.0, Units.deltaFromCelsius(5.0, TempUnit.C), 0.0)
    }
}

class AutoSendTest {
    private val t0 = 5_000_000L
    private val plan = CookPlan(ovenC = 180.0, goalC = 55.0, shape = Shape.ROUND, weightKg = 1.2, autoSend = true)

    @Test fun resend_only_after_5_seconds_and_never_when_off_or_after_the_pull() {
        val e = CookEngine(plan)
        e.onProbe(probeFrame(20, target = 75), t0)
        val want = Units.jsRound(e.state.plan.pullC!!).toInt()
        e.sendSetpoint(want, t0)
        assertNull(e.autoSendValue(t0 + 4_999))
        assertEquals(want, e.autoSendValue(t0 + 5_000))
        e.sendSetpoint(want, t0 + 5_000)
        assertNull(e.autoSendValue(t0 + 9_999))
        assertEquals(want, e.autoSendValue(t0 + 10_000))

        e.setPlan(plan.copy(autoSend = false), t0 + 20_000)
        assertNull(e.autoSendValue(t0 + 20_000))
        e.setPlan(plan, t0 + 20_000)
        e.markPulled(t0 + 20_000)
        assertNull(e.autoSendValue(t0 + 30_000))
    }
}
