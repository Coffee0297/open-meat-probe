package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Test

class UnitsTest {
    @Test fun `celsius and fahrenheit convert both ways`() {
        assertEquals(212.0, Units.cToF(100.0), 1e-12)
        assertEquals(32.0, Units.cToF(0.0), 1e-12)
        assertEquals(-40.0, Units.cToF(-40.0), 1e-12)
        assertEquals(100.0, Units.fToC(212.0), 1e-12)
        assertEquals(63.0, Units.fToC(Units.cToF(63.0)), 1e-12)
    }

    @Test fun `rounding follows JavaScript Math round`() {
        assertEquals(3L, Units.jsRound(2.5)); assertEquals(-2L, Units.jsRound(-2.5))
        assertEquals(0L, Units.jsRound(-0.4)); assertEquals(60L, Units.jsRound(59.5))
    }

    @Test fun `unit helpers`() {
        assertEquals(131.0, Units.fromCelsius(55.0, TempUnit.F), 1e-12)
        assertEquals(55.0, Units.fromCelsius(55.0, TempUnit.C), 0.0)
        assertEquals(55.0, Units.toCelsius(131.0, TempUnit.F), 1e-12)
    }
}