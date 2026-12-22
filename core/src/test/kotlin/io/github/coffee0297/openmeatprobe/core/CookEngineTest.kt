package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test








private fun probe(temp: Int, target: Int = 75, status: Int = 4, batt: Int = 0x8b, probeNo: Int = 1): InFrame.Probe =
    Frames.parseFrame(Frames.withChecksum(byteArrayOf(
        0xcc.toByte(), 0xdd.toByte(), 0x0a, probeNo.toByte(), (temp + 50).toByte(), batt.toByte(), 0,
        (target + 50).toByte(), status.toByte(),
    ))) as InFrame.Probe

private fun base(alarm: Boolean = false, batt: Int = 0xbb): InFrame.Base =
    Frames.parseFrame(Frames.withChecksum(byteArrayOf(
        0xcc.toByte(), 0xdd.toByte(), 0x0a, 0x0f, 1, 0x2c, batt.toByte(), if (alarm) 0x40 else 0, 1,
    ))) as InFrame.Base

class CookEngineTest {
    private val t0 = 1_000_000L
    // No oven temperature: pull temp = goal, ETA = straight line through the last 10 minutes.
    private val plan = CookPlan(ovenC = null, goalC = 55.0, shape = Shape.ROUND, weightKg = 1.2)
    private fun engine(p: CookPlan = plan, a: AlertSettings = AlertSettings.ALL) = CookEngine(p, a)
    private fun kinds(e: List<AlertEvent>) = e.filter { !it.cleared }.map { it.kind }

    /** Feeds 1 degree every 30 s from [from] to [to] inclusive; returns all events. */
    private fun ramp(e: CookEngine, from: Int, to: Int): List<AlertEvent> {
        val out = ArrayList<AlertEvent>()
        for (c in from..to) out += e.onProbe(probe(c), t0 + (c - 10) * 30_000L)
        return out
    }

    // ---- sampling ----

    @Test fun sampling_first_frame_starts_the_cook() {
        val e = engine()
        e.onProbe(probe(20), t0)
        assertEquals(listOf(Sample(0.0, 20.0)), e.state.samples)
        assertEquals(t0, e.state.startMs)
        assertEquals(Phase.COOKING, e.state.phase)
    }

    @Test fun sampling_same_temp_within_15s_adds_nothing_then_adds_at_15s() {
        val e = engine()
        e.onProbe(probe(20), t0)
        e.onProbe(probe(20), t0 + 5_000)
        e.onProbe(probe(20), t0 + 14_000)
        assertEquals(1, e.state.samples.size)
        e.onProbe(probe(20), t0 + 15_000)
        assertEquals(listOf(Sample(0.0, 20.0), Sample(15.0, 20.0)), e.state.samples)
    }

    @Test fun sampling_changed_temp_adds_immediately_and_same_second_overwrites() {
        val e = engine()
        e.onProbe(probe(20), t0)
        e.onProbe(probe(21), t0 + 2_000)
        e.onProbe(probe(22), t0 + 2_400)   // rounds to the same second: overwrites
        assertEquals(listOf(Sample(0.0, 20.0), Sample(2.0, 22.0)), e.state.samples)
    }

    @Test fun no_signal_frames_are_not_sampled_and_do_not_start_the_cook() {
        val e = engine()
        e.onProbe(probe(0, status = 4 or 8), t0)
        assertTrue(e.state.samples.isEmpty())
        assertNull(e.state.startMs)
    }

    @Test fun probe_two_is_ignored() {
        val e = engine()
        e.onProbe(probe(30, probeNo = 2), t0)
        assertTrue(e.state.samples.isEmpty())
        assertNull(e.state.probe)
    }

    // ---- ETA ----

    @Test fun eta_is_recomputed_against_the_pull_temp_not_the_goal() {
        val p = plan.copy(ovenC = 180.0)
        val e = engine(p)
        for (c in 10..30) e.onProbe(probe(c), t0 + (c - 10) * 30_000L)
        val pullC = e.state.plan.pullC!!
        assertTrue("pull temp must be below the goal with a hot oven", pullC < 55.0)
        val expected = Eta.predictEta(e.state.samples, pullC, 180.0, Shape.ROUND)
        assertEquals(expected.state, e.state.prediction.state)
        assertEquals(expected.etaSec, e.state.prediction.etaSec, 1e-9)
        assertEquals(t0 + 20 * 30_000L, e.state.predictionAtMs)
        val naive = Eta.predictEta(e.state.samples, 55.0, 180.0, Shape.ROUND)
        assertTrue(e.state.prediction.etaSec != naive.etaSec)
    }

    @Test fun remaining_counts_down_from_the_prediction() {
        val e = engine()
        ramp(e, 10, 30)
        val at = t0 + 20 * 30_000L
        val r0 = e.remainingSec(at)!!
        assertEquals(750.0, r0, 1.0)       // 25 degrees at 1 degree / 30 s
        assertEquals(r0 - 60.0, e.remainingSec(at + 60_000)!!, 1e-9)
    }

