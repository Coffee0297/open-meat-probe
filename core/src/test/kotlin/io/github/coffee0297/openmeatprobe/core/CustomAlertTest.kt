package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun probe(temp: Int, status: Int = 4): InFrame.Probe =
    Frames.parseFrame(Frames.withChecksum(byteArrayOf(
        0xcc.toByte(), 0xdd.toByte(), 0x0a, 1, (temp + 50).toByte(), 0x8b.toByte(), 0, (75 + 50).toByte(), status.toByte(),
    ))) as InFrame.Probe

class CustomAlertTest {
    private fun ids(l: List<CustomAlert>) = l.map { it.id }

    @Test fun rises_fires_once_without_repeat() {
        val ev = CustomAlertEvaluator()
        val a = listOf(CustomAlert(1, CustomTrigger.RISES_TO, 50.0))
        assertTrue(ev.evaluate(a, 20.0, 0.0).isEmpty())   // first sight: start state
        assertTrue(ev.evaluate(a, 49.0, 10.0).isEmpty())
        assertEquals(listOf(1L), ids(ev.evaluate(a, 50.0, 20.0)))
        assertTrue(ev.evaluate(a, 51.0, 30.0).isEmpty())
        assertTrue(ev.evaluate(a, 40.0, 40.0).isEmpty())
        assertTrue(ev.evaluate(a, 52.0, 50.0).isEmpty())  // no repeat: spent
    }

    @Test fun rises_with_repeat_rearms_after_dropping_more_than_one_degree() {
        val ev = CustomAlertEvaluator()
        val a = listOf(CustomAlert(1, CustomTrigger.RISES_TO, 50.0, repeat = true))
        ev.evaluate(a, 20.0, 0.0)
        assertEquals(1, ev.evaluate(a, 50.0, 10.0).size)
        assertTrue(ev.evaluate(a, 49.5, 20.0).isEmpty())  // within 1 degree: still disarmed
        assertTrue(ev.evaluate(a, 50.0, 30.0).isEmpty())
        assertTrue(ev.evaluate(a, 48.0, 40.0).isEmpty())
        assertEquals(1, ev.evaluate(a, 50.0, 50.0).size)
    }

    @Test fun falls_needs_to_have_been_above_first() {
        val ev = CustomAlertEvaluator()
        val a = listOf(CustomAlert(2, CustomTrigger.FALLS_TO, 60.0))
        ev.evaluate(a, 5.0, 0.0)
        assertTrue(ev.evaluate(a, 5.0, 10.0).isEmpty())   // a cold start is not a "fall"
        assertTrue(ev.evaluate(a, 61.0, 20.0).isEmpty())
        assertTrue(ev.evaluate(a, 62.0, 30.0).isEmpty())
        assertEquals(1, ev.evaluate(a, 60.0, 40.0).size)
        assertTrue(ev.evaluate(a, 59.0, 50.0).isEmpty())
    }

    @Test fun elapsed_after_fires_once_and_with_repeat_every_period() {
        val ev = CustomAlertEvaluator()
        val once = listOf(CustomAlert(3, CustomTrigger.AFTER_MINUTES, 10.0))
        ev.evaluate(once, null, null)
        assertTrue(ev.evaluate(once, 20.0, 599.0).isEmpty())
        assertEquals(1, ev.evaluate(once, 20.0, 600.0).size)
        assertTrue(ev.evaluate(once, 20.0, 1300.0).isEmpty())
        val rep = CustomAlertEvaluator()
        val every = listOf(CustomAlert(4, CustomTrigger.EVERY_MINUTES, 5.0))
        rep.evaluate(every, null, null)
        assertTrue(rep.evaluate(every, 20.0, 299.0).isEmpty())
        assertEquals(1, rep.evaluate(every, 20.0, 300.0).size)
        assertTrue(rep.evaluate(every, 20.0, 599.0).isEmpty())
        assertEquals(1, rep.evaluate(every, 20.0, 600.0).size)
        val afterRep = CustomAlertEvaluator()
        val l = listOf(CustomAlert(5, CustomTrigger.AFTER_MINUTES, 1.0, repeat = true))
        afterRep.evaluate(l, null, null)
        assertEquals(1, afterRep.evaluate(l, 20.0, 60.0).size)
        assertEquals(1, afterRep.evaluate(l, 20.0, 120.0).size)
    }

    @Test fun a_condition_already_true_when_the_alert_is_first_seen_does_not_fire() {
        val ev = CustomAlertEvaluator()
        val a = listOf(CustomAlert(1, CustomTrigger.RISES_TO, 50.0), CustomAlert(2, CustomTrigger.AFTER_MINUTES, 1.0))
        assertTrue(ev.evaluate(a, 70.0, 600.0).isEmpty())
        assertTrue(ev.evaluate(a, 71.0, 700.0).isEmpty())
    }

