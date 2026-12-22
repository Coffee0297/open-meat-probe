package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbeGateTest {
    private fun p(temp: Int, status: Int = 4) = Frames.parseFrame(Frames.withChecksum(byteArrayOf(
        0xcc.toByte(), 0xdd.toByte(), 0x0a, 1, (temp + 50).toByte(), 0x8b.toByte(), 0, 125, status.toByte(),
    ))) as InFrame.Probe

    @Test fun the_captured_placeholder_is_dropped() {
        // CC DD 0A 01 32 D2 07 7F 04: 0 degrees with status 04, then 23 degrees
        val placeholder = Frames.parseFrame(Frames.withChecksum(bytes("CC DD 0A 01 32 D2 07 7F 04"))) as InFrame.Probe
        assertEquals(0, placeholder.tempC)
        val g = ProbeGate()
        assertTrue(g.onFrame(placeholder, 0).isEmpty())
        assertEquals(listOf(23), g.onFrame(p(23), 400).map { it.tempC })
        assertEquals(listOf(24), g.onFrame(p(24), 900).map { it.tempC })   // open from now on
    }

    @Test fun a_second_frame_that_agrees_releases_both() {
        val g = ProbeGate()
        assertTrue(g.onFrame(p(23), 0).isEmpty())
        assertEquals(listOf(23, 24), g.onFrame(p(24), 400).map { it.tempC })
    }

    @Test fun genuine_zero_degree_meat_is_released_by_agreement_or_the_timeout() {
        val a = ProbeGate()
        a.onFrame(p(0), 0)
        assertEquals(listOf(0, 0), a.onFrame(p(0), 500).map { it.tempC })
        val b = ProbeGate()
        b.onFrame(p(0), 0)
        assertTrue(b.poll(2_999).isEmpty())
        assertEquals(listOf(0), b.poll(3_000).map { it.tempC })
        assertTrue(b.poll(9_000).isEmpty())
    }

    @Test fun reset_holds_the_first_frame_of_the_next_connection_again() {
        val g = ProbeGate()
        g.onFrame(p(23), 0); g.onFrame(p(23), 100)
        g.reset()
        assertTrue(g.onFrame(p(0), 10_000).isEmpty())
    }

    @Test fun a_no_signal_frame_passes_straight_through() {
        val g = ProbeGate()
        assertEquals(1, g.onFrame(p(0, status = 4 or 8), 0).size)
        assertTrue(g.onFrame(p(23), 100).isEmpty())   // still waiting for the first real frame
    }
}