    @Test fun no_goal_state_when_goal_missing() {
        val e = engine(plan.copy(goalC = null))
        ramp(e, 10, 20)
        assertEquals(EtaState.NO_GOAL, e.state.prediction.state)
        assertNull(e.remainingSec(t0))
    }

    // ---- PULL ----

    @Test fun pull_fires_once_when_core_reaches_pull_temp() {
        val e = engine()
        val ev = ramp(e, 10, 54)
        assertFalse(AlertKind.PULL in kinds(ev))
        val at = t0 + 45 * 30_000L
        val hit = e.onProbe(probe(55), at)
        val pull = hit.single { it.kind == AlertKind.PULL }
        assertEquals(55, pull.tempC)
        assertEquals(0.0, pull.riseC!!, 0.0)
        assertTrue(AlertKind.PULL.loops)
        assertFalse(AlertKind.PULL in kinds(e.onProbe(probe(56), at + 30_000)))
    }

    @Test fun pull_rearms_below_pull_minus_one() {
        val e = engine()
        ramp(e, 10, 55)
        var at = t0 + 46 * 30_000L
        e.onProbe(probe(54), at)                      // 54 is not < 54: still armed-off
        at += 30_000
        assertFalse(AlertKind.PULL in kinds(e.onProbe(probe(55), at)))
        at += 30_000
        e.onProbe(probe(53), at)                      // below pull - 1: re-armed
        at += 30_000
        assertTrue(AlertKind.PULL in kinds(e.onProbe(probe(55), at)))
    }

    @Test fun pull_uses_the_rounded_pull_temp_with_a_hot_oven() {
        val e = engine(plan.copy(ovenC = 180.0))
        e.onProbe(probe(30), t0)
        val pullInt = Units.jsRound(e.state.plan.pullC!!).toInt()
        assertTrue(pullInt < 55)
        assertTrue(e.state.plan.riseC > 0.5)
        assertFalse(AlertKind.PULL in kinds(e.onProbe(probe(pullInt - 1), t0 + 1000)))
        val hit = e.onProbe(probe(pullInt), t0 + 2000).single { it.kind == AlertKind.PULL }
        assertTrue(hit.riseC!! > 0.5)
    }

    @Test fun disabled_alert_kind_raises_no_event() {
        val e = engine(a = AlertSettings(enabled = AlertKind.entries.toSet() - AlertKind.PULL))
        val ev = ramp(e, 10, 56)
        assertFalse(AlertKind.PULL in kinds(ev))
    }

    // ---- FIVE_MINUTES ----

    @Test fun five_minutes_fires_once_at_300s_and_rearms_above_480s() {
        val e = engine()
        val ev = ramp(e, 10, 44)           // 11 degrees left = 330 s
        assertFalse(AlertKind.FIVE_MINUTES in kinds(ev))
        val at = t0 + 36 * 30_000L
        assertTrue(AlertKind.FIVE_MINUTES in kinds(e.onProbe(probe(46), at)))   // 9 degrees = 270 s
        assertFalse(AlertKind.FIVE_MINUTES in kinds(e.onProbe(probe(47), at + 30_000)))
        // a higher goal puts the ETA at 900 s: re-armed; going back to 55 fires it again
        e.setPlan(plan.copy(goalC = 75.0), at + 31_000)
        assertTrue(e.remainingSec(at + 31_000)!! > 480)
        val again = e.setPlan(plan, at + 32_000)
        assertTrue(AlertKind.FIVE_MINUTES in kinds(again))
        assertFalse(AlertKind.FIVE_MINUTES.loops)
    }

    // ---- SIGNAL_LOST ----

    @Test fun signal_lost_fires_once_and_recovers() {
        val e = engine()
        e.onProbe(probe(10), t0)
        val lost = e.onProbe(probe(0, status = 4 or 8), t0 + 1000)
        assertEquals(listOf(AlertKind.SIGNAL_LOST), kinds(lost))
        assertTrue(kinds(e.onProbe(probe(0, status = 4 or 8), t0 + 2000)).isEmpty())
        val back = e.onProbe(probe(21), t0 + 3000)
        assertEquals(listOf(AlertEvent(AlertKind.SIGNAL_LOST, cleared = true)), back)
        assertTrue(AlertKind.SIGNAL_LOST.loops)
        // and it can fire again
        assertEquals(listOf(AlertKind.SIGNAL_LOST), kinds(e.onProbe(probe(0, status = 4 or 8), t0 + 4000)))
    }

    // ---- CONNECTION_LOST ----

    @Test fun connection_lost_after_90s_of_silence_and_recovers() {
        val e = engine()
        e.onProbe(probe(10), t0)
        assertTrue(e.tick(t0 + 89_000, t0, LinkState.CONNECTED).isEmpty())
        val lost = e.tick(t0 + 91_000, t0, LinkState.CONNECTED)
        assertEquals(listOf(AlertKind.CONNECTION_LOST), kinds(lost))
        assertTrue(e.tick(t0 + 95_000, t0, LinkState.CONNECTED).isEmpty())   // once
        val back = e.tick(t0 + 96_000, t0 + 95_500, LinkState.CONNECTED)
        assertEquals(listOf(AlertEvent(AlertKind.CONNECTION_LOST, cleared = true)), back)
        assertTrue(AlertKind.CONNECTION_LOST.loops)
    }