    @Test fun editing_an_alert_restarts_it_and_deleting_forgets_it() {
        val ev = CustomAlertEvaluator()
        val a = listOf(CustomAlert(1, CustomTrigger.RISES_TO, 50.0))
        ev.evaluate(a, 20.0, 0.0)
        assertEquals(1, ev.evaluate(a, 50.0, 10.0).size)
        val edited = listOf(a[0].copy(value = 60.0))
        assertTrue(ev.evaluate(edited, 50.0, 20.0).isEmpty())
        assertEquals(1, ev.evaluate(edited, 60.0, 30.0).size)
        ev.evaluate(emptyList(), 60.0, 40.0)
    }

    // ---- through the engine ----

    private val t0 = 1_000_000L

    @Test fun engine_raises_custom_alerts_with_their_label_and_respects_the_switch() {
        val e = CookEngine(CookPlan(ovenC = null, goalC = null, shape = Shape.ROUND))   // no goal: the pull path is off
        e.setCustomAlerts(listOf(CustomAlert(1, CustomTrigger.RISES_TO, 30.0, label = "Check the glaze")), t0)
        assertTrue(e.onProbe(probe(20), t0).isEmpty())
        val ev = e.onProbe(probe(30), t0 + 30_000)
        assertEquals(listOf(AlertKind.CUSTOM), ev.map { it.kind })
        assertEquals("Check the glaze", ev[0].label)

        val off = CookEngine(CookPlan(ovenC = null, goalC = null, shape = Shape.ROUND), AlertSettings(AlertKind.entries.toSet() - AlertKind.CUSTOM))
        off.setCustomAlerts(listOf(CustomAlert(1, CustomTrigger.RISES_TO, 30.0)), t0)
        off.onProbe(probe(20), t0)
        assertTrue(off.onProbe(probe(31), t0 + 30_000).isEmpty())
    }

    @Test fun engine_time_alert_fires_from_tick_and_a_restored_cook_does_not_raise_met_alerts() {
        val e = CookEngine(CookPlan(ovenC = null, goalC = null, shape = Shape.ROUND))
        e.setCustomAlerts(listOf(CustomAlert(1, CustomTrigger.AFTER_MINUTES, 10.0, label = "Baste")), t0)
        e.onProbe(probe(20), t0)
        assertTrue(e.tick(t0 + 599_000, t0 + 599_000, LinkState.CONNECTED).isEmpty())
        val ev = e.tick(t0 + 600_000, t0 + 600_000, LinkState.CONNECTED)
        assertEquals("Baste", ev.single().label)

        val r = CookEngine(CookPlan(ovenC = null, goalC = null, shape = Shape.ROUND))
        r.setCustomAlerts(listOf(CustomAlert(1, CustomTrigger.RISES_TO, 40.0), CustomAlert(2, CustomTrigger.AFTER_MINUTES, 5.0)), t0 + 3_600_000)
        r.restore(t0, listOf(Sample(0.0, 20.0), Sample(3600.0, 45.0)), Phase.COOKING, null, null, t0 + 3_600_000)
        assertTrue(r.tick(t0 + 3_700_000, t0 + 3_700_000, LinkState.CONNECTED).isEmpty())
    }

    @Test fun base_control_tracker_confirms_and_times_out() {
        val t = BaseControlTracker()
        fun base(sound: Boolean = false, unitF: Boolean = false, timerOn: Boolean = false, sec: Int = 0) = Frames.parseFrame(Frames.withChecksum(byteArrayOf(
            0xcc.toByte(), 0xdd.toByte(), 0x0a, 0x0f, (sec shr 8).toByte(), sec.toByte(), 0xbb.toByte(),
            ((if (unitF) 1 else 0) + (if (sound) 2 else 0) + (if (timerOn) 8 else 0)).toByte(), 1,
        ))) as InFrame.Base
        t.send(BaseControl.SOUND, 1, 0)
        t.send(BaseControl.TIMER_VALUE, 300, 0)
        t.send(BaseControl.UNIT_F, 1, 0)
        t.onBase(base(sound = false))
        assertEquals(SetpointState.SENT, t.pending[BaseControl.SOUND]!!.state)
        t.onBase(base(sound = true, sec = 300))
        assertEquals(SetpointState.CONFIRMED, t.pending[BaseControl.SOUND]!!.state)
        assertEquals(SetpointState.CONFIRMED, t.pending[BaseControl.TIMER_VALUE]!!.state)
        t.update(6000)
        assertEquals(SetpointState.SILENT, t.pending[BaseControl.UNIT_F]!!.state)
        t.onBase(base(unitF = true))                       // a late echo still confirms
        assertEquals(SetpointState.CONFIRMED, t.pending[BaseControl.UNIT_F]!!.state)
        t.send(BaseControl.TIMER_RUN, 1, 10_000)
        t.onBase(base(timerOn = true, sec = 290))
        assertEquals(SetpointState.CONFIRMED, t.pending[BaseControl.TIMER_RUN]!!.state)
    }
}
