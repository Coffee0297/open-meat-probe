package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SignalStrengthTest {
    @Test fun thresholds() {
        assertEquals(SignalStrength.STRONG, SignalStrength.of(-40)); assertEquals(SignalStrength.STRONG, SignalStrength.of(-65))
        assertEquals(SignalStrength.MEDIUM, SignalStrength.of(-66)); assertEquals(SignalStrength.MEDIUM, SignalStrength.of(-80))
        assertEquals(SignalStrength.WEAK, SignalStrength.of(-81)); assertEquals(SignalStrength.WEAK, SignalStrength.of(-100))
    }
}