    @Test fun connection_lost_when_the_link_is_reconnecting() {
        val e = engine()
        e.onProbe(probe(10), t0)
        assertEquals(listOf(AlertKind.CONNECTION_LOST), kinds(e.tick(t0 + 5_000, t0, LinkState.RECONNECTING)))
        val back = e.tick(t0 + 8_000, t0 + 7_000, LinkState.CONNECTED)
        assertTrue(back.single().cleared)
    }

    @Test fun connection_lost_while_waiting_for_bluetooth_and_recovers() {
        val e = engine()
        e.onProbe(probe(10), t0)
        assertEquals(listOf(AlertKind.CONNECTION_LOST), kinds(e.tick(t0 + 5_000, t0, LinkState.WAITING_FOR_BLUETOOTH)))
        assertTrue(e.tick(t0 + 6_000, t0, LinkState.WAITING_FOR_BLUETOOTH).isEmpty())   // once, stays raised
        val back = e.tick(t0 + 8_000, t0 + 7_000, LinkState.CONNECTED)
        assertTrue(back.single().cleared)
    }

    @Test fun silence_is_not_checked_when_never_connected() {
        val e = engine()
        assertTrue(e.tick(t0 + 500_000, null, LinkState.DISCONNECTED).isEmpty())
        assertTrue(e.tick(t0 + 500_000, null, LinkState.CONNECTING).isEmpty())
    }

    // ---- LOW_BATTERY ----

    @Test fun low_battery_from_probe_bit_fires_once() {
        val e = engine()
        assertEquals(listOf(AlertKind.LOW_BATTERY), kinds(e.onProbe(probe(20, status = 4 or 1), t0)))
        assertTrue(kinds(e.onProbe(probe(21, status = 4 or 1), t0 + 1000)).isEmpty())
        assertFalse(AlertKind.LOW_BATTERY.loops)
    }

    @Test fun low_battery_from_probe_level_zero() {
        val e = engine()
        // raw 0x40 + 122 = 186 < 212 -> level 0
        assertEquals(listOf(AlertKind.LOW_BATTERY), kinds(e.onProbe(probe(20, batt = 0x40), t0)))
    }

    @Test fun low_battery_from_base_level_zero() {
        val e = engine()
        assertEquals(listOf(AlertKind.LOW_BATTERY), kinds(e.onBase(base(batt = 0x10), t0)))
        assertTrue(kinds(e.onBase(base(batt = 0x10), t0 + 1)).isEmpty())
        assertTrue(kinds(e.onBase(base(), t0 + 2)).isEmpty())
    }

    // ---- DEVICE_ALARM ----

    @Test fun device_alarm_fires_on_the_captured_hardware_frames() {
        // Captured 2026-12-22: timer started from the app, then the base beeps (status bit 6 = sounding).
        fun hex(s: String) = Frames.parseFrame(s.split(" ").map { it.toInt(16).toByte() }.toByteArray()) as InFrame.Base
        val quiet = hex("CC DD 0A 0F 00 0A A9 0A 01 BC")
        val sounding = hex("CC DD 0A 0F 00 09 A9 4A 01 FF")
        assertTrue(!quiet.alarm); assertTrue(sounding.alarm)
        val e = engine()
        assertTrue(kinds(e.onBase(quiet, t0)).isEmpty())
        assertEquals(listOf(AlertKind.DEVICE_ALARM), kinds(e.onBase(sounding, t0 + 1000)))
    }

    @Test fun device_alarm_fires_on_rising_edge_and_rearms_when_cleared() {
        val e = engine()
        assertTrue(kinds(e.onBase(base(), t0)).isEmpty())
        assertEquals(listOf(AlertKind.DEVICE_ALARM), kinds(e.onBase(base(alarm = true), t0 + 1000)))
        assertTrue(kinds(e.onBase(base(alarm = true), t0 + 2000)).isEmpty())
        e.onBase(base(), t0 + 3000)
        assertEquals(listOf(AlertKind.DEVICE_ALARM), kinds(e.onBase(base(alarm = true), t0 + 4000)))
        assertTrue(AlertKind.DEVICE_ALARM.loops)
    }

    @Test fun device_alarm_waits_while_another_looping_alarm_is_active() {
        val e = engine()
        assertTrue(kinds(e.onBase(base(alarm = true), t0, otherLoopingAlarm = true)).isEmpty())
        assertEquals(listOf(AlertKind.DEVICE_ALARM), kinds(e.onBase(base(alarm = true), t0 + 1000)))
    }

    // ---- pull, rest, done, undo ----

    private fun pulledAt(e: CookEngine, temp: Int = 55): Long {
        ramp(e, 10, temp)
        val at = t0 + (temp - 10) * 30_000L + 1000
        e.markPulled(at)
        return at
    }

