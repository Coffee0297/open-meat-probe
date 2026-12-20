package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FramesTest {
    private fun probe(s: String) = Frames.parseFrame(bytes(s)) as InFrame.Probe
    private fun base(s: String) = Frames.parseFrame(bytes(s)) as InFrame.Base

    @Test fun `parses a real probe frame from the log`() {
        val f = probe("CC DD 0A 01 59 8B 00 7D 04 B1")
        assertEquals(1, f.probe); assertEquals(39, f.tempC); assertEquals(75, f.targetC)
        assertEquals(0x8B, f.battRaw); assertEquals(0, f.food)
        assertTrue(f.received); assertFalse(f.noSignal); assertFalse(f.lowBatt)
        assertFalse(f.targetReached); assertEquals(0, f.taste)
    }

    @Test fun `parses the other real probe frames`() {
        val a = probe("CC DD 0A 01 4A 90 00 66 04 A2")
        assertEquals(24, a.tempC); assertEquals(52, a.targetC)
        val b = probe("CC DD 0A 01 56 8C 00 78 04 BC")
        assertEquals(36, b.tempC); assertEquals(70, b.targetC)
    }

    @Test fun `parses a real base status frame`() {
        val f = base("CC DD 0A 0F 01 2C BB 00 01 83")
        assertEquals(300, f.timerSec); assertEquals(0xBB, f.battRaw)
        assertFalse(f.unitF); assertFalse(f.sound); assertFalse(f.timerOn); assertFalse(f.alarm)
        assertEquals(1, f.probeCount)
    }

    @Test fun `decodes status flags`() {
        val p = Frames.parseFrame(Frames.withChecksum(bytes("CC DD 0A 01 59 8B 00 7D 0B"))) as InFrame.Probe
        assertEquals(listOf(true, true, false, true), listOf(p.lowBatt, p.targetReached, p.received, p.noSignal))
        val s = Frames.parseFrame(Frames.withChecksum(bytes("CC DD 0A 0F 00 0A BB 4B 02"))) as InFrame.Base
        assertEquals(listOf(true, true, true, true, 2, 10), listOf(s.unitF, s.sound, s.timerOn, s.alarm, s.probeCount, s.timerSec))
    }

    @Test fun `parses the version frame and rejects bad frames`() {
        val v = Frames.parseFrame(bytes("CC DD 0A FF 10 15 0F 02 00 EC"))
        assertEquals(InFrame.Version(listOf(0x10, 0x15, 0x0F, 0x02, 0x00)), v)
        assertNull(Frames.parseFrame(bytes("CC DD 0A 01 59 8B 00 7D 04 B2")))   // bad checksum
        assertNull(Frames.parseFrame(bytes("CC AA 0A 01 59 8B 00 7D 04 C6")))   // wrong header
        assertNull(Frames.parseFrame(bytes("CC DD 0A 01 59")))                  // short
        assertNull(Frames.parseFrame(null))
    }

    @Test fun `unknown type is reported not dropped`() {
        val f = Frames.parseFrame(Frames.withChecksum(bytes("CC DD 0A 42 01 02 03 04 05")))
        assertEquals(InFrame.Unknown(0x42, listOf(1, 2, 3, 4, 5)), f)
    }

    @Test fun `builds the setpoint command exactly like the original app`() {
        val f = Frames.buildProbeFrame(1, tempRaw = 0x59, battRaw = 0x8B, food = 0, targetC = 60.0, taste = 0)
        assertEquals("CC AA 0A 01 59 05 00 6E 00 5F", h(f))
    }

    @Test fun `builds sync and base frames`() {
        assertEquals("CC AA 0A BB 01 00 00 00 00 D6", h(Frames.buildSyncFrame()))
        assertEquals("CC AA 0A 0F 01 2C 00 02 00 4C", h(Frames.buildBaseFrame(300, unitF = false, sound = true, timerOn = false, alarm = false)))
    }

    @Test fun `builds the version request`() {
        assertEquals("CC AA 0A FF 00 00 00 00 00 93", h(Frames.buildVersionRequest()))
    }

    @Test fun `silence frame has timer 300 and all flags off`() {
        val f = Frames.buildBaseFrame(300, unitF = false, sound = false, timerOn = false, alarm = false)
        assertEquals("CC AA 0A 0F 01 2C 00 00 00 4E", h(f))
    }

    @Test fun `setpoint is clamped and rounded like JavaScript`() {
        // Math.round(59.5) = 60, Math.round(-0.5) = -0 ; clamp to 0..255
        assertEquals(60 + 50, Frames.buildProbeFrame(1, 0, 0, 0, 59.5)[7].toInt() and 0xff)
        assertEquals(255, Frames.buildProbeFrame(1, 0, 0, 0, 500.0)[7].toInt() and 0xff)
        assertEquals(0, Frames.buildProbeFrame(1, 0, 0, 0, -500.0)[7].toInt() and 0xff)
    }

    @Test fun `battery levels follow the original thresholds`() {
        assertEquals(3, Frames.battLevel(BattKind.BASE, 0xBB))
        assertEquals(2, Frames.battLevel(BattKind.BASE, 258 - 122))
        assertEquals(0, Frames.battLevel(BattKind.BASE, 219 - 122))
        assertEquals(3, Frames.battLevel(BattKind.PROBE, 0x8B))
        assertEquals(2, Frames.battLevel(BattKind.PROBE, 242 - 122))
        assertEquals(1, Frames.battLevel(BattKind.PROBE, 212 - 122))
    }
}