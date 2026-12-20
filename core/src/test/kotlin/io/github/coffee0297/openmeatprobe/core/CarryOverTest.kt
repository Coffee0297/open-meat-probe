package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CarryOverTest {
    private fun k(o: CarryInput) = CarryOver.carryOverK(o)!!

    @Test fun `carry-over factor grows with size and differs by shape`() {
        val k1 = k(CarryInput(Shape.ROUND, weightKg = 0.95))
        assertTrue("k=$k1", abs(k1 - 0.0436) < 0.003)
        assertTrue(k(CarryInput(Shape.ROUND, weightKg = 2.5)) > k1)
        assertTrue(k(CarryInput(Shape.OBLONG, weightKg = 0.95)) < k1)
        assertTrue(k(CarryInput(Shape.FLAT, thicknessCm = 3.0)) < k(CarryInput(Shape.OBLONG, weightKg = 0.95)))
        assertTrue(k(CarryInput(Shape.ROUND, weightKg = 0.95, rest = RestMethod.FOIL)) > k1)
        assertNull(CarryOver.carryOverK(CarryInput(Shape.ROUND, weightKg = null)))
    }

    @Test fun `rest factors and calibration scale the factor`() {
        val k0 = k(CarryInput(Shape.ROUND, weightKg = 1.0))
        assertEquals(k0 * 1.3, k(CarryInput(Shape.ROUND, weightKg = 1.0, rest = RestMethod.WRAPPED)), 1e-12)
        assertEquals(k0 * 2.0, k(CarryInput(Shape.ROUND, weightKg = 1.0, calib = 2.0)), 1e-12)
        assertEquals(k0, k(CarryInput(Shape.ROUND, weightKg = 1.0, calib = 0.0)), 1e-12) // JS: calib || 1
    }

    @Test fun `pull temperature lands on the goal after the predicted rise`() {
        val r = CarryOver.pullTemp(55.0, 180.0, 0.045)
        assertTrue("pull ${r.pullC}", abs(r.pullC - 49.11) < 0.05)
        assertTrue(abs(r.riseC - 5.89) < 0.05)
        assertTrue(abs(r.pullC + 0.045 * (180 - r.pullC) - 55) < 1e-9)
        assertEquals(PullResult(55.0, 0.0), CarryOver.pullTemp(55.0, null, 0.045))
        assertEquals(PullResult(55.0, 0.0), CarryOver.pullTemp(55.0, 180.0, null))
    }

    @Test fun `pull temperature is never more than 15 C below the goal`() {
        assertEquals(40.0, CarryOver.pullTemp(55.0, 400.0, 0.5).pullC, 1e-12)
    }

    @Test fun `calibration moves halfway toward what was measured and stays bounded`() {
        assertEquals(0.75, CarryOver.updateCalib(1.0, 6.0, 3.0), 1e-9)
        assertEquals(1.25, CarryOver.updateCalib(1.0, 6.0, 9.0), 1e-9)
        assertEquals(3.0, CarryOver.updateCalib(1.0, 6.0, 60.0), 0.0)
        assertEquals(1.0, CarryOver.updateCalib(1.0, 0.0, 5.0), 0.0)
    }

    @Test fun `rest tracking reports the peak once the core stops rising`() {
        val up = listOf(50, 51, 52, 53, 54, 54, 55, 55, 55).mapIndexed { i, c -> Sample(i * 60.0, c.toDouble()) }
        assertFalse(CarryOver.restPeak(up, 50.0).peaked)
        val done = up + List(6) { i -> Sample((9 + i) * 60.0, 55.0) }
        val r = CarryOver.restPeak(done, 50.0)
        assertTrue(r.peaked); assertEquals(55.0, r.peakC, 0.0); assertEquals(5.0, r.riseC, 0.0)
    }

    @Test fun `rest peak with no samples`() {
        assertEquals(RestPeak(false, 50.0, 0.0), CarryOver.restPeak(emptyList(), 50.0))
    }
}