    @Test fun mark_pulled_enters_rest_and_records_the_pull() {
        val e = engine(plan.copy(ovenC = 180.0))
        val at = pulledAt(e, 50)
        assertEquals(Phase.RESTING, e.state.phase)
        val pull = e.state.pull!!
        assertEquals(50.0, pull.c, 0.0)
        assertEquals(e.state.plan.k!! * (180.0 - 50.0), pull.rise, 1e-9)
        assertNull(e.state.result)
        assertTrue(at > 0)
    }

    @Test fun mark_pulled_without_samples_does_nothing() {
        val e = engine()
        e.markPulled(t0)
        assertEquals(Phase.COOKING, e.state.phase)
        assertNull(e.state.pull)
    }

    @Test fun rest_peak_then_done_with_calibration_update() {
        val e = engine(plan.copy(ovenC = 180.0))
        var at = pulledAt(e, 50)
        val pull = e.state.pull!!
        val tPull = pull.t
        // temperature rises 3 degrees over the rest, peaks, then falls
        val temps = listOf(51, 52, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 53, 52)
        var all = emptyList<AlertEvent>()
        for ((i, c) in temps.withIndex()) {
            at += 30_000
            all = all + e.onProbe(probe(c), at)
            if (e.state.phase == Phase.DONE) break
            assertTrue("never finished", i < temps.size - 1)
        }
        assertEquals(Phase.DONE, e.state.phase)
        val res = e.state.result!!
        assertEquals(53.0, res.peakC, 0.0)
        assertEquals(3.0, res.riseC, 1e-9)
        assertEquals(pull.rise, res.predicted, 1e-9)
        assertTrue(AlertKind.REST_PEAK in kinds(all))
        assertFalse(AlertKind.REST_PEAK.loops)
        val calib = e.state.calibration!!
        assertEquals(Shape.ROUND, calib.shape)
        assertEquals(1.0, calib.previous, 0.0)
        assertEquals(CarryOver.updateCalib(1.0, pull.rise, 3.0), calib.updated, 1e-12)
        assertTrue(e.state.samples.last().t - tPull >= 300)
    }

    @Test fun rest_does_not_finish_before_300s_even_if_peaked() {
        val e = engine(plan.copy(ovenC = 180.0))
        var at = pulledAt(e, 50)
        at += 30_000; e.onProbe(probe(52), at)
        at += 30_000; e.onProbe(probe(51), at)     // below peak - 1: peaked, but only 60 s since pull
        assertEquals(Phase.RESTING, e.state.phase)
        assertTrue(e.state.rest!!.peaked)
    }

    @Test fun no_calibration_update_when_nothing_was_predicted() {
        val e = engine()   // no oven: rise 0
        var at = pulledAt(e, 55)
        e.onProbe(probe(55), at + 1000)
        for (i in 1..12) { at += 30_000; e.onProbe(probe(if (i < 3) 56 else 54), at) }
        assertEquals(Phase.DONE, e.state.phase)
        assertNull(e.state.calibration)
    }

    @Test fun undo_pull_returns_to_cooking_without_refiring_pull_and_restores_calibration() {
        val e = engine(plan.copy(ovenC = 180.0))
        var at = pulledAt(e, 50)
        for (c in listOf(51, 52, 53)) { at += 30_000; e.onProbe(probe(c), at) }
        for (i in 1..14) { at += 30_000; e.onProbe(probe(53), at); if (e.state.phase == Phase.DONE) break }
        at += 30_000; e.onProbe(probe(52), at)
        assertEquals(Phase.DONE, e.state.phase)
        assertNotNull(e.state.calibration)
        val ev = e.undoPull(at + 1000)
        assertEquals(Phase.COOKING, e.state.phase)
        assertNull(e.state.pull); assertNull(e.state.result); assertNull(e.state.calibration)
        assertEquals(1.0, e.currentPlan.calib ?: 1.0, 0.0)
        assertTrue(ev.none { it.kind == AlertKind.PULL && !it.cleared })
        // core is above the pull temp, but the pull alert stays quiet
        assertFalse(AlertKind.PULL in kinds(e.onProbe(probe(60), at + 31_000)))
    }

    @Test fun undo_pull_while_resting_clears_the_pull() {
        val e = engine()
        pulledAt(e, 40)
        e.undoPull(t0 + 10_000_000)
        assertEquals(Phase.COOKING, e.state.phase)
        assertNull(e.state.pull)
    }

    @Test fun undo_pull_in_cooking_is_a_noop() {
        val e = engine()
        ramp(e, 10, 12)
        e.undoPull(t0 + 100_000)
        assertEquals(Phase.COOKING, e.state.phase)
    }

    // ---- setpoint ----

    @Test fun setpoint_is_confirmed_by_the_echo() {
        val e = engine()
        e.onProbe(probe(20), t0)
        e.sendSetpoint(60, t0 + 100)
        assertEquals(SetpointState.SENT, e.state.pendingSetpoint!!.state)
        e.onProbe(probe(20, target = 75), t0 + 1000)
        assertEquals(SetpointState.SENT, e.state.pendingSetpoint!!.state)
        e.onProbe(probe(20, target = 60), t0 + 2000)
        assertEquals(SetpointState.CONFIRMED, e.state.pendingSetpoint!!.state)
    }

