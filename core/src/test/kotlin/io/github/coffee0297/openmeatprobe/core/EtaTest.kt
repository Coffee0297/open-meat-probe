package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToLong

class EtaTest {
    private val bounds = listOf(0.5 to 0.40, 0.7 to 0.30, 0.9 to 0.20)

    @Test fun `ETA on every simulated cook, and the range holds the truth at 3 of 4 checkpoints`() {
        var inRange = 0; var checkpoints = 0
        for ((name, cv) in curves) {
            val tGoal = goalTime(cv.pts, 55.0)
            for ((frac, bound) in bounds) {
                val upto = cut(cv.pts, tGoal * frac)
                val p = Eta.predictEta(upto, 55.0, cv.oven, cv.shape)
                assertEquals("state at $frac for $name", EtaState.OK, p.state)
                val truth = tGoal - upto.last().t
                val err = abs(p.etaSec - truth) / truth
                assertTrue("$name at $frac: eta ${(p.etaSec / 60).roundToLong()} min vs ${(truth / 60).roundToLong()} min (err $err)", err <= bound)
                assertTrue(p.lowSec <= p.etaSec && p.etaSec <= p.highSec)
                checkpoints++; if (p.lowSec <= truth && truth <= p.highSec) inRange++
            }
        }
        assertTrue(checkpoints >= 21)
        assertTrue("$inRange/$checkpoints", inRange.toDouble() / checkpoints >= 0.75)
    }

    @Test fun `ETA survives the wrong shape being chosen`() {
        val cv = curves.getValue("rund_6cm_180"); val tGoal = goalTime(cv.pts, 55.0)
        for ((frac, bound) in listOf(0.7 to 0.30, 0.9 to 0.20)) {
            val upto = cut(cv.pts, tGoal * frac)
            val p = Eta.predictEta(upto, 55.0, cv.oven, Shape.OBLONG)
            val truth = tGoal - upto.last().t
            assertTrue("at $frac: ${p.etaSec} vs $truth", abs(p.etaSec - truth) / truth <= bound)
        }
    }

    @Test fun `ETA works when logging started in the middle of the cook`() {
        for (name in listOf("rund_8cm_120", "aflang_5cm_160_varmluft")) {
            val cv = curves.getValue(name); val tGoal = goalTime(cv.pts, 55.0)
            for ((frac, bound) in listOf(0.7 to 0.40, 0.9 to 0.25)) {
                val upto = cut(cv.pts, tGoal * frac).filter { it.t >= tGoal * 0.35 }
                val p = Eta.predictEta(upto, 55.0, cv.oven, cv.shape)
                assertEquals(EtaState.OK, p.state)
                val truth = tGoal - upto.last().t
                assertTrue("$name at $frac: ${p.etaSec} vs $truth", abs(p.etaSec - truth) / truth <= bound)
            }
        }
    }

    @Test fun `ETA states - too little data, too early, reached, oven cooler than goal, not rising`() {
        val few = listOf(Sample(0.0, 30.0), Sample(20.0, 30.0), Sample(40.0, 30.0))
        assertEquals(EtaState.NEED_DATA, Eta.predictEta(few, 55.0, 180.0, Shape.ROUND).state)
        val early = List(30) { i -> Sample(i * 20.0, 8.0 + if (i > 20) 1 else 0) }
        assertEquals(EtaState.TOO_EARLY, Eta.predictEta(early, 55.0, 180.0, Shape.ROUND).state)
        val cv = curves.getValue("rund_6cm_180"); val all = cut(cv.pts, goalTime(cv.pts, 50.0))
        assertEquals(EtaState.REACHED, Eta.predictEta(all, 40.0, 180.0, Shape.ROUND).state)
        assertEquals(EtaState.OVEN_TOO_COLD, Eta.predictEta(all, 55.0, 50.0, Shape.ROUND).state)
        val flat = List(60) { i -> Sample(i * 20.0, 40.0) }
        assertEquals(EtaState.NOT_RISING, Eta.predictEta(flat, 55.0, 180.0, Shape.ROUND).state)
    }

    @Test fun `without oven temperature the ETA falls back to a straight line`() {
        // 1 C/min, readings rounded like the thermometer (Math.round)
        val lin = List(60) { i -> Sample(i * 20.0, Units.jsRound(30 + i * 20 / 60.0).toDouble()) }
        val p = Eta.predictEta(lin, 60.0, null, Shape.ROUND)
        assertEquals(EtaState.OK, p.state); assertEquals(EtaMethod.LINE, p.method)
        val truth = (60 - lin.last().c) * 60
        assertTrue("eta ${p.etaSec} vs $truth", abs(p.etaSec - truth) / truth < 0.15)
    }

    @Test fun `the forecast curve rises from now and reaches the goal at the predicted time`() {
        val cv = curves.getValue("rund_6cm_180"); val tGoal = goalTime(cv.pts, 55.0); val upto = cut(cv.pts, tGoal * 0.6)
        val p = Eta.predictEta(upto, 55.0, 180.0, Shape.ROUND)
        val now = upto.last()
        val fc = Eta.forecast(p, now, 55.0, 12)
        assertEquals(12, fc.size)
        assertTrue(abs(fc[0].t - now.t) < 1); assertTrue(abs(fc[0].c - now.c) < 0.01)
        assertTrue(abs(fc[11].t - (now.t + p.etaSec)) < 1); assertTrue(abs(fc[11].c - 55) < 0.01)
        for (i in 1 until fc.size) assertTrue(fc[i].c >= fc[i - 1].c - 1e-9)
    }

    @Test fun `heat tables are present and theta is monotone`() {
        assertEquals(3, HeatTables.TPL.size)
        for ((_, tp) in HeatTables.TPL) {
            assertEquals(56, tp.fo.size); assertEquals(56, tp.th.size)
            assertEquals(1.0, Eta.theta(tp, 0.0), 0.0)
            assertTrue(Eta.theta(tp, 0.5) >= Eta.theta(tp, 1.0))
            assertEquals(0.5, Eta.theta(tp, Eta.thetaInv(tp, 0.5)), 1e-9)
        }
        assertEquals(1.2783, HeatTables.TPL.getValue(Shape.FLAT).kt, 0.0)
        assertEquals(2.846, HeatTables.TPL.getValue(Shape.OBLONG).kt, 0.0)
        assertEquals(4.6163, HeatTables.TPL.getValue(Shape.ROUND).kt, 0.0)
    }

    @Test fun `grids and regression`() {
        val g = Eta.geom(300.0, 300000.0, 60)
        assertEquals(60, g.size); assertEquals(300.0, g[0], 1e-9); assertEquals(300000.0, g[59], 1e-6)
        val l = Eta.lin(0.0, 10.0, 11)
        assertEquals(5.0, l[5], 1e-12)
        val r = Eta.regress(doubleArrayOf(0.0, 1.0, 2.0), doubleArrayOf(1.0, 3.0, 5.0))
        assertNotNull(r); assertEquals(2.0, r!!.first, 1e-12); assertEquals(1.0, r.second, 1e-12)
        assertEquals(null, Eta.regress(doubleArrayOf(1.0, 1.0), doubleArrayOf(1.0, 2.0)))
    }
}