    @Test fun setpoint_without_echo_goes_silent_after_6s() {
        val e = engine()
        e.onProbe(probe(20), t0)
        e.sendSetpoint(60, t0)
        e.tick(t0 + 5_999, t0, LinkState.CONNECTED)
        assertEquals(SetpointState.SENT, e.state.pendingSetpoint!!.state)
        e.tick(t0 + 6_000, t0, LinkState.CONNECTED)
        assertEquals(SetpointState.SILENT, e.state.pendingSetpoint!!.state)
        // a late echo still confirms
        e.onProbe(probe(20, target = 60), t0 + 8_000)
        assertEquals(SetpointState.CONFIRMED, e.state.pendingSetpoint!!.state)
    }

    @Test fun setpoint_value_is_clamped() {
        val e = engine()
        assertEquals(120, e.sendSetpoint(300, t0).value)
        assertEquals(1, e.sendSetpoint(-5, t0).value)
    }

    @Test fun auto_send_proposes_the_rounded_pull_temp_when_it_differs_and_nothing_is_pending() {
        val e = engine(plan.copy(ovenC = 180.0, autoSend = true))
        e.onProbe(probe(20, target = 75), t0)
        val want = Units.jsRound(e.state.plan.pullC!!).toInt()
        assertEquals(want, e.autoSendValue(t0))
        e.sendSetpoint(want, t0)
        assertNull(e.autoSendValue(t0 + 1000))
        assertEquals(want, e.autoSendValue(t0 + 6_000))   // pending older than 5 s and still unechoed
        e.onProbe(probe(20, target = want), t0 + 7_000)
        assertNull(e.autoSendValue(t0 + 20_000))
    }

    // ---- reliability: loss only sounds for a cook in progress ----

    @Test fun losing_the_base_with_nothing_cooking_does_not_sound() {
        val e = engine()
        e.onProbe(probe(20), t0)   // room temperature, not risen: idle
        assertTrue(e.tick(t0 + 91_000, t0, LinkState.CONNECTED).isEmpty())
        assertTrue(e.tick(t0 + 5_000, t0, LinkState.RECONNECTING).isEmpty())
        assertTrue(kinds(e.onProbe(probe(0, status = 4 or 8), t0 + 100_000)).isEmpty())
    }

    @Test fun losing_the_base_after_a_finished_cook_does_not_sound() {
        val e = engine()
        for (c in 20..60) e.onProbe(probe(c), t0 + (c - 20) * 30_000L)
        e.markPulled(t0 + 2_000_000)
        // rest until it peaks and finishes
        var t = t0 + 2_000_000
        for (c in listOf(62, 63, 63, 63, 62, 62, 62, 62, 62, 62, 62, 62)) { t += 40_000; e.onProbe(probe(c), t) }
        assertEquals(Phase.DONE, e.state.phase)
        assertTrue(e.tick(t + 200_000, t, LinkState.CONNECTED).isEmpty())
        assertTrue(e.tick(t + 5_000, t, LinkState.RECONNECTING).isEmpty())
    }

    @Test fun cold_meat_early_in_a_cook_counts_as_in_progress() {
        val e = engine()
        e.onProbe(probe(5), t0)
        assertEquals(listOf(AlertKind.CONNECTION_LOST), kinds(e.tick(t0 + 91_000, t0, LinkState.CONNECTED)))
    }

    @Test fun an_unreachable_thermometer_during_a_cook_is_a_lost_contact() {
        val e = engine()
        e.onProbe(probe(5), t0)
        assertEquals(listOf(AlertKind.CONNECTION_LOST), kinds(e.tick(t0 + 61_000, null, LinkState.CONNECTING, unreachable = true)))
    }

    // ---- a no-signal frame never feeds the pull check ----

    @Test fun a_no_signal_frame_with_a_high_temperature_does_not_raise_pull() {
        val e = engine()
        for (c in 10..30) e.onProbe(probe(c), t0 + (c - 10) * 30_000L)
        val t = t0 + 700_000
        assertTrue(kinds(e.onProbe(probe(80, status = 4 or 8), t)).none { it == AlertKind.PULL })
        assertTrue(kinds(e.tick(t + 1000, t, LinkState.CONNECTED)).none { it == AlertKind.PULL })
        assertTrue(kinds(e.setPlan(plan.copy(goalC = 60.0), t + 2000)).none { it == AlertKind.PULL })
    }

    // ---- PULL no longer applies ----

    @Test fun pull_is_cleared_when_the_goal_is_raised_above_the_core() {
        val e = engine()
        for (c in 10..54) e.onProbe(probe(c), t0 + (c - 10) * 30_000L)
        val up = e.onProbe(probe(55), t0 + 45 * 30_000L)
        assertEquals(listOf(AlertKind.PULL), kinds(up))
        val ev = e.setPlan(plan.copy(goalC = 70.0), t0 + 46 * 30_000L)
        assertTrue(ev.any { it.kind == AlertKind.PULL && it.cleared })
    }

    // ---- device alarm ----

    @Test fun the_device_alarm_is_cleared_when_the_base_stops_and_can_be_acknowledged() {
        val e = engine()
        assertEquals(listOf(AlertKind.DEVICE_ALARM), kinds(e.onBase(base(alarm = true), t0)))
        assertTrue(e.onBase(base(alarm = false), t0 + 1000).any { it.kind == AlertKind.DEVICE_ALARM && it.cleared })
        // suppressed while another looping alarm sounds, then acknowledged: it must not start afterwards
        e.onBase(base(alarm = true), t0 + 2000, otherLoopingAlarm = true)
        e.acknowledgeDeviceAlarm()
        assertTrue(kinds(e.onBase(base(alarm = true), t0 + 3000)).isEmpty())
    }

    // ---- clock ----

    @Test fun a_clock_that_goes_backwards_does_not_reorder_readings() {
        val e = engine()
        e.onProbe(probe(20), t0)
        e.onProbe(probe(22), t0 + 60_000)
        e.onProbe(probe(24), t0 + 30_000)   // the clock jumped back
        val ts = e.state.samples.map { it.t }
        assertEquals(ts.sorted(), ts)
        assertTrue(ts.all { it >= 0.0 })
    }

    // ---- learning the carry-over ----

    private fun restedCook(gapAfterPullSec: Int): CookEngine {
        val e = CookEngine(CookPlan(ovenC = 180.0, goalC = 55.0, shape = Shape.ROUND, weightKg = 1.2, rest = RestMethod.UNCOVERED))
        for (c in 20..50) e.onProbe(probe(c), t0 + (c - 20) * 30_000L)
        val pullAt = t0 + 31 * 30_000L
        e.markPulled(pullAt)
        var t = pullAt
        t += gapAfterPullSec * 1000L
        for (c in listOf(52, 54, 55, 55, 55, 54, 54, 54, 54, 54, 54, 54, 54, 54)) { t += 40_000; e.onProbe(probe(c), t) }
        return e
    }

    @Test fun a_clean_rest_teaches_the_carry_over() {
        val e = restedCook(gapAfterPullSec = 10)
        assertEquals(Phase.DONE, e.state.phase)
        assertNotNull(e.state.calibration)
    }

    @Test fun a_rest_with_a_reading_gap_over_three_minutes_teaches_nothing() {
        val e = restedCook(gapAfterPullSec = 250)
        assertEquals(Phase.DONE, e.state.phase)
        assertNull(e.state.calibration)
    }

    // ---- take-out alarm re-arming, rearm after a session, probe quiet ----

    @Test fun pull_rearms_when_the_goal_is_raised_by_one_after_the_alarm() {
        val e = engine()
        var at = t0 + 46 * 30_000L
        assertTrue(AlertKind.PULL in kinds(ramp(e, 10, 55)))
        val ev = e.setPlan(plan.copy(goalC = 56.0), at)
        assertTrue("the sounding alarm goes", ev.any { it.kind == AlertKind.PULL && it.cleared })
        at += 30_000
        assertTrue(AlertKind.PULL in kinds(e.onProbe(probe(56), at)))
    }

    @Test fun a_plan_change_that_keeps_the_take_out_at_or_below_the_reading_never_resounds() {
        val e = engine()
        var at = t0 + 46 * 30_000L
        ramp(e, 10, 55)
        assertFalse(AlertKind.PULL in kinds(e.setPlan(plan.copy(goalC = 54.0), at)))
        at += 30_000
        assertFalse(AlertKind.PULL in kinds(e.onProbe(probe(55), at)))
        at += 30_000
        assertFalse(AlertKind.PULL in kinds(e.setPlan(plan.copy(goalC = 55.0), at)))
        at += 30_000
        assertFalse(AlertKind.PULL in kinds(e.onProbe(probe(54), at)))     // jitter of 1 degree
        at += 30_000
        assertFalse(AlertKind.PULL in kinds(e.onProbe(probe(55), at)))
    }

    @Test fun removing_the_goal_clears_a_sounding_pull() {
        val e = engine()
        ramp(e, 10, 55)
        val ev = e.setPlan(plan.copy(goalC = null), t0 + 46 * 30_000L)
        assertTrue(ev.any { it.kind == AlertKind.PULL && it.cleared })
    }

    @Test fun undo_pull_below_the_take_out_temperature_arms_the_alarm_again() {
        val e = engine()
        var at = t0 + 46 * 30_000L
        ramp(e, 10, 55)
        e.markPulled(at)
        e.setPlan(plan.copy(goalC = 60.0), at)
        e.undoPull(at + 1000)
        at += 30_000
        assertTrue(AlertKind.PULL in kinds(e.onProbe(probe(60), at)))
    }

    @Test fun rearm_resets_only_the_flags_of_the_alarms_that_were_unacknowledged() {
        val e = engine()
        var at = t0 + 46 * 30_000L
        ramp(e, 10, 55)
        e.rearm(setOf(AlertKind.PULL))
        at += 30_000
        assertTrue(AlertKind.PULL in kinds(e.onProbe(probe(55), at)))
        // an acknowledged one keeps its flag
        at += 30_000
        assertFalse(AlertKind.PULL in kinds(e.onProbe(probe(56), at)))
        e.rearm(setOf(AlertKind.CONNECTION_LOST))
        at += 30_000
        assertFalse(AlertKind.PULL in kinds(e.onProbe(probe(56), at)))
    }

    @Test fun a_quiet_probe_counts_as_signal_lost_and_clears_when_it_talks_again() {
        val e = engine()
        ramp(e, 10, 14)                       // cold meat in: a cook in progress
        val at = t0 + 10 * 30_000L
        assertTrue(AlertKind.SIGNAL_LOST in kinds(e.tick(at, at, LinkState.CONNECTED, probeQuiet = true)))
        val back = e.tick(at + 1000, at, LinkState.CONNECTED, probeQuiet = false)
        assertTrue(back.any { it.kind == AlertKind.SIGNAL_LOST && it.cleared })
    }

    // ---- nothing sounds from an old reading before the thermometer is heard on this connection ----

    @Test fun an_old_reading_sounds_no_take_out_alarm_before_a_probe_frame_of_the_new_connection() {
        val e = engine()
        ramp(e, 10, 56)                        // the take-out alarm sounded and was not acknowledged
        e.rearm(setOf(AlertKind.PULL)); e.newConnection()
        val at = t0 + 60 * 30_000L
        assertFalse(AlertKind.PULL in kinds(e.tick(at, at, LinkState.CONNECTED)))
        assertFalse(AlertKind.PULL in kinds(e.setPlan(plan.copy(goalC = 50.0), at)))   // a plan edit while disconnected
        assertTrue(AlertKind.PULL in kinds(e.onProbe(probe(56), at + 1000)))           // the first frame brings it back
    }

    @Test fun an_old_no_signal_reading_does_not_raise_signal_lost_before_a_probe_frame_but_a_quiet_probe_does() {
        val e = engine()
        ramp(e, 10, 14)
        val at = t0 + 10 * 30_000L
        assertTrue(AlertKind.SIGNAL_LOST in kinds(e.onProbe(probe(0, status = 4 or 8), at)))
        e.rearm(setOf(AlertKind.SIGNAL_LOST)); e.newConnection()
        assertFalse(AlertKind.SIGNAL_LOST in kinds(e.tick(at + 1000, at + 1000, LinkState.CONNECTED)))
        assertTrue(AlertKind.SIGNAL_LOST in kinds(e.tick(at + 2000, at + 2000, LinkState.CONNECTED, probeQuiet = true)))
    }

    @Test fun five_minutes_waits_for_a_probe_frame_of_the_new_connection() {
        val e = engine()
        assertTrue(AlertKind.FIVE_MINUTES in kinds(ramp(e, 10, 50)))
        e.rearm(setOf(AlertKind.FIVE_MINUTES)); e.newConnection()
        val at = t0 + 41 * 30_000L
        assertFalse(AlertKind.FIVE_MINUTES in kinds(e.tick(at, at, LinkState.CONNECTED)))
    }

    // ---- joining a cook onto the older cook ----

    /** An old cook that was 40 minutes ago at [last] degrees, then a new engine whose first reading is at [gapSec] after it. */
    private fun oldSamples(vararg c: Int) = c.mapIndexed { i, v -> Sample(i * 30.0, v.toDouble()) }

    @Test fun joining_puts_the_old_readings_first_and_raises_no_alarm_the_user_already_stopped() {
        val e = engine()
        val gap = 3600.0
        // the new cook: readings up to the take-out temperature, so the take-out alarm sounded (and was stopped by the user)
        var at = t0
        val fired = ArrayList<AlertEvent>()
        for (c in 40..56) { fired += e.onProbe(probe(c), at); at += 30_000 }
        assertTrue(AlertKind.PULL in kinds(fired))
        val events = e.join(t0 - (gap * 1000).toLong(), oldSamples(10, 20, 30), gap, at)
        assertEquals(listOf(10.0, 20.0, 30.0), e.state.samples.take(3).map { it.c })
        assertEquals(gap, e.state.samples[3].t, 0.0)
        assertEquals(t0 - 3_600_000L, e.state.startMs)
        assertEquals(56, e.state.probe!!.tempC)
        assertTrue("nothing is replayed: $events", events.isEmpty())
    }

    @Test fun joining_keeps_a_take_out_pressed_meanwhile_with_its_own_time_and_temperature() {
        val e = engine()
        var at = t0
        for (c in 40..50) { e.onProbe(probe(c), at); at += 30_000 }
        e.markPulled(at)
        val pulled = e.state.pull!!
        e.join(t0 - 3_600_000L, oldSamples(10, 20, 30), 3600.0, at)
        assertEquals(Phase.RESTING, e.state.phase)
        assertEquals(50.0, e.state.pull!!.c, 0.0)
        assertEquals(pulled.t + 3600.0, e.state.pull!!.t, 0.0)
    }

    @Test fun a_take_out_pressed_before_joining_still_refuses_learning_across_a_gap_over_180_s() {
        val e = engine(plan.copy(ovenC = 180.0))
        var at = t0
        for (c in 40..50) { e.onProbe(probe(c), at); at += 30_000 }
        e.markPulled(at)
        e.join(t0 - 7_200_000L, oldSamples(10, 20, 30), 7200.0, at)
        for (c in listOf(51, 52, 53)) { at += 30_000; e.onProbe(probe(c), at) }
        at += 200_000; e.onProbe(probe(54), at)           // a gap over 180 s inside the rest
        repeat(12) { at += 30_000; e.onProbe(probe(53), at) }
        assertEquals(Phase.DONE, e.state.phase)
        assertNull("a gap refuses learning", e.state.calibration)
    }

    @Test fun a_restored_rest_does_not_turn_done_silently() {
        val e = engine(plan.copy(ovenC = 180.0))
        val rest = listOf(50, 54, 55, 56, 56, 56, 55, 55, 54, 54, 54, 54, 54, 54, 54, 54, 54, 54, 54, 54, 54)
            .mapIndexed { i, c -> Sample(i * 30.0, c.toDouble()) }
        e.restore(t0, rest, Phase.RESTING, PullInfo(0.0, 50.0, 6.0), null, t0 + 3_000_000L)
        assertEquals(Phase.RESTING, e.state.phase)
        val ev = e.onProbe(probe(54), t0 + 3_000_000L)
        assertEquals(Phase.DONE, e.state.phase)
        assertTrue("the end of the rest is announced", AlertKind.REST_PEAK in kinds(ev))
    }

    @Test fun a_first_no_signal_frame_after_a_reconnect_cannot_sound_take_out_or_five_minutes_from_the_old_reading() {
        val e = engine()
        ramp(e, 10, 50)                                         // 5 minutes notice has sounded; take-out not yet
        e.rearm(setOf(AlertKind.FIVE_MINUTES)); e.newConnection()
        val at = t0 + 41 * 30_000L
        val ev = e.onProbe(probe(0, status = 4 or 8), at) + e.tick(at + 1000, at, LinkState.CONNECTED)
        assertFalse(AlertKind.FIVE_MINUTES in kinds(ev)); assertFalse(AlertKind.PULL in kinds(ev))
        val e2 = engine()
        ramp(e2, 10, 56); e2.rearm(setOf(AlertKind.PULL)); e2.newConnection()
        val ev2 = e2.onProbe(probe(0, status = 4 or 8), at) + e2.tick(at + 1000, at, LinkState.CONNECTED)
        assertFalse(AlertKind.PULL in kinds(ev2))
    }

    @Test fun a_stopped_signal_lost_does_not_sound_again_only_because_of_a_reconnect() {
        val e = engine()
        ramp(e, 10, 14)
        val at = t0 + 10 * 30_000L
        assertTrue(AlertKind.SIGNAL_LOST in kinds(e.onProbe(probe(0, status = 4 or 8), at)))   // the user stops it; the flag stays
        e.newConnection()
        e.tick(at + 1000, at + 1000, LinkState.CONNECTED)
        assertFalse(AlertKind.SIGNAL_LOST in kinds(e.onProbe(probe(0, status = 4 or 8), at + 2000)))
    }

    @Test fun raising_or_removing_the_goal_while_no_reading_is_current_stops_a_sounding_take_out_alarm() {
        val e = engine()
        ramp(e, 10, 56)
        e.newConnection()                                       // the link dropped: no current reading
        val raised = e.setPlan(plan.copy(goalC = 70.0), t0 + 60 * 30_000L)
        assertTrue(raised.any { it.kind == AlertKind.PULL && it.cleared })
        val e2 = engine()
        ramp(e2, 10, 56); e2.newConnection()
        assertTrue(e2.setPlan(plan.copy(goalC = null), t0 + 60 * 30_000L).any { it.kind == AlertKind.PULL && it.cleared })
    }

    @Test fun joining_with_no_new_reading_puts_the_old_cook_back() {
        val e = engine()
        e.join(t0 - 3_600_000L, oldSamples(10, 20, 30), 0.0, t0)
        assertEquals(listOf(10.0, 20.0, 30.0), e.state.samples.map { it.c })
        assertEquals(Phase.COOKING, e.state.phase)
    }

    @Test fun the_cook_counts_as_in_progress_while_the_saved_cook_does() {
        val e = engine()
        e.onProbe(probe(45), t0)                // one warm reading is not a cook in progress
        assertFalse(e.inProgress())
        e.alsoInProgress = true
        assertTrue(e.inProgress())
    }

    @Test fun a_sharp_fall_is_found_only_inside_ten_minutes() {
        fun s(vararg p: Pair<Int, Int>) = p.map { Sample(it.first.toDouble(), it.second.toDouble()) }
        assertTrue(ContactPolicy.sharpFall(s(0 to 70, 300 to 69, 500 to 58)))
        assertFalse(ContactPolicy.sharpFall(s(0 to 70, 900 to 64, 1800 to 58)))
        assertFalse(ContactPolicy.sharpFall(emptyList()))
    }
